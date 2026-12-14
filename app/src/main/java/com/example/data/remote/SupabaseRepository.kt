package com.example.data.remote

import android.util.Log
import com.example.data.model.Conversation
import com.example.data.model.DirectMessage
import com.example.data.model.LivePulseStatus
import com.example.data.model.MediaType
import com.example.data.model.MessageStatus
import com.example.data.model.MoodType
import com.example.data.model.NotificationItem
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.Story
import com.example.data.model.StoryAudience
import com.example.data.model.StoryMediaType
import com.example.data.model.User
import com.example.data.model.UserRole
import com.example.data.model.VybeReaction
import com.example.data.session.SessionManager
import com.example.util.ProfileInputValidator
import com.example.util.TimestampUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

data class AuthSessionPayload(
  val user: User,
  val accessToken: String,
  val refreshToken: String,
  val expiresInSeconds: Long
)

data class UploadedStorageMedia(
  val url: String,
  val storagePath: String
)

/**
 * Production Supabase Data Repository for VYBE.
 *
 * Fixes:
 * - Never sends `sb_publishable_*` keys inside `Authorization: Bearer ...` (uses `SupabaseConfig.buildAuthHeader`).
 * - Supports automatic session token refresh when JWT expires.
 * - Implements full GoTrue password recovery link/token verification, password update, and recovery sign-out.
 * - Uploads photos & videos with real byte progress % and signed/public URL resolution + Storage object cleanup on delete.
 * - Syncs profiles, posts, stories, story_views, vybe_matches, follows (with private approval), conversations, messages, and notifications.
 */
class SupabaseRepository {

  companion object {
    private const val TAG = "SupabaseRepo"
    @Volatile
    private var instance: SupabaseRepository? = null

    fun getInstance(): SupabaseRepository {
      return instance ?: synchronized(this) {
        instance ?: SupabaseRepository().also { instance = it }
      }
    }
  }

  val isConfigured: Boolean
    get() = SupabaseConfig.isConfigured()

  private val signedUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
  private val tokenRefreshMutex = Mutex()

  fun normalizePhoneE164(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val hasPlus = trimmed.startsWith("+")
    val digits = trimmed.filter { it.isDigit() }
    if (digits.isBlank()) return ""
    return when {
      hasPlus -> "+$digits"
      digits.length == 10 -> "+1$digits"
      else -> "+$digits"
    }
  }

  /**
   * Resolves a fresh valid JWT access token from explicit parameter or SessionManager,
   * refreshing via refresh_token automatically if within 60 seconds of expiry.
   */
  suspend fun resolveValidAccessToken(explicitToken: String? = null): String? {
    val cleanExplicit = explicitToken?.trim()?.removePrefix("Bearer ")?.trim()
    val sm = SessionManager.get()

    // 1. If an explicit token was provided and is still fresh, use it
    if (!cleanExplicit.isNullOrBlank() && SupabaseConfig.isJwtAccessToken(cleanExplicit) && !SupabaseConfig.isJwtExpired(cleanExplicit)) {
      return cleanExplicit
    }

    if (sm == null) {
      return if (
        !cleanExplicit.isNullOrBlank() &&
        SupabaseConfig.isJwtAccessToken(cleanExplicit) &&
        !SupabaseConfig.isJwtExpired(cleanExplicit)
      ) cleanExplicit else null
    }

    val currentToken = sm.accessToken
    val expiresAt = sm.expiresAtMs

    val isCurrentValid = !currentToken.isNullOrBlank() &&
      SupabaseConfig.isJwtAccessToken(currentToken) &&
      !SupabaseConfig.isJwtExpired(currentToken) &&
      (expiresAt <= 0L || System.currentTimeMillis() <= (expiresAt - 60_000L))

    if (isCurrentValid) {
      return currentToken
    }

    // 2. Proactively refresh token when expired or near expiry to eliminate 'exp claim timestamp check failed'
    val refreshed = forceRefreshSessionToken()
    if (!refreshed.isNullOrBlank()) {
      return refreshed
    }

    return when {
      !currentToken.isNullOrBlank() &&
        SupabaseConfig.isJwtAccessToken(currentToken) &&
        !SupabaseConfig.isJwtExpired(currentToken, clockSkewSeconds = 0L) -> currentToken
      !cleanExplicit.isNullOrBlank() &&
        SupabaseConfig.isJwtAccessToken(cleanExplicit) &&
        !SupabaseConfig.isJwtExpired(cleanExplicit, clockSkewSeconds = 0L) -> cleanExplicit
      else -> null
    }
  }

  suspend fun forceRefreshSessionToken(): String? = tokenRefreshMutex.withLock {
    val sm = SessionManager.get() ?: return@withLock null
    // Re-check inside lock in case a sibling coroutine just refreshed the single-use refresh_token
    val existingAccess = sm.accessToken
    val existingExpires = sm.expiresAtMs
    if (
      !existingAccess.isNullOrBlank() &&
      SupabaseConfig.isJwtAccessToken(existingAccess) &&
      !SupabaseConfig.isJwtExpired(existingAccess) &&
      (existingExpires <= 0L || System.currentTimeMillis() <= (existingExpires - 45_000L))
    ) {
      return@withLock existingAccess
    }

    val refreshToken = sm.refreshToken?.takeIf { it.isNotBlank() } ?: return@withLock null
    try {
      val resp = SupabaseNetworkClient.authApi.refreshSession(
        apiKey = SupabaseConfig.supabaseAnonKey,
        request = SupabaseRefreshTokenRequest(refreshToken = refreshToken)
      )
      if (resp.isSuccessful && !resp.body()?.accessToken.isNullOrBlank()) {
        val body = resp.body()!!
        val freshAccess = body.accessToken!!
        val freshRefresh = body.refreshToken ?: refreshToken
        val expiresIn = body.expiresIn ?: 3600L
        sm.updateTokens(freshAccess, freshRefresh, expiresIn)
        freshAccess
      } else {
        Log.w(TAG, "Token refresh returned HTTP ${resp.code()}")
        null
      }
    } catch (e: Exception) {
      Log.w(TAG, "Token refresh warning: ${e.message}")
      null
    }
  }

  private suspend fun authHeaderFor(explicitToken: String? = null): String? {
    val validJwt = resolveValidAccessToken(explicitToken)
    return SupabaseConfig.buildAuthHeader(validJwt)
  }

  // =========================================================================
  // 1. AUTHENTICATION & SECURE PASSWORD RECOVERY
  // =========================================================================

  suspend fun signUpWithEmail(
    username: String,
    email: String,
    password: String,
    firstName: String,
    lastName: String,
    phone: String,
    dateOfBirth: String
  ): Result<AuthSessionPayload> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase backend is not configured."))
    }

    try {
      val cleanUsername = username.trim().lowercase().removePrefix("@").replace(" ", "_")
      val cleanFirst = firstName.trim()
      val cleanLast = lastName.trim()
      val normalizedPhone = normalizePhoneE164(phone).ifBlank { phone.trim() }
      val displayName = if (cleanFirst.isNotBlank()) "$cleanFirst $cleanLast".trim() else cleanUsername
      val metadata = mapOf(
        "username" to cleanUsername,
        "display_name" to displayName,
        "first_name" to cleanFirst,
        "last_name" to cleanLast,
        "phone" to normalizedPhone,
        "date_of_birth" to dateOfBirth.trim()
      )

      val response = SupabaseNetworkClient.authApi.signUp(
        apiKey = SupabaseConfig.supabaseAnonKey,
        redirectTo = "vybe://auth-callback",
        request = SupabaseSignUpRequest(
          email = email.trim().lowercase(),
          password = password,
          data = metadata
        )
      )

      if (response.isSuccessful && response.body() != null) {
        val authBody = response.body()!!
        val userDto = authBody.user ?: return@withContext Result.failure(
          Exception(authBody.msg ?: authBody.errorDescription ?: "Sign up succeeded, please check your email to verify.")
        )

        val age = calculateAge(dateOfBirth)
        val isUnder18 = age in 16..17
        val token = authBody.accessToken ?: ""
        val refresh = authBody.refreshToken ?: ""
        val expiresIn = authBody.expiresIn ?: 3600L
        val emailVerifiedNow = !userDto.emailConfirmedAt.isNullOrBlank()
        val phoneVerifiedNow = !userDto.phoneConfirmedAt.isNullOrBlank()
        val createdIso = userDto.createdAt ?: TimestampUtils.nowIsoUtc()

        val createdUser = User(
          id = userDto.id,
          username = cleanUsername,
          displayName = displayName,
          firstName = cleanFirst,
          lastName = cleanLast,
          email = email.trim().lowercase(),
          phone = normalizedPhone,
          isEmailVerified = emailVerifiedNow,
          isPhoneVerified = phoneVerifiedNow,
          dateOfBirth = dateOfBirth.trim(),
          age = age,
          isUnder18 = isUnder18,
          role = UserRole.USER,
          createdAtIso = createdIso,
          joinedDate = TimestampUtils.formatJoinedMonthYear(createdIso),
          isOnline = true,
          isOnboardingCompleted = false
        )

        if (SupabaseConfig.isJwtAccessToken(token)) {
          try {
            val profileDto = SupabaseProfileDto(
              id = userDto.id,
              username = cleanUsername,
              displayName = displayName,
              firstName = cleanFirst,
              lastName = cleanLast,
              email = email.trim().lowercase(),
              phone = normalizedPhone,
              isEmailVerified = emailVerifiedNow,
              isPhoneVerified = phoneVerifiedNow,
              dateOfBirth = dateOfBirth.trim(),
              age = age,
              isUnder18 = isUnder18,
              role = "USER"
            )
            SupabaseNetworkClient.restApi.upsertProfile(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = "Bearer $token",
              profile = profileDto
            )
          } catch (e: Exception) {
            Log.w(TAG, "Profile upsert notice (auth trigger handles): ${e.message}")
          }
        }

        Result.success(AuthSessionPayload(createdUser, token, refresh, expiresIn))
      } else {
        val errorBody = response.errorBody()?.string() ?: ""
        Result.failure(Exception(parseErrorMessage(errorBody, "Sign up failed (${response.code()})")))
      }
    } catch (e: Exception) {
      Log.e(TAG, "Sign up exception: ${e.message}", e)
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to complete sign up.")))
    }
  }

  suspend fun signInWithEmail(
    email: String,
    password: String
  ): Result<AuthSessionPayload> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase backend is not configured."))
    }

    try {
      var activeKey = SupabaseConfig.supabaseAnonKey
      var response = SupabaseNetworkClient.authApi.signIn(
        apiKey = activeKey,
        request = SupabaseSignInRequest(email = email.trim(), password = password)
      )
      if (!response.isSuccessful && response.code() == 401 && activeKey != SupabaseConfig.LIVE_SUPABASE_ANON_KEY) {
        val peekErr = response.errorBody()?.string().orEmpty()
        if (peekErr.contains("Invalid API key", ignoreCase = true) || peekErr.contains("apikey", ignoreCase = true)) {
          activeKey = SupabaseConfig.LIVE_SUPABASE_ANON_KEY
          response = SupabaseNetworkClient.authApi.signIn(
            apiKey = activeKey,
            request = SupabaseSignInRequest(email = email.trim(), password = password)
          )
        } else {
          return@withContext Result.failure(Exception(parseErrorMessage(peekErr, "Invalid email or password.")))
        }
      }

      if (response.isSuccessful && response.body() != null) {
        val authBody = response.body()!!
        val token = authBody.accessToken ?: return@withContext Result.failure(
          Exception("No access token returned. Please verify your email address first.")
        )
        val refresh = authBody.refreshToken ?: ""
        val expiresIn = authBody.expiresIn ?: 3600L
        val userDto = authBody.user ?: return@withContext Result.failure(
          Exception("No user account returned from Supabase.")
        )

        var userProfile = fetchUserProfile(userDto.id, token, userDto.email ?: email.trim())
        if (userProfile == null) {
          userProfile = buildFallbackUserFromAuthDto(userDto, email.trim())
          // Ensure public.profiles row exists for accounts created outside standard flow
          try {
            SupabaseNetworkClient.restApi.upsertProfile(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = "Bearer $token",
              profile = SupabaseProfileDto(
                id = userProfile.id,
                username = userProfile.username,
                displayName = userProfile.displayName,
                firstName = userProfile.firstName,
                lastName = userProfile.lastName,
                email = userProfile.email,
                phone = userProfile.phone,
                dateOfBirth = userProfile.dateOfBirth,
                age = userProfile.age,
                isUnder18 = userProfile.isUnder18,
                role = "USER"
              )
            )
          } catch (_: Exception) {}
        }

        Result.success(AuthSessionPayload(userProfile, token, refresh, expiresIn))
      } else {
        val errorBody = response.errorBody()?.string() ?: ""
        Result.failure(Exception(parseErrorMessage(errorBody, "Invalid email or password.")))
      }
    } catch (e: Exception) {
      Log.e(TAG, "Sign in exception: ${e.message}", e)
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to sign in. Check your internet connection.")))
    }
  }

  suspend fun signInWithPhone(
    phone: String,
    password: String
  ): Result<AuthSessionPayload> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase backend is not configured."))
    }
    try {
      val normalized = normalizePhoneE164(phone).ifBlank { phone.trim() }
      var activeKey = SupabaseConfig.supabaseAnonKey
      var response = SupabaseNetworkClient.authApi.signInWithPhone(
        apiKey = activeKey,
        request = SupabasePhoneSignInRequest(phone = normalized, password = password)
      )
      var cachedErrorBody: String? = null
      if (!response.isSuccessful && response.code() == 401 && activeKey != SupabaseConfig.LIVE_SUPABASE_ANON_KEY) {
        val peekErr = response.errorBody()?.string().orEmpty()
        if (peekErr.contains("Invalid API key", ignoreCase = true) || peekErr.contains("apikey", ignoreCase = true)) {
          activeKey = SupabaseConfig.LIVE_SUPABASE_ANON_KEY
          response = SupabaseNetworkClient.authApi.signInWithPhone(
            apiKey = activeKey,
            request = SupabasePhoneSignInRequest(phone = normalized, password = password)
          )
        } else {
          cachedErrorBody = peekErr
        }
      }
      if (response.isSuccessful && response.body() != null) {
        val authBody = response.body()!!
        val token = authBody.accessToken ?: return@withContext Result.failure(
          Exception("No access token returned. Please verify your phone/email first.")
        )
        val refresh = authBody.refreshToken ?: ""
        val expiresIn = authBody.expiresIn ?: 3600L
        val userDto = authBody.user ?: return@withContext Result.failure(
          Exception("No user account returned from Supabase.")
        )
        val userProfile = fetchUserProfile(userDto.id, token, userDto.email.orEmpty())
          ?: buildFallbackUserFromAuthDto(userDto, userDto.email.orEmpty())
        Result.success(AuthSessionPayload(userProfile, token, refresh, expiresIn))
      } else {
        val errorBody = cachedErrorBody ?: response.errorBody()?.string() ?: ""
        Result.failure(Exception(parseErrorMessage(errorBody, "Invalid phone number or password.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to sign in with phone.")))
    }
  }

  suspend fun resendEmailOtp(email: String, type: String = "signup"): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    try {
      val resp = SupabaseNetworkClient.authApi.resendOtp(
        apiKey = SupabaseConfig.supabaseAnonKey,
        request = SupabaseResendOtpRequest(type = type, email = cleanEmail)
      )
      if (resp.isSuccessful) {
        Result.success("Verification code resent to $cleanEmail.")
      } else {
        // Fallback to /auth/v1/otp if account was already confirmed or created via email OTP
        val otpResp = SupabaseNetworkClient.authApi.sendOtp(
          apiKey = SupabaseConfig.supabaseAnonKey,
          request = SupabaseOtpSendRequest(email = cleanEmail, createUser = false)
        )
        if (otpResp.isSuccessful) {
          Result.success("Verification code sent to $cleanEmail.")
        } else {
          val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Please wait before requesting another email code.")
          Result.failure(Exception(err))
        }
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to resend email verification code.")))
    }
  }

  suspend fun sendPhoneVerificationOtp(
    phone: String,
    accessToken: String? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    val normalized = normalizePhoneE164(phone)
    if (normalized.length < 8) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid phone number with country code (e.g. +14155550123)."))
    }
    try {
      val validJwt = resolveValidAccessToken(accessToken)
      if (!validJwt.isNullOrBlank()) {
        // Attach phone to authenticated account & trigger Supabase Phone Change / SMS OTP
        val updateResp = SupabaseNetworkClient.authApi.updateUser(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = "Bearer $validJwt",
          request = SupabaseUpdateUserRequest(phone = normalized)
        )
        if (updateResp.isSuccessful) {
          return@withContext Result.success("SMS verification code sent to $normalized.")
        }
        val updateErr = updateResp.errorBody()?.string().orEmpty()
        if (updateErr.contains("sms_send_failed", true) ||
          updateErr.contains("Phone provider", true) ||
          updateErr.contains("Unsupported phone provider", true) ||
          updateErr.contains("phone_provider_disabled", true)
        ) {
          return@withContext Result.failure(
            Exception("SMS OTP requires enabling the Phone provider (Twilio/MessageBird/Vonage) in your Supabase Auth settings.")
          )
        }
      }

      var activeKey = SupabaseConfig.supabaseAnonKey
      var otpResp = SupabaseNetworkClient.authApi.sendOtp(
        apiKey = activeKey,
        request = SupabaseOtpSendRequest(phone = normalized, createUser = false)
      )
      var cachedRawErr: String? = null
      if (!otpResp.isSuccessful && otpResp.code() == 401 && activeKey != SupabaseConfig.LIVE_SUPABASE_ANON_KEY) {
        val peekErr = otpResp.errorBody()?.string().orEmpty()
        if (peekErr.contains("Invalid API key", ignoreCase = true) || peekErr.contains("apikey", ignoreCase = true)) {
          activeKey = SupabaseConfig.LIVE_SUPABASE_ANON_KEY
          otpResp = SupabaseNetworkClient.authApi.sendOtp(
            apiKey = activeKey,
            request = SupabaseOtpSendRequest(phone = normalized, createUser = false)
          )
        } else {
          cachedRawErr = peekErr
        }
      }
      if (otpResp.isSuccessful) {
        Result.success("SMS verification code sent to $normalized.")
      } else {
        val rawErr = cachedRawErr ?: otpResp.errorBody()?.string().orEmpty()
        val msg = if (rawErr.contains("Phone", true) || rawErr.contains("sms", true) || otpResp.code() == 422 || otpResp.code() == 400) {
          parseErrorMessage(
            rawErr,
            "SMS OTP could not be dispatched. Verify Phone Auth & SMS provider (Twilio/Vonage) are enabled in Supabase Auth."
          )
        } else {
          parseErrorMessage(rawErr, "Unable to send SMS code (${otpResp.code()}).")
        }
        Result.failure(Exception(msg))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while requesting SMS verification code.")))
    }
  }

  suspend fun verifyPhoneOtp(
    phone: String,
    token: String,
    userId: String? = null,
    accessToken: String? = null
  ): Result<AuthSessionPayload?> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    val normalized = normalizePhoneE164(phone)
    val cleanCode = token.trim()
    if (cleanCode.length < 4) {
      return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit SMS verification code."))
    }
    try {
      // Try `phone_change` first if authenticated session updated phone, then fallback to `sms`
      var verifyResp = SupabaseNetworkClient.authApi.verifyOtp(
        apiKey = SupabaseConfig.supabaseAnonKey,
        request = SupabaseVerifyOtpRequest(
          type = "phone_change",
          token = cleanCode,
          phone = normalized
        )
      )
      if (!verifyResp.isSuccessful) {
        verifyResp = SupabaseNetworkClient.authApi.verifyOtp(
          apiKey = SupabaseConfig.supabaseAnonKey,
          request = SupabaseVerifyOtpRequest(
            type = "sms",
            token = cleanCode,
            phone = normalized
          )
        )
      }

      if (verifyResp.isSuccessful) {
        val body = verifyResp.body()
        val jwt = body?.accessToken ?: resolveValidAccessToken(accessToken).orEmpty()
        val uid = body?.user?.id ?: userId.orEmpty()
        if (uid.isNotBlank() && jwt.isNotBlank()) {
          try {
            SupabaseNetworkClient.restApi.patchProfile(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = "Bearer $jwt",
              idFilter = "eq.$uid",
              patch = SupabaseProfilePatchDto(phone = normalized, isPhoneVerified = true)
            )
          } catch (_: Exception) {}
        }
        if (body?.user != null && !body.accessToken.isNullOrBlank()) {
          val profile = fetchUserProfile(body.user.id, body.accessToken, body.user.email.orEmpty())
            ?.copy(isPhoneVerified = true, phone = normalized)
            ?: buildFallbackUserFromAuthDto(body.user, body.user.email.orEmpty()).copy(isPhoneVerified = true, phone = normalized)
          return@withContext Result.success(
            AuthSessionPayload(
              user = profile,
              accessToken = body.accessToken,
              refreshToken = body.refreshToken.orEmpty(),
              expiresInSeconds = body.expiresIn ?: 3600L
            )
          )
        }
        return@withContext Result.success(null)
      } else {
        val err = parseErrorMessage(verifyResp.errorBody()?.string().orEmpty(), "Invalid or expired SMS verification code.")
        Result.failure(Exception(err))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while verifying SMS code.")))
    }
  }

  suspend fun verifyOtp(
    email: String,
    token: String,
    type: String = "signup"
  ): Result<AuthSessionPayload> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    }
    try {
      val cleanEmail = email.trim().lowercase().ifBlank { null }
      var response = SupabaseNetworkClient.authApi.verifyOtp(
        apiKey = SupabaseConfig.supabaseAnonKey,
        request = SupabaseVerifyOtpRequest(
          type = type,
          token = token.trim(),
          email = cleanEmail
        )
      )
      if (!response.isSuccessful && type == "signup") {
        // Fallback to `email` OTP type if user requested resend via /otp
        response = SupabaseNetworkClient.authApi.verifyOtp(
          apiKey = SupabaseConfig.supabaseAnonKey,
          request = SupabaseVerifyOtpRequest(
            type = "email",
            token = token.trim(),
            email = cleanEmail
          )
        )
      }
      if (response.isSuccessful && response.body() != null) {
        val authBody = response.body()!!
        val accessToken = authBody.accessToken ?: return@withContext Result.failure(
          Exception("Verification succeeded, but session token was empty.")
        )
        val refresh = authBody.refreshToken ?: ""
        val expiresIn = authBody.expiresIn ?: 3600L
        val userDto = authBody.user ?: return@withContext Result.failure(
          Exception("Verification succeeded, but user account details were missing.")
        )

        try {
          SupabaseNetworkClient.restApi.patchProfile(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = "Bearer $accessToken",
            idFilter = "eq.${userDto.id}",
            patch = SupabaseProfilePatchDto(isEmailVerified = true)
          )
        } catch (_: Exception) {}

        val userProfile = (fetchUserProfile(userDto.id, accessToken, userDto.email ?: email.trim())
          ?: buildFallbackUserFromAuthDto(userDto, email.trim())).copy(isEmailVerified = true)

        Result.success(AuthSessionPayload(userProfile, accessToken, refresh, expiresIn))
      } else {
        val errorBody = response.errorBody()?.string() ?: ""
        Result.failure(Exception(parseErrorMessage(errorBody, "Invalid or expired verification code.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while verifying token.")))
    }
  }

  /**
   * Step 1 & 2 of Forgot Password:
   * Requests Supabase Auth to send a secure password-recovery email link to `vybe://reset-password`.
   */
  suspend fun sendPasswordReset(email: String): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    }
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
      return@withContext Result.failure(IllegalArgumentException("Please enter a valid registered email address."))
    }
    try {
      val response = SupabaseNetworkClient.authApi.recoverPassword(
        apiKey = SupabaseConfig.supabaseAnonKey,
        redirectTo = "vybe://reset-password",
        request = SupabaseRecoverPasswordRequest(email = cleanEmail)
      )
      if (response.isSuccessful) {
        Result.success("Recovery link sent to $cleanEmail. Open the link in your email to securely reset your password.")
      } else {
        val errorBody = response.errorBody()?.string() ?: ""
        Result.failure(Exception(parseErrorMessage(errorBody, "Unable to send password recovery email.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while requesting password recovery.")))
    }
  }

  /**
   * Step 4 & 5 of Forgot Password:
   * Securely validates a recovery deep link's `access_token` OR `token_hash` / `token` against Supabase Auth
   * before allowing password entry. Returns `(validatedAccessToken, verifiedEmail)`.
   */
  suspend fun validateRecoverySession(
    accessTokenFromLink: String? = null,
    tokenHashFromLink: String? = null,
    tokenFromInput: String? = null,
    emailHint: String? = null
  ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    }
    try {
      // Path A: Deep link already carries #access_token=...&type=recovery -> validate live against /auth/v1/user
      if (!accessTokenFromLink.isNullOrBlank() && SupabaseConfig.isJwtAccessToken(accessTokenFromLink)) {
        val cleanJwt = accessTokenFromLink.trim()
        val userResp = SupabaseNetworkClient.authApi.getUser(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = "Bearer $cleanJwt"
        )
        if (userResp.isSuccessful && userResp.body() != null) {
          val verifiedUser = userResp.body()!!
          return@withContext Result.success(Pair(cleanJwt, verifiedUser.email ?: emailHint.orEmpty()))
        } else {
          val err = parseErrorMessage(
            userResp.errorBody()?.string().orEmpty(),
            "This password recovery link has expired or is invalid. Please request a new link."
          )
          return@withContext Result.failure(Exception(err))
        }
      }

      // Path B: PKCE / token_hash link (?token_hash=...&type=recovery)
      if (!tokenHashFromLink.isNullOrBlank()) {
        val verifyResp = SupabaseNetworkClient.authApi.verifyOtp(
          apiKey = SupabaseConfig.supabaseAnonKey,
          request = SupabaseVerifyOtpRequest(
            type = "recovery",
            tokenHash = tokenHashFromLink.trim()
          )
        )
        if (verifyResp.isSuccessful && !verifyResp.body()?.accessToken.isNullOrBlank()) {
          val body = verifyResp.body()!!
          return@withContext Result.success(Pair(body.accessToken!!, body.user?.email ?: emailHint.orEmpty()))
        } else {
          val err = parseErrorMessage(
            verifyResp.errorBody()?.string().orEmpty(),
            "This password recovery link has expired or has already been used."
          )
          return@withContext Result.failure(Exception(err))
        }
      }

      // Path C: Explicit token + email verification (when Supabase email template includes a recovery token)
      if (!tokenFromInput.isNullOrBlank()) {
        val verifyReq = if (emailHint.isNullOrBlank()) {
          SupabaseVerifyOtpRequest(type = "recovery", tokenHash = tokenFromInput.trim())
        } else {
          SupabaseVerifyOtpRequest(type = "recovery", token = tokenFromInput.trim(), email = emailHint.trim())
        }
        val verifyResp = SupabaseNetworkClient.authApi.verifyOtp(
          apiKey = SupabaseConfig.supabaseAnonKey,
          request = verifyReq
        )
        if (verifyResp.isSuccessful && !verifyResp.body()?.accessToken.isNullOrBlank()) {
          val body = verifyResp.body()!!
          return@withContext Result.success(Pair(body.accessToken!!, body.user?.email ?: emailHint.orEmpty()))
        } else {
          val err = parseErrorMessage(
            verifyResp.errorBody()?.string().orEmpty(),
            "Invalid or expired recovery token. Please open the latest recovery email link."
          )
          return@withContext Result.failure(Exception(err))
        }
      }

      Result.failure(Exception("Missing recovery token. Please open the password reset link from your email."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network failure while validating recovery session.")))
    }
  }

  /**
   * Step 8 & 9 of Forgot Password:
   * Updates the password using the validated recovery token and immediately revokes the recovery session
   * so the user returns safely to the Login screen.
   */
  suspend fun completePasswordRecovery(
    validatedRecoveryToken: String,
    newPassword: String
  ): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    }
    if (!SupabaseConfig.isJwtAccessToken(validatedRecoveryToken)) {
      return@withContext Result.failure(Exception("Recovery session is invalid or expired. Please request a new reset link."))
    }
    try {
      val updateResp = SupabaseNetworkClient.authApi.updateUser(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = "Bearer ${validatedRecoveryToken.trim()}",
        request = SupabaseUpdateUserRequest(password = newPassword)
      )
      if (updateResp.isSuccessful) {
        // Safely terminate the recovery session on Supabase Auth
        try {
          SupabaseNetworkClient.authApi.logout(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = "Bearer ${validatedRecoveryToken.trim()}"
          )
        } catch (_: Exception) {}
        Result.success("Your password has been updated. Please sign in with your new password.")
      } else {
        val rawErr = updateResp.errorBody()?.string().orEmpty()
        val msg = when (updateResp.code()) {
          401, 403 -> "Your recovery session expired. Please request a new password reset email."
          422 -> parseErrorMessage(rawErr, "New password must be different and meet security requirements.")
          else -> parseErrorMessage(rawErr, "Failed to update password (${updateResp.code()}).")
        }
        Result.failure(Exception(msg))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network failure while updating password.")))
    }
  }

  suspend fun signOut(accessToken: String): Boolean = withContext(Dispatchers.IO) {
    if (!isConfigured || !SupabaseConfig.isJwtAccessToken(accessToken)) return@withContext true
    try {
      val response = SupabaseNetworkClient.authApi.logout(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = "Bearer $accessToken"
      )
      response.isSuccessful
    } catch (e: Exception) {
      Log.w(TAG, "Sign out network call warning: ${e.message}")
      true
    }
  }

  // =========================================================================
  // 2. PROFILES, PRIVACY & SOCIAL GRAPH
  // =========================================================================

  private fun sanitizeUsername(raw: String?, userId: String, fallbackEmail: String? = null): String {
    val cleaned = raw?.trim()?.lowercase()?.removePrefix("@").orEmpty()
    if (cleaned.isNotBlank() && cleaned != "null" && cleaned != "undefined") {
      return cleaned
    }
    val emailPrefix = fallbackEmail?.substringBefore("@")?.lowercase()
      ?.replace(Regex("[^a-z0-9_.]"), "")
      ?.takeIf { it.length >= 3 }
    if (emailPrefix != null) return emailPrefix
    val suffix = userId.replace("-", "").take(6).lowercase().ifBlank { "member" }
    return "vyber_$suffix"
  }

  private fun buildFallbackUserFromAuthDto(userDto: SupabaseUserDto, fallbackEmail: String): User {
    val meta = userDto.userMetadata ?: emptyMap()
    val rawUsername = meta["username"] as? String
    val safeUsername = sanitizeUsername(rawUsername, userDto.id, userDto.email ?: fallbackEmail)
    val firstName = (meta["first_name"] as? String)?.takeIf { it != "null" } ?: ""
    val lastName = (meta["last_name"] as? String)?.takeIf { it != "null" } ?: ""
    val rawDisplay = (meta["display_name"] as? String)?.takeIf { it.isNotBlank() && it != "null" }
    val displayName = rawDisplay ?: "$firstName $lastName".trim().ifBlank { safeUsername }
    val phone = (meta["phone"] as? String)?.takeIf { it != "null" } ?: userDto.phone ?: ""
    val dob = (meta["date_of_birth"] as? String)?.takeIf { it.isNotBlank() && it != "null" } ?: ""
    val age = calculateAge(dob)
    val createdIso = userDto.createdAt
    return User(
      id = userDto.id,
      username = safeUsername,
      displayName = displayName,
      firstName = firstName,
      lastName = lastName,
      email = userDto.email ?: fallbackEmail,
      phone = phone,
      isEmailVerified = !userDto.emailConfirmedAt.isNullOrBlank(),
      isPhoneVerified = !userDto.phoneConfirmedAt.isNullOrBlank(),
      dateOfBirth = dob,
      age = age,
      isUnder18 = age in 16..17,
      role = UserRole.USER,
      createdAtIso = createdIso,
      joinedDate = TimestampUtils.formatJoinedMonthYear(createdIso),
      isOnline = true,
      isOnboardingCompleted = true
    )
  }

  private fun normalizeStorageMediaUrl(raw: String?, defaultBucket: String = "avatars"): String {
    val clean = raw?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
    if (clean.isBlank()) return ""
    if (clean.startsWith("http://", ignoreCase = true) ||
      clean.startsWith("https://", ignoreCase = true) ||
      clean.startsWith("content:", ignoreCase = true) ||
      clean.startsWith("file:", ignoreCase = true) ||
      clean.startsWith("data:", ignoreCase = true)
    ) {
      return clean
    }
    val baseUrl = SupabaseConfig.supabaseUrl.trimEnd('/')
    if (clean.startsWith("/storage/v1/")) {
      return "$baseUrl$clean"
    }
    if (clean.startsWith("storage/v1/")) {
      return "$baseUrl/$clean"
    }
    val trimmedPath = clean.trimStart('/')
    val bucketedPath = if (trimmedPath.startsWith("$defaultBucket/") ||
      trimmedPath.startsWith("posts/") ||
      trimmedPath.startsWith("stories/") ||
      trimmedPath.startsWith("avatars/")
    ) {
      trimmedPath
    } else {
      "$defaultBucket/$trimmedPath"
    }
    return "$baseUrl/storage/v1/object/public/$bucketedPath"
  }

  fun mapProfileDtoToUser(p: SupabaseProfileDto, fallbackEmail: String? = null): User {
    val rawRole = (p.role ?: "USER").trim().uppercase()
    val parsedRole = try {
      UserRole.valueOf(rawRole)
    } catch (_: Exception) {
      UserRole.USER
    }
    val isAdmin = parsedRole == UserRole.ADMIN
    val safeUsername = sanitizeUsername(p.username, p.id, p.email ?: fallbackEmail)
    val safeFirst = p.firstName?.takeIf { it != "null" }?.trim().orEmpty()
    val safeLast = p.lastName?.takeIf { it != "null" }?.trim().orEmpty()
    val safeDisplay = p.displayName
      ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
      ?.trim()
      ?: "$safeFirst $safeLast".trim().ifBlank { safeUsername }

    val parsedPulse = if (!p.livePulse.isNullOrBlank()) {
      try { LivePulseStatus.valueOf(p.livePulse.trim().uppercase()) } catch (_: Exception) { LivePulseStatus.NONE }
    } else {
      LivePulseStatus.NONE
    }
    // Online presence is based on authoritative recent heartbeat activity (last 90 seconds),
    // ensuring signed-out or inactive users immediately appear offline.
    val isSeenRecently = TimestampUtils.isRecentlyOnline(p.lastSeenAt, thresholdSeconds = 90L)
    val onlineNow = isSeenRecently

    return User(
      id = p.id,
      username = safeUsername,
      displayName = safeDisplay,
      firstName = safeFirst,
      lastName = safeLast,
      email = p.email?.takeIf { it != "null" } ?: fallbackEmail ?: "",
      phone = p.phone?.takeIf { it != "null" } ?: "",
      isEmailVerified = p.isEmailVerified ?: false,
      isPhoneVerified = p.isPhoneVerified ?: false,
      bio = p.bio?.takeIf { it != "null" } ?: "",
      avatarUrl = normalizeStorageMediaUrl(p.avatarUrl, defaultBucket = "avatars"),
      coverUrl = normalizeStorageMediaUrl(p.coverUrl, defaultBucket = "avatars"),
      dateOfBirth = p.dateOfBirth?.takeIf { it != "null" } ?: "",
      age = p.age ?: 20,
      isUnder18 = p.isUnder18 ?: false,
      role = parsedRole,
      isVerified = p.isVerified ?: false,
      isVip = p.isVip ?: false,
      isVerifiedPublicFigure = p.isVerifiedPublicFigure ?: false,
      isVerifiedBusiness = p.isVerifiedBusiness ?: false,
      isWorker = p.isWorker ?: false,
      isWorkerBadgeMandatory = p.workerBadgeMandatory ?: false,
      vipExpiresAtIso = p.vipExpiresAt?.takeIf { it.isNotBlank() && it != "null" },
      badgeApprovalStatus = p.badgeApprovalStatus?.takeIf { it.isNotBlank() && it != "null" } ?: "ACCEPTED",
      badgeDisplayStatus = p.badgeDisplayStatus?.takeIf { it.isNotBlank() && it != "null" } ?: "ACCEPTED",
      badgeType = p.badgeType?.takeIf { it.isNotBlank() && it != "null" },
      isDeactivated = p.isDeactivated ?: false,
      isSuspended = p.isSuspended ?: false,
      suspendedUntilIso = p.suspendedUntil?.takeIf { it.isNotBlank() && it != "null" },
      isBanned = p.isBanned ?: false,
      isPrivate = p.isPrivateAccount ?: false,
      messagePrivacy = p.messagePrivacy ?: "EVERYONE",
      livePulse = parsedPulse,
      isOnline = onlineNow,
      lastSeenAtIso = p.lastSeenAt,
      createdAtIso = p.createdAt,
      joinedDate = TimestampUtils.formatJoinedMonthYear(p.createdAt),
      followersCount = (p.followersCount ?: 0).coerceAtLeast(0),
      followingCount = (p.followingCount ?: 0).coerceAtLeast(0),
      postsCount = (p.postsCount ?: 0).coerceAtLeast(0),
      profileViewsCount = (p.profileViewsCount ?: 0L).coerceAtLeast(0L),
      location = p.location?.takeIf { !it.equals("null", ignoreCase = true) }?.trim().orEmpty(),
      website = p.website?.takeIf { !it.equals("null", ignoreCase = true) }?.trim().orEmpty(),
      interestTags = p.interestTags
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        .orEmpty(),
      pinnedPostIds = p.pinnedPostIds
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        .orEmpty(),
      isOnboardingCompleted = true
    )
  }

  suspend fun fetchUserProfile(userId: String, token: String? = null, email: String? = null): User? = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext null
    val authHeader = authHeaderFor(token)

    try {
      var resp = SupabaseNetworkClient.restApi.getProfileById(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$userId",
        select = EXTENDED_PUBLIC_PROFILE_SELECT_COLUMNS
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.getProfileById(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idFilter = "eq.$userId",
          select = PUBLIC_PROFILE_SELECT_COLUMNS
        )
      }
      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        var profileDto = resp.body()!!.first()
        if (!authHeader.isNullOrBlank()) {
          try {
            val privResp = SupabaseNetworkClient.restApi.getMyPrivateProfileRpc(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = authHeader
            )
            val priv = privResp.body()?.firstOrNull()
            if (privResp.isSuccessful && priv != null && priv.id == profileDto.id) {
              profileDto = profileDto.copy(
                email = priv.email ?: profileDto.email,
                phone = priv.phone ?: profileDto.phone,
                dateOfBirth = priv.dateOfBirth ?: profileDto.dateOfBirth,
                age = priv.age ?: profileDto.age,
                isUnder18 = priv.isUnder18 ?: profileDto.isUnder18
              )
            }
          } catch (e: Exception) {
            Log.w(TAG, "getMyPrivateProfileRpc failed: ${e.message}")
          }
        }
        return@withContext mapProfileDtoToUser(profileDto, email)
      }
    } catch (e: Exception) {
      Log.w(TAG, "getProfileById failed: ${e.message}")
    }

    if (!email.isNullOrBlank()) {
      try {
        val emailResp = SupabaseNetworkClient.restApi.getProfileByEmail(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          emailFilter = "eq.${email.trim()}"
        )
        if (emailResp.isSuccessful && !emailResp.body().isNullOrEmpty()) {
          return@withContext mapProfileDtoToUser(emailResp.body()!!.first(), email)
        }
      } catch (e: Exception) {
        Log.w(TAG, "getProfileByEmail failed: ${e.message}")
      }
    }
    return@withContext null
  }

  suspend fun fetchUserProfileByUsername(username: String, token: String? = null): User? = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext null
    val clean = username.trim().removePrefix("@").lowercase()
    if (clean.isBlank()) return@withContext null
    val authHeader = authHeaderFor(token)
    try {
      var resp = SupabaseNetworkClient.restApi.getProfileByUsername(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        usernameFilter = "ilike.$clean",
        select = EXTENDED_PUBLIC_PROFILE_SELECT_COLUMNS
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.getProfileByUsername(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          usernameFilter = "ilike.$clean",
          select = PUBLIC_PROFILE_SELECT_COLUMNS
        )
      }
      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        return@withContext mapProfileDtoToUser(resp.body()!!.first())
      }
    } catch (e: Exception) {
      Log.w(TAG, "getProfileByUsername failed: ${e.message}")
    }
    return@withContext null
  }

  suspend fun updateUserProfile(
    userId: String,
    firstName: String? = null,
    lastName: String? = null,
    displayName: String? = null,
    bio: String? = null,
    avatarUrl: String? = null,
    coverUrl: String? = null,
    username: String? = null,
    email: String? = null,
    phone: String? = null,
    isPrivate: Boolean? = null,
    messagePrivacy: String? = null,
    location: String? = null,
    website: String? = null,
    interestTags: List<String>? = null,
    pinnedPostIds: List<String>? = null,
    accessToken: String = ""
  ): Result<User?> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(null)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to edit profile."))
    try {
      val cleanUsername = username?.trim()?.lowercase()?.removePrefix("@")?.takeIf { it.isNotBlank() && it != "null" }
      val patch = SupabaseProfilePatchDto(
        username = cleanUsername,
        displayName = displayName,
        firstName = firstName,
        lastName = lastName,
        bio = bio,
        avatarUrl = avatarUrl,
        coverUrl = coverUrl,
        email = email?.trim()?.takeIf { it.isNotBlank() },
        phone = phone?.trim()?.takeIf { it.isNotBlank() },
        isPrivateAccount = isPrivate,
        messagePrivacy = messagePrivacy,
        location = location,
        website = website,
        interestTags = interestTags,
        pinnedPostIds = pinnedPostIds
      )
      var resp = SupabaseNetworkClient.restApi.patchProfile(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$userId",
        patch = patch
      )
      // Fallback if extended columns (location/website/interest_tags/pinned_post_ids/etc.) are not yet migrated in live DB
      if (!resp.isSuccessful && resp.code() == 400) {
        val corePatch = SupabaseProfilePatchDto(
          username = cleanUsername,
          displayName = displayName,
          firstName = firstName,
          lastName = lastName,
          bio = bio,
          avatarUrl = avatarUrl,
          coverUrl = coverUrl,
          isPrivateAccount = isPrivate
        )
        val hasCoreFields = listOf(cleanUsername, displayName, firstName, lastName, bio, avatarUrl, coverUrl, isPrivate).any { it != null }
        if (hasCoreFields) {
          resp = SupabaseNetworkClient.restApi.patchProfile(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            idFilter = "eq.$userId",
            patch = corePatch
          )
        }
      }
      if (resp.isSuccessful) {
        val updated = resp.body()?.firstOrNull()?.let { mapProfileDtoToUser(it) }
        Result.success(updated)
      } else {
        val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Failed to update profile.")
        Result.failure(Exception(err))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to save profile changes.")))
    }
  }

  suspend fun recordProfileViewRemote(
    targetProfileOwnerId: String,
    accessToken: String = ""
  ): Result<SupabaseRpcRecordProfileViewResponse> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(Exception("Supabase not configured."))
    }
    var authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to record profile view."))
    try {
      var resp = SupabaseNetworkClient.restApi.recordProfileViewRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcRecordProfileViewRequest(profileOwnerId = targetProfileOwnerId)
      )
      if (resp.code() == 401) {
        val refreshed = forceRefreshSessionToken()
        if (!refreshed.isNullOrBlank()) {
          authHeader = "Bearer $refreshed"
          resp = SupabaseNetworkClient.restApi.recordProfileViewRpc(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            request = SupabaseRpcRecordProfileViewRequest(profileOwnerId = targetProfileOwnerId)
          )
        }
      }
      val body = resp.body()
      if (resp.isSuccessful && body != null) {
        Result.success(body)
      } else {
        val msg = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "record_profile_view HTTP ${resp.code()}")
        Result.failure(Exception(msg))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to record profile view.")))
    }
  }

  suspend fun deactivateAccountRemote(
    userId: String,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to deactivate account."))
    try {
      val resp = SupabaseNetworkClient.restApi.patchProfile(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$userId",
        patch = SupabaseProfilePatchDto(isDeactivated = true)
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Failed to deactivate account (${resp.code()}).")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to deactivate account.")))
    }
  }

  suspend fun updateProfilePrivacy(
    userId: String,
    isPrivate: Boolean,
    messagePrivacy: String? = null,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      var resp = SupabaseNetworkClient.restApi.patchProfile(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$userId",
        patch = SupabaseProfilePatchDto(
          isPrivateAccount = isPrivate,
          messagePrivacy = messagePrivacy
        )
      )
      if (!resp.isSuccessful && resp.code() == 400 && messagePrivacy != null) {
        resp = SupabaseNetworkClient.restApi.patchProfile(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idFilter = "eq.$userId",
          patch = SupabaseProfilePatchDto(isPrivateAccount = isPrivate)
        )
      }
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception("Failed to update privacy settings (${resp.code()})."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to update privacy settings.")))
    }
  }

  suspend fun checkUsernameAvailable(username: String): Boolean = withContext(Dispatchers.IO) {
    val clean = username.trim().lowercase().removePrefix("@")
    if (clean.length < 3 || clean == "null" || clean == "admin" || clean == "vybe" || clean == "support") {
      return@withContext false
    }
    if (!isConfigured) return@withContext true
    val authHeader = authHeaderFor()
    try {
      val rpcResp = SupabaseNetworkClient.restApi.checkUsernameAvailableRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcCheckUsernameRequest(username = clean)
      )
      if (rpcResp.isSuccessful && rpcResp.body() != null) {
        return@withContext rpcResp.body()!!
      }
    } catch (_: Exception) {}

    try {
      val resp = SupabaseNetworkClient.restApi.getProfileByUsername(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        usernameFilter = "eq.$clean"
      )
      if (resp.isSuccessful) {
        (resp.body() ?: emptyList()).isEmpty()
      } else {
        true
      }
    } catch (_: Exception) {
      true
    }
  }

  /**
   * Resolves Email, Phone Number, or @Username / VYBE ID via trusted server-side SECURITY DEFINER RPC
   * (`resolve_login_identifier`) first so client code never scrapes user emails/phones.
   */
  suspend fun resolveIdentifierSecurely(identifier: String): SupabaseResolvedIdentifierDto = withContext(Dispatchers.IO) {
    val trimmed = identifier.trim()
    if (trimmed.isBlank()) return@withContext SupabaseResolvedIdentifierDto(found = false)
    if (trimmed.contains("@") && trimmed.indexOf('@') > 0 && trimmed.contains(".")) {
      return@withContext SupabaseResolvedIdentifierDto(
        found = true,
        mode = "EMAIL",
        email = trimmed.lowercase()
      )
    }

    if (!isConfigured) {
      return@withContext SupabaseResolvedIdentifierDto(found = false)
    }

    val authHeader = authHeaderFor()
    try {
      val rpcResp = SupabaseNetworkClient.restApi.resolveLoginIdentifier(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcResolveIdentifierRequest(identifier = trimmed)
      )
      if (rpcResp.isSuccessful && rpcResp.body() != null) {
        val dto = rpcResp.body()!!
        if (dto.found) return@withContext dto
      }
    } catch (e: Exception) {
      Log.w(TAG, "resolveLoginIdentifier RPC notice: ${e.message}")
    }

    // Safe fallback if migration 0005 RPC is not yet deployed on target Supabase project
    val clean = trimmed.lowercase().removePrefix("@").removePrefix("vybe:")
    val phoneClean = trimmed.filter { it.isDigit() }
    if (phoneClean.length >= 7 && trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }) {
      val normalized = normalizePhoneE164(trimmed)
      try {
        val phoneResp = SupabaseNetworkClient.restApi.getProfileByPhone(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          phoneFilter = "eq.$normalized"
        )
        if (phoneResp.isSuccessful && !phoneResp.body().isNullOrEmpty()) {
          val p = phoneResp.body()!!.first()
          return@withContext SupabaseResolvedIdentifierDto(
            found = true,
            mode = if (!p.email.isNullOrBlank()) "EMAIL" else "PHONE",
            email = p.email,
            phone = p.phone ?: normalized
          )
        }
      } catch (_: Exception) {}
      return@withContext SupabaseResolvedIdentifierDto(
        found = true,
        mode = "PHONE",
        phone = normalized
      )
    }

    try {
      val resp = SupabaseNetworkClient.restApi.getProfileByUsername(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        usernameFilter = "eq.$clean"
      )
      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        val p = resp.body()!!.first()
        if (!p.email.isNullOrBlank()) {
          return@withContext SupabaseResolvedIdentifierDto(found = true, mode = "EMAIL", email = p.email, phone = p.phone)
        }
      }
    } catch (_: Exception) {}

    SupabaseResolvedIdentifierDto(found = false)
  }

  suspend fun resolveEmailForIdentifier(identifier: String): String? {
    val resolved = resolveIdentifierSecurely(identifier)
    return resolved.email?.takeIf { it.isNotBlank() }
  }

  suspend fun fetchAllProfiles(accessToken: String? = null): List<User> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext emptyList()
    try {
      val authHeader = authHeaderFor(accessToken)
      var resp = SupabaseNetworkClient.restApi.getProfiles(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        select = EXTENDED_PUBLIC_PROFILE_SELECT_COLUMNS
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.getProfiles(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          select = PUBLIC_PROFILE_SELECT_COLUMNS
        )
      }
      if (resp.isSuccessful && resp.body() != null) {
        return@withContext resp.body()!!.map { mapProfileDtoToUser(it) }
      } else {
        Log.w(TAG, "fetchAllProfiles HTTP ${resp.code()}: ${resp.errorBody()?.string()}")
      }
    } catch (e: Exception) {
      Log.w(TAG, "fetchAllProfiles exception: ${e.message}")
    }
    emptyList()
  }

  suspend fun searchProfilesRemoteResult(
    query: String,
    accessToken: String? = null
  ): Result<List<User>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val q = ProfileInputValidator.sanitizePostgrestSearchTerm(query)
    if (q.isBlank()) return@withContext Result.success(emptyList())
    try {
      val authHeader = authHeaderFor(accessToken)
      val extendedOrFilter = "(username.ilike.*$q*,display_name.ilike.*$q*,bio.ilike.*$q*,location.ilike.*$q*)"
      var resp = SupabaseNetworkClient.restApi.searchProfiles(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        orFilter = extendedOrFilter,
        select = EXTENDED_PUBLIC_PROFILE_SELECT_COLUMNS
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        val coreOrFilter = "(username.ilike.*$q*,display_name.ilike.*$q*,bio.ilike.*$q*)"
        resp = SupabaseNetworkClient.restApi.searchProfiles(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          orFilter = coreOrFilter,
          select = PUBLIC_PROFILE_SELECT_COLUMNS
        )
      }
      if (resp.isSuccessful && resp.body() != null) {
        return@withContext Result.success(resp.body()!!.map { mapProfileDtoToUser(it) })
      }
      val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Profile search failed (HTTP ${resp.code()}).")
      Result.failure(Exception(err))
    } catch (e: Exception) {
      Log.w(TAG, "searchProfilesRemoteResult exception: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to search profiles right now.")))
    }
  }

  suspend fun searchProfilesRemote(query: String, accessToken: String? = null): List<User> {
    return searchProfilesRemoteResult(query, accessToken).getOrDefault(emptyList())
  }

  suspend fun searchPostsRemoteResult(
    query: String,
    accessToken: String? = null
  ): Result<List<Post>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val q = ProfileInputValidator.sanitizePostgrestSearchTerm(query)
    if (q.isBlank()) return@withContext Result.success(emptyList())
    try {
      val authHeader = authHeaderFor(accessToken)
      val orFilter = "(caption.ilike.*$q*,location_name.ilike.*$q*)"
      var resp = SupabaseNetworkClient.restApi.searchPosts(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        orFilter = orFilter,
        select = "*,post_media(*),profiles:author_id($PUBLIC_PROFILE_SELECT_COLUMNS)"
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.searchPosts(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          orFilter = "(caption.ilike.*$q*)",
          select = "*,post_media(*)"
        )
      }
      if (!resp.isSuccessful || resp.body() == null) {
        val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Post search failed (HTTP ${resp.code()}).")
        return@withContext Result.failure(Exception(err))
      }
      val rawPosts = resp.body().orEmpty()
      val token = accessToken.orEmpty()
      val mapped = rawPosts.map { dto ->
        mapPostDtoToModel(dto, emptyMap(), null, emptySet(), token)
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Log.w(TAG, "searchPostsRemoteResult exception: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to search posts right now.")))
    }
  }

  suspend fun fetchMyOutgoingFollows(userId: String, accessToken: String? = null): List<SupabaseFollowDto> = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank()) return@withContext emptyList()
    try {
      val resp = SupabaseNetworkClient.restApi.getFollowsByFollower(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        followerIdFilter = "eq.$userId"
      )
      if (resp.isSuccessful) return@withContext resp.body() ?: emptyList()
    } catch (e: Exception) {
      Log.w(TAG, "fetchMyOutgoingFollows warning: ${e.message}")
    }
    emptyList()
  }

  suspend fun fetchMyIncomingFollows(userId: String, accessToken: String? = null): List<SupabaseFollowDto> = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank()) return@withContext emptyList()
    try {
      val resp = SupabaseNetworkClient.restApi.getFollowsByFollowed(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        followedIdFilter = "eq.$userId"
      )
      if (resp.isSuccessful) return@withContext resp.body() ?: emptyList()
    } catch (e: Exception) {
      Log.w(TAG, "fetchMyIncomingFollows warning: ${e.message}")
    }
    emptyList()
  }

  suspend fun fetchFollowListUsers(
    targetUserId: String,
    fetchFollowers: Boolean,
    accessToken: String? = null
  ): Result<List<User>> = withContext(Dispatchers.IO) {
    if (!isConfigured || targetUserId.isBlank()) {
      return@withContext Result.success(emptyList())
    }
    val authHeader = authHeaderFor(accessToken)
    try {
      val followsResp = if (fetchFollowers) {
        SupabaseNetworkClient.restApi.getFollowsByFollowed(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          followedIdFilter = "eq.$targetUserId"
        )
      } else {
        SupabaseNetworkClient.restApi.getFollowsByFollower(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          followerIdFilter = "eq.$targetUserId"
        )
      }
      if (!followsResp.isSuccessful) {
        return@withContext Result.failure(
          Exception(parseErrorMessage(followsResp.errorBody()?.string().orEmpty(), "Unable to load connections."))
        )
      }
      val acceptedRows = (followsResp.body() ?: emptyList()).filter { row ->
        row.status.isNullOrBlank() || row.status.equals("ACCEPTED", ignoreCase = true)
      }
      val peerIds = acceptedRows.mapNotNull { row ->
        val rawId = if (fetchFollowers) row.followerId else row.followedId
        rawId.takeIf { it.isNotBlank() && !it.equals(targetUserId, ignoreCase = true) }
      }.distinct()

      if (peerIds.isEmpty()) {
        return@withContext Result.success(emptyList())
      }

      val usersById = linkedMapOf<String, User>()
      for (chunk in peerIds.chunked(40)) {
        val profResp = SupabaseNetworkClient.restApi.getProfilesByIds(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idsInFilter = "in.(${chunk.joinToString(",")})"
        )
        if (profResp.isSuccessful) {
          profResp.body().orEmpty()
            .filter { !(it.isDeactivated ?: false) }
            .forEach { dto ->
              val mapped = mapProfileDtoToUser(dto)
              usersById[mapped.id] = mapped
            }
        } else if (usersById.isEmpty()) {
          return@withContext Result.failure(
            Exception(parseErrorMessage(profResp.errorBody()?.string().orEmpty(), "Unable to load profile details."))
          )
        }
      }

      val orderedUsers = peerIds.mapNotNull { usersById[it] }
      Result.success(orderedUsers)
    } catch (e: Exception) {
      Log.w(TAG, "fetchFollowListUsers warning: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to load connections.")))
    }
  }

  suspend fun followUser(
    followerId: String,
    followedId: String,
    isTargetPrivate: Boolean = false,
    accessToken: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success("ACCEPTED")
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Please sign in to follow users."))
    val desiredStatus = if (isTargetPrivate) "PENDING" else "ACCEPTED"
    try {
      var resp = SupabaseNetworkClient.restApi.insertFollow(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseFollowDto(followerId = followerId, followedId = followedId, status = desiredStatus)
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.insertFollow(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          body = SupabaseFollowDto(followerId = followerId, followedId = followedId, status = null)
        )
      }
      if (resp.isSuccessful) {
        val actualStatus = resp.body()?.firstOrNull()?.status ?: desiredStatus
        Result.success(actualStatus)
      } else {
        Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Unable to follow user.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while following user.")))
    }
  }

  suspend fun respondToFollowRequest(
    requesterId: String,
    myUserId: String,
    approve: Boolean,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      if (approve) {
        val resp = SupabaseNetworkClient.restApi.updateFollowStatus(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          followerFilter = "eq.$requesterId",
          followedFilter = "eq.$myUserId",
          body = mapOf("status" to "ACCEPTED")
        )
        if (resp.isSuccessful) Result.success(Unit)
        else Result.failure(Exception("Failed to approve follow request."))
      } else {
        val resp = SupabaseNetworkClient.restApi.deleteFollow(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          followerFilter = "eq.$requesterId",
          followedFilter = "eq.$myUserId"
        )
        if (resp.isSuccessful) Result.success(Unit)
        else Result.failure(Exception("Failed to decline follow request."))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to process follow request.")))
    }
  }

  suspend fun unfollowUser(followerId: String, followedId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.deleteFollow(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        followerFilter = "eq.$followerId",
        followedFilter = "eq.$followedId"
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to unfollow user."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while unfollowing.")))
    }
  }

  // =========================================================================
  // 3. BLOCKS, RESTRICTIONS & REPORTS
  // =========================================================================

  suspend fun fetchBlockedUserIds(userId: String, accessToken: String? = null): Set<String> = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank()) return@withContext emptySet()
    try {
      val resp = SupabaseNetworkClient.restApi.getBlocks(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        blockerIdFilter = "eq.$userId"
      )
      if (resp.isSuccessful) {
        return@withContext resp.body().orEmpty().map { it.blockedId }.toSet()
      }
    } catch (_: Exception) {}
    emptySet()
  }

  suspend fun blockUser(blockerId: String, blockedId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.insertBlock(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseBlockDto(blockerId = blockerId, blockedId = blockedId)
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to block user."))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun unblockUser(blockerId: String, blockedId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.deleteBlock(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        blockerFilter = "eq.$blockerId",
        blockedFilter = "eq.$blockedId"
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to unblock user."))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun fetchRestrictedUserIds(userId: String, accessToken: String? = null): Set<String> = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank()) return@withContext emptySet()
    try {
      val resp = SupabaseNetworkClient.restApi.getRestrictions(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        restrictorIdFilter = "eq.$userId"
      )
      if (resp.isSuccessful) {
        return@withContext resp.body().orEmpty().map { it.restrictedId }.toSet()
      }
    } catch (_: Exception) {}
    emptySet()
  }

  suspend fun setUserRestricted(
    restrictorId: String,
    restrictedId: String,
    restricted: Boolean,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(Unit)
    try {
      if (restricted) {
        SupabaseNetworkClient.restApi.insertRestriction(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          body = SupabaseRestrictionDto(restrictorId = restrictorId, restrictedId = restrictedId)
        )
      } else {
        SupabaseNetworkClient.restApi.deleteRestriction(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          restrictorFilter = "eq.$restrictorId",
          restrictedFilter = "eq.$restrictedId"
        )
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun submitReport(
    reporterId: String,
    targetType: String,
    targetId: String,
    reason: String,
    details: String = "",
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to submit report."))
    try {
      val resp = SupabaseNetworkClient.restApi.submitReport(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseReportInsertDto(
          reporterId = reporterId,
          targetType = targetType,
          targetId = targetId,
          reason = reason,
          adminNotes = details.ifBlank { null }
        )
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to submit report."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to submit report.")))
    }
  }

  // =========================================================================
  // 4. SUPABASE STORAGE UPLOAD, SIGNED URLS & OBJECT DELETION
  // =========================================================================

  /**
   * Uploads binary media to `<bucket>/<userId>/<fileName>` with live byte progress reporting.
   * For restricted/private buckets (`posts`, `stories`, `chat-media`), creates a signed URL when
   * configured as private, falling back cleanly to public object URL if the bucket is public.
   */
  suspend fun uploadMediaWithProgress(
    bucket: String,
    userId: String,
    fileName: String,
    bytes: ByteArray,
    mimeType: String,
    accessToken: String = "",
    isPrivateMedia: Boolean = false,
    onProgress: ((Int) -> Unit)? = null
  ): Result<UploadedStorageMedia> = withContext(Dispatchers.IO) {
    if (!isConfigured) {
      return@withContext Result.failure(IllegalStateException("Supabase backend not configured."))
    }
    var activeJwt = resolveValidAccessToken(accessToken)
      ?: return@withContext Result.failure(IllegalStateException("Please sign in again before uploading media."))

    try {
      val cleanBucket = bucket.trim()
      val cleanLeaf = fileName.trim().removePrefix("/")
      val cleanContentType = mimeType.trim().lowercase().ifBlank { "application/octet-stream" }
      val restrictedBuckets = setOf("chat-media", "business_docs")
      val cacheControlHeader = if (isPrivateMedia || cleanBucket in restrictedBuckets) {
        "private, max-age=0, must-revalidate"
      } else {
        "public, max-age=31536000, immutable"
      }

      fun buildObjectPathForJwt(jwt: String): String {
        val canonicalOwnerId = SupabaseConfig.extractJwtSubject(jwt)
          ?: userId.trim().lowercase().ifBlank { "shared" }
        val leafOnly = if (cleanLeaf.contains('/')) cleanLeaf.substringAfterLast('/') else cleanLeaf
        return "$canonicalOwnerId/$leafOnly"
      }

      fun executeUploadCall(jwt: String, objectPath: String): Pair<Int, String> {
        val uploadUrl = "${SupabaseConfig.supabaseUrl}/storage/v1/object/$cleanBucket/$objectPath"
        val body = ProgressRequestBody(
          bytes = bytes,
          contentType = cleanContentType.toMediaTypeOrNull(),
          onProgress = onProgress
        )
        val request = Request.Builder()
          .url(uploadUrl)
          .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
          .addHeader("Authorization", "Bearer $jwt")
          .addHeader("Content-Type", cleanContentType)
          .addHeader("cache-control", cacheControlHeader)
          .addHeader("x-upsert", "true")
          .post(body)
          .build()

        return SupabaseNetworkClient.storageHttpClient.newCall(request).execute().use { response ->
          response.code to response.body?.string().orEmpty()
        }
      }

      var objectPath = buildObjectPathForJwt(activeJwt)
      var (statusCode, respBody) = executeUploadCall(activeJwt, objectPath)

      if (statusCode in listOf(401, 403)) {
        val refreshed = forceRefreshSessionToken()
        if (!refreshed.isNullOrBlank() && refreshed != activeJwt) {
          activeJwt = refreshed
          objectPath = buildObjectPathForJwt(activeJwt)
          val retryOutcome = executeUploadCall(activeJwt, objectPath)
          statusCode = retryOutcome.first
          respBody = retryOutcome.second
        }
      }

      if (statusCode !in 200..299) {
        val parsed = parseErrorMessage(respBody, "Media upload failed (HTTP $statusCode).")
        return@withContext Result.failure(Exception(parsed))
      }

      val resolvedUrl = resolveAccessibleMediaUrl(cleanBucket, objectPath, activeJwt)
      Result.success(UploadedStorageMedia(url = resolvedUrl, storagePath = "$cleanBucket/$objectPath"))
    } catch (e: Exception) {
      Log.e(TAG, "Storage upload failed: ${e.message}", e)
      Result.failure(Exception(friendlyNetworkMessage(e, "Upload interrupted. Check your internet connection and retry.")))
    }
  }

  /**
   * Backward-compatible wrapper preserving existing signature.
   */
  suspend fun uploadMediaFile(
    bucket: String,
    fileName: String,
    bytes: ByteArray,
    mimeType: String,
    accessToken: String = ""
  ): Result<String> {
    val uid = SessionManager.get()?.userId ?: "shared"
    return uploadMediaWithProgress(
      bucket = bucket,
      userId = uid,
      fileName = fileName,
      bytes = bytes,
      mimeType = mimeType,
      accessToken = accessToken
    ).map { it.url }
  }

  /**
   * Generates a 7-day signed URL for private buckets (`posts`, `stories`, `chat-media`) so restricted media
   * cannot be scraped via unauthenticated public URLs; gracefully falls back to `/object/public/` if bucket is public.
   */
  suspend fun resolveAccessibleMediaUrl(
    bucket: String,
    objectPath: String,
    accessToken: String? = null
  ): String = withContext(Dispatchers.IO) {
    val publicUrl = "${SupabaseConfig.supabaseUrl}/storage/v1/object/public/$bucket/$objectPath"
    if (bucket == "avatars") return@withContext publicUrl

    val cacheKey = "$bucket/$objectPath"
    val now = System.currentTimeMillis()
    val cached = signedUrlCache[cacheKey]
    if (cached != null && cached.second > now) {
      return@withContext cached.first
    }

    val validJwt = resolveValidAccessToken(accessToken) ?: return@withContext publicUrl
    try {
      val signEndpoint = "${SupabaseConfig.supabaseUrl}/storage/v1/object/sign/$bucket/$objectPath"
      val reqBody = """{"expiresIn":604800}""".toRequestBody("application/json".toMediaTypeOrNull())
      val req = Request.Builder()
        .url(signEndpoint)
        .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
        .addHeader("Authorization", "Bearer $validJwt")
        .post(reqBody)
        .build()

      SupabaseNetworkClient.okHttpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) {
          val json = JSONObject(resp.body?.string().orEmpty())
          val signedPath = json.optString("signedURL", "").ifBlank { json.optString("signedUrl", "") }
          if (signedPath.isNotBlank()) {
            val fullSigned = if (signedPath.startsWith("http")) {
              signedPath
            } else if (signedPath.startsWith("/storage/v1")) {
              "${SupabaseConfig.supabaseUrl}$signedPath"
            } else {
              "${SupabaseConfig.supabaseUrl}/storage/v1$signedPath"
            }
            // Cache signed URL for 6 hours to keep feed & story loads instantaneous
            signedUrlCache[cacheKey] = Pair(fullSigned, now + 6L * 3_600_000L)
            return@withContext fullSigned
          }
        }
      }
    } catch (_: Exception) {}
    publicUrl
  }

  /**
   * Deletes an uploaded Storage object (`<bucket>/<objectPath>`) or parses it directly from a Supabase Storage URL.
   */
  suspend fun deleteStorageObject(
    storagePathOrUrl: String,
    accessToken: String = ""
  ): Boolean = withContext(Dispatchers.IO) {
    if (!isConfigured || storagePathOrUrl.isBlank()) return@withContext false
    val validJwt = resolveValidAccessToken(accessToken) ?: return@withContext false

    val parsedPair: Pair<String, String>? = extractBucketAndObjectPath(storagePathOrUrl)
    if (parsedPair == null) return@withContext false

    val (bucket, objectPath) = parsedPair
    try {
      val deleteUrl = "${SupabaseConfig.supabaseUrl}/storage/v1/object/$bucket/$objectPath"
      val req = Request.Builder()
        .url(deleteUrl)
        .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
        .addHeader("Authorization", "Bearer $validJwt")
        .delete()
        .build()
      SupabaseNetworkClient.okHttpClient.newCall(req).execute().use { resp ->
        resp.isSuccessful
      }
    } catch (e: Exception) {
      Log.w(TAG, "Storage object delete warning: ${e.message}")
      false
    }
  }

  private fun extractBucketAndObjectPath(storagePathOrUrl: String): Pair<String, String>? {
    val clean = storagePathOrUrl.substringBefore("?").trim()
    val markers = listOf(
      "/storage/v1/object/public/",
      "/storage/v1/object/sign/",
      "/storage/v1/object/authenticated/",
      "/storage/v1/object/"
    )
    for (marker in markers) {
      val idx = clean.indexOf(marker)
      if (idx >= 0) {
        val remainder = clean.substring(idx + marker.length)
        val slash = remainder.indexOf('/')
        if (slash > 0 && slash < remainder.length - 1) {
          return Pair(remainder.substring(0, slash), remainder.substring(slash + 1))
        }
      }
    }
    if (!clean.startsWith("http") && clean.contains('/')) {
      val slash = clean.indexOf('/')
      return Pair(clean.substring(0, slash), clean.substring(slash + 1))
    }
    return null
  }

  // =========================================================================
  // 5. POSTS, REELS, REACTIONS, SAVES & COMMENTS
  // =========================================================================

  suspend fun fetchPosts(
    currentUserId: String? = null,
    accessToken: String = "",
    offset: Int = 0,
    limit: Int = 40
  ): Result<List<Post>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    try {
      val authHeader = authHeaderFor(accessToken)
      var resp = SupabaseNetworkClient.restApi.getPosts(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        offset = offset,
        limit = limit
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getPosts(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          select = "*,post_media(*)",
          offset = offset,
          limit = limit
        )
      }
      if (!resp.isSuccessful || resp.body() == null) {
        val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Failed to load feed (HTTP ${resp.code()}).")
        return@withContext Result.failure(Exception(err))
      }

      val rawPosts = resp.body().orEmpty()
      val postIds = rawPosts.map { it.id }.filter { it.isNotBlank() }

      val aggregatedReactions = mutableMapOf<String, MutableMap<VybeReaction, Int>>()
      val myReactions = mutableMapOf<String, VybeReaction>()

      if (postIds.isNotEmpty()) {
        try {
          val inFilter = "in.(${postIds.joinToString(",")})"
          val allRResp = SupabaseNetworkClient.restApi.getReactionsForPosts(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            postIdsInFilter = inFilter
          )
          if (allRResp.isSuccessful) {
            // Deduplicate by (postId, userId) in case legacy DB had duplicate rows prior to migration 0009
            val seenPairs = HashSet<String>()
            allRResp.body().orEmpty().forEach { rDto ->
              val pairKey = "${rDto.postId}:${rDto.userId}"
              if (seenPairs.add(pairKey)) {
                val parsed = VybeReaction.fromWire(rDto.reactionType)
                val postMap = aggregatedReactions.getOrPut(rDto.postId) { mutableMapOf() }
                postMap[parsed] = (postMap[parsed] ?: 0) + 1
                if (!currentUserId.isNullOrBlank() && rDto.userId == currentUserId) {
                  myReactions[rDto.postId] = parsed
                }
              }
            }
          }
        } catch (_: Exception) {
          // Fallback to user-only reactions below if batch query fails
        }
      }

      if (!currentUserId.isNullOrBlank() && myReactions.isEmpty()) {
        try {
          val rResp = SupabaseNetworkClient.restApi.getMyReactions(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            userIdFilter = "eq.$currentUserId"
          )
          if (rResp.isSuccessful) {
            rResp.body().orEmpty().forEach { dto ->
              val reaction = VybeReaction.fromWire(dto.reactionType)
              myReactions[dto.postId] = reaction
            }
          }
        } catch (_: Exception) {}
      }

      val mySavedIds: Set<String> = if (!currentUserId.isNullOrBlank()) {
        try {
          val sResp = SupabaseNetworkClient.restApi.getMySavedPosts(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            userIdFilter = "eq.$currentUserId"
          )
          if (sResp.isSuccessful) sResp.body().orEmpty().map { it.postId }.toSet() else emptySet()
        } catch (_: Exception) { emptySet() }
      } else emptySet()

      val postsList = rawPosts.map { dto ->
        mapPostDtoToModel(dto, myReactions, aggregatedReactions[dto.id], mySavedIds, accessToken)
      }
      Result.success(postsList)
    } catch (e: Exception) {
      Log.e(TAG, "Error fetching posts: ${e.message}", e)
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to refresh feed.")))
    }
  }

  private suspend fun mapPostDtoToModel(
    dto: SupabasePostDto,
    myReactions: Map<String, VybeReaction>,
    liveReactionBreakdown: Map<VybeReaction, Int>?,
    mySavedIds: Set<String>,
    accessToken: String
  ): Post {
    val authorUser = if (dto.profiles != null) {
      mapProfileDtoToUser(dto.profiles)
    } else {
      User(id = dto.authorId, username = "vyber", displayName = "VYBE Member")
    }

    val sortedMedia = dto.postMedia?.sortedBy { it.displayOrder }.orEmpty()
    val knownBuckets = setOf("posts", "stories", "avatars", "chat-media")
    val mediaUrls = sortedMedia.map { media ->
      val sp = media.storagePath?.trim()
      if (!sp.isNullOrBlank() && sp.contains('/')) {
        val firstSeg = sp.substringBefore('/')
        val (bucket, obj) = if (firstSeg in knownBuckets) {
          firstSeg to sp.substringAfter('/')
        } else {
          "posts" to sp
        }
        resolveAccessibleMediaUrl(bucket, obj, accessToken)
      } else {
        val extracted = extractBucketAndObjectPath(media.mediaUrl)
        if (extracted != null) {
          resolveAccessibleMediaUrl(extracted.first, extracted.second, accessToken)
        } else {
          media.mediaUrl
        }
      }
    }
    val storagePaths = sortedMedia.mapNotNull { it.storagePath ?: extractBucketAndObjectPath(it.mediaUrl)?.let { p -> "${p.first}/${p.second}" } }
    val firstRatio = sortedMedia.firstOrNull()?.aspectRatio?.toFloat()

    val mediaType = try {
      val parsed = MediaType.valueOf(dto.mediaType ?: "TEXT")
      val anyVideoUrl = mediaUrls.any {
        it.contains(".mp4", true) || it.contains(".webm", true) || it.contains(".mov", true)
      }
      if (parsed == MediaType.IMAGE && anyVideoUrl) MediaType.VIDEO else parsed
    } catch (_: Exception) {
      if (mediaUrls.any { it.contains(".mp4", true) || it.contains(".webm", true) }) MediaType.VIDEO else MediaType.IMAGE
    }

    val moodZone = if (!dto.moodZone.isNullOrBlank()) {
      try { MoodType.valueOf(dto.moodZone) } catch (_: Exception) { null }
    } else null

    val myReaction = myReactions[dto.id]
    val dtoBreakdown = buildMap<VybeReaction, Int> {
      val vybe = (dto.pulseCount ?: 0).coerceAtLeast(0)
      val love = (dto.loveCount ?: 0).coerceAtLeast(0)
      val fire = (dto.flameCount ?: 0).coerceAtLeast(0)
      val haha = (dto.laughCount ?: 0).coerceAtLeast(0)
      val wow = (dto.wowCount ?: 0).coerceAtLeast(0)
      val hundred = ((dto.sparkCount ?: 0) + (dto.sadCount ?: 0) + (dto.waveCount ?: 0)).coerceAtLeast(0)
      if (vybe > 0) put(VybeReaction.VYBE, vybe)
      if (love > 0) put(VybeReaction.LOVE, love)
      if (fire > 0) put(VybeReaction.FIRE, fire)
      if (haha > 0) put(VybeReaction.HAHA, haha)
      if (wow > 0) put(VybeReaction.WOW, wow)
      if (hundred > 0) put(VybeReaction.HUNDRED, hundred)
    }
    val rawLikes = (dto.likesCount ?: 0).coerceAtLeast(0)
    val resolvedReactionsCount: Map<VybeReaction, Int> = when {
      !liveReactionBreakdown.isNullOrEmpty() -> liveReactionBreakdown
      dtoBreakdown.isNotEmpty() -> dtoBreakdown
      rawLikes > 0 -> mapOf((myReaction ?: VybeReaction.VYBE) to rawLikes)
      myReaction != null -> mapOf(myReaction to 1)
      else -> emptyMap()
    }
    val resolvedLikesCount = if (!liveReactionBreakdown.isNullOrEmpty()) {
      liveReactionBreakdown.values.sum()
    } else {
      maxOf(rawLikes, resolvedReactionsCount.values.sum())
    }

    return Post(
      id = dto.id,
      author = authorUser,
      caption = dto.caption ?: "",
      mediaUrls = mediaUrls,
      mediaType = mediaType,
      timestamp = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
      createdAtIso = dto.createdAt,
      likesCount = resolvedLikesCount,
      commentsCount = (dto.commentsCount ?: 0).coerceAtLeast(0),
      savesCount = (dto.savesCount ?: 0).coerceAtLeast(0),
      viewsCount = (dto.viewsCount ?: 0).coerceAtLeast(0),
      isLiked = myReaction != null,
      isSaved = mySavedIds.contains(dto.id),
      isArchived = dto.isArchived ?: false,
      isUnfiltered = dto.isUnfiltered ?: false,
      isVybesReel = (dto.isVybesReel ?: false) || mediaType == MediaType.REEL,
      moodZone = moodZone,
      audioTrackTitle = dto.musicTitle,
      locationName = dto.locationName,
      latitude = dto.latitude,
      longitude = dto.longitude,
      mediaAspectRatio = firstRatio,
      storagePaths = storagePaths,
      userReaction = myReaction,
      reactionsCount = resolvedReactionsCount
    )
  }

  /**
   * Fetches a single post by UUID for shared `/post/{postId}` deep links, enforcing RLS & archived rules.
   * Returns `Result.success(null)` if the post was deleted, archived, or belongs to a private account
   * that the viewer is not authorized to view.
   */
  suspend fun fetchPostById(
    postId: String,
    currentUserId: String? = null,
    accessToken: String = ""
  ): Result<Post?> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(null)
    val cleanId = postId.trim()
    if (cleanId.isBlank()) return@withContext Result.success(null)
    try {
      val authHeader = authHeaderFor(accessToken)
      var resp = SupabaseNetworkClient.restApi.getPostsByIds(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idsInFilter = "eq.$cleanId",
        select = "*,profiles:author_id($PUBLIC_PROFILE_SELECT_COLUMNS),post_media(*)"
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getPostsByIds(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idsInFilter = "eq.$cleanId",
          select = "*,post_media(*)"
        )
      }
      if (!resp.isSuccessful) {
        val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Unable to load shared post.")
        return@withContext Result.failure(Exception(err))
      }
      val dto = resp.body()?.firstOrNull() ?: return@withContext Result.success(null)
      if (dto.isArchived == true) {
        return@withContext Result.success(null)
      }
      val myReactions = mutableMapOf<String, VybeReaction>()
      val breakdown = mutableMapOf<VybeReaction, Int>()
      try {
        val rResp = SupabaseNetworkClient.restApi.getReactionsForPosts(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          postIdsInFilter = "in.($cleanId)"
        )
        if (rResp.isSuccessful) {
          rResp.body().orEmpty().forEach { rDto ->
            val rx = VybeReaction.fromWire(rDto.reactionType)
            breakdown[rx] = (breakdown[rx] ?: 0) + 1
            if (!currentUserId.isNullOrBlank() && rDto.userId == currentUserId) {
              myReactions[cleanId] = rx
            }
          }
        }
      } catch (_: Exception) {}
      val mapped = mapPostDtoToModel(dto, myReactions, breakdown, emptySet(), accessToken)
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to open shared post.")))
    }
  }

  /**
   * Idempotent post creation: checks `client_upload_id` first if retrying so retries NEVER create duplicate posts!
   */
  suspend fun createPostOnSupabase(
    post: Post,
    accessToken: String = ""
  ): Result<Post> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(IllegalStateException("Session expired. Please sign in again."))

    try {
      // Deduplication check on retry
      if (!post.clientUploadId.isNullOrBlank()) {
        try {
          val existing = SupabaseNetworkClient.restApi.getPostByClientUploadId(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            clientUploadFilter = "eq.${post.clientUploadId}"
          )
          if (existing.isSuccessful && !existing.body().isNullOrEmpty()) {
            val dto = existing.body()!!.first()
            return@withContext Result.success(post.copy(id = dto.id))
          }
        } catch (_: Exception) {}
      }

      val insertDto = SupabasePostInsertDto(
        authorId = post.author.id,
        caption = post.caption,
        mediaType = post.mediaType.name,
        moodZone = post.moodZone?.name,
        locationName = post.locationName,
        latitude = post.latitude,
        longitude = post.longitude,
        musicTitle = post.audioTrackTitle,
        clientUploadId = post.clientUploadId,
        isUnfiltered = post.isUnfiltered,
        isVybesReel = post.isVybesReel,
        viewsCount = 0
      )

      var postResp = SupabaseNetworkClient.restApi.insertPost(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        post = insertDto
      )

      // Fallback 1: If DB's mood_type_enum hasn't run migration 0005 yet (e.g. GENERAL/MOTIVATIONAL), retry with moodZone = null
      if (!postResp.isSuccessful && postResp.code() == 400 && insertDto.moodZone != null) {
        postResp = SupabaseNetworkClient.restApi.insertPost(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          post = insertDto.copy(moodZone = null)
        )
      }

      // Fallback 2: Backward-compatible fallback if migration 0004 columns aren't applied yet
      if (!postResp.isSuccessful && postResp.code() == 400) {
        postResp = SupabaseNetworkClient.restApi.insertPostLegacy(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          post = SupabasePostLegacyInsertDto(
            authorId = post.author.id,
            caption = post.caption,
            mediaType = post.mediaType.name,
            moodZone = null,
            isUnfiltered = post.isUnfiltered,
            isVybesReel = post.isVybesReel,
            viewsCount = 0
          )
        )
      }

      if (postResp.isSuccessful && !postResp.body().isNullOrEmpty()) {
        val createdRow = postResp.body()!!.first()
        val createdId = createdRow.id
        val createdIso = createdRow.createdAt ?: TimestampUtils.nowIsoUtc()

        if (post.mediaUrls.isNotEmpty()) {
          val mediaTypeStr = if (post.mediaType == MediaType.VIDEO || post.mediaType == MediaType.REEL) "VIDEO" else "IMAGE"
          post.mediaUrls.forEachIndexed { index, url ->
            val sp = post.storagePaths.getOrNull(index)
            val mediaDto = SupabasePostMediaInsertDto(
              postId = createdId,
              mediaUrl = url,
              mediaType = mediaTypeStr,
              displayOrder = index,
              aspectRatio = post.mediaAspectRatio?.toDouble(),
              storagePath = sp
            )
            var mResp = SupabaseNetworkClient.restApi.insertPostMedia(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = authHeader,
              media = mediaDto
            )
            if (!mResp.isSuccessful && mResp.code() == 400) {
              mResp = SupabaseNetworkClient.restApi.insertPostMediaLegacy(
                apiKey = SupabaseConfig.supabaseAnonKey,
                authHeader = authHeader,
                media = SupabasePostMediaLegacyDto(
                  postId = createdId,
                  mediaUrl = url,
                  mediaType = mediaTypeStr,
                  displayOrder = index
                )
              )
            }
            if (!mResp.isSuccessful) {
              // Roll back partial post row if media record insertion failed!
              try {
                SupabaseNetworkClient.restApi.deletePost(
                  apiKey = SupabaseConfig.supabaseAnonKey,
                  authHeader = authHeader,
                  idFilter = "eq.$createdId"
                )
              } catch (_: Exception) {}
              return@withContext Result.failure(Exception("Failed to attach media metadata (HTTP ${mResp.code()})."))
            }
          }
        }

        Result.success(
          post.copy(
            id = createdId,
            createdAtIso = createdIso,
            timestamp = TimestampUtils.formatRelative(createdIso, "Just now")
          )
        )
      } else {
        val err = parseErrorMessage(postResp.errorBody()?.string().orEmpty(), "Post creation failed (HTTP ${postResp.code()}).")
        Result.failure(Exception(err))
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed creating post: ${e.message}", e)
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to publish post. Check your connection and retry.")))
    }
  }

  /**
   * Deletes the post database row AND removes all associated Supabase Storage objects.
   */
  suspend fun deletePostOnSupabase(
    postId: String,
    mediaToCleanup: List<String> = emptyList(),
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to delete post."))
    try {
      val resp = SupabaseNetworkClient.restApi.deletePost(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$postId"
      )
      if (resp.isSuccessful) {
        mediaToCleanup.distinct().forEach { pathOrUrl ->
          deleteStorageObject(pathOrUrl, accessToken)
        }
        Result.success(Unit)
      } else {
        Result.failure(Exception("Failed to delete post (HTTP ${resp.code()})."))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while deleting post.")))
    }
  }

  suspend fun setPostArchived(
    postId: String,
    archived: Boolean,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.patchPost(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$postId",
        body = mapOf("is_archived" to archived)
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to update post archive state."))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun setPostReaction(
    postId: String,
    userId: String,
    reaction: VybeReaction?,
    accessToken: String = "",
    expectedLikesCount: Int? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.failure(Exception("Sign in required."))
    try {
      val result = if (reaction == null) {
        val resp = SupabaseNetworkClient.restApi.deleteReaction(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          postIdFilter = "eq.$postId",
          userIdFilter = "eq.$userId"
        )
        if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to remove reaction."))
      } else {
        var resp = SupabaseNetworkClient.restApi.upsertReaction(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          onConflict = "post_id,user_id",
          reaction = SupabaseReactionDto(postId = postId, userId = userId, reactionType = reaction.toWire())
        )
        if (!resp.isSuccessful) {
          // Safe delete-then-insert fallback in case legacy DB lacked composite unique index or UPDATE policy
          SupabaseNetworkClient.restApi.deleteReaction(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            postIdFilter = "eq.$postId",
            userIdFilter = "eq.$userId"
          )
          resp = SupabaseNetworkClient.restApi.upsertReaction(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            onConflict = "post_id,user_id",
            reaction = SupabaseReactionDto(postId = postId, userId = userId, reactionType = reaction.toWire())
          )
        }
        if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to react to post."))
      }

      if (result.isSuccess && expectedLikesCount != null) {
        try {
          SupabaseNetworkClient.restApi.patchPostCounts(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            idFilter = "eq.$postId",
            body = mapOf("likes_count" to expectedLikesCount.coerceAtLeast(0))
          )
        } catch (_: Exception) {
          // Non-fatal if author-only RLS restricts direct post counter patch; post_reactions remains authoritative
        }
      }
      result
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun setPostSaved(
    postId: String,
    userId: String,
    save: Boolean,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.failure(Exception("Sign in required."))
    try {
      if (save) {
        SupabaseNetworkClient.restApi.insertSavedPost(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          body = SupabaseSavedPostDto(userId = userId, postId = postId)
        )
      } else {
        SupabaseNetworkClient.restApi.deleteSavedPost(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          userIdFilter = "eq.$userId",
          postIdFilter = "eq.$postId"
        )
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun fetchCommentsForPost(
    postId: String,
    accessToken: String = ""
  ): Result<List<PostComment>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    try {
      val resp = SupabaseNetworkClient.restApi.getComments(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        postIdFilter = "eq.$postId"
      )
      if (resp.isSuccessful && resp.body() != null) {
        val mapped = resp.body()!!.map { dto ->
          val author = dto.profiles?.let { mapProfileDtoToUser(it) }
            ?: User(id = dto.authorId, username = "vyber", displayName = "VYBE Member")
          PostComment(
            id = dto.id ?: "c_${System.currentTimeMillis()}",
            postId = dto.postId,
            author = author,
            content = dto.content,
            timestamp = TimestampUtils.formatRelative(dto.createdAt, "Just now"),
            createdAtIso = dto.createdAt
          )
        }
        Result.success(mapped)
      } else {
        Result.failure(Exception("Failed to load comments"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun addComment(
    postId: String,
    authorId: String,
    content: String,
    accessToken: String = ""
  ): Result<SupabaseCommentDto> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase not configured"))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Please sign in to comment."))
    try {
      val resp = SupabaseNetworkClient.restApi.insertComment(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        comment = SupabaseCommentInsertDto(postId = postId, authorId = authorId, content = content)
      )
      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        Result.success(resp.body()!!.first())
      } else {
        Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Failed to post comment.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to post comment.")))
    }
  }

  suspend fun recordPostView(
    postId: String,
    viewerId: String? = null,
    accessToken: String = ""
  ): Result<Int> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(1)
    try {
      val resp = SupabaseNetworkClient.restApi.incrementPostView(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        request = SupabaseRpcIncrementViewRequest(postId = postId, viewerId = viewerId)
      )
      if (resp.isSuccessful && resp.body() != null) {
        Result.success(resp.body()!!)
      } else {
        Result.failure(Exception("View increment skipped"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  // =========================================================================
  // 6. STORIES, PERSISTENT STORY VIEWS & VYBE MATCHES
  // =========================================================================

  suspend fun fetchActiveStories(
    currentUserId: String,
    accessToken: String = ""
  ): Result<List<Story>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken)
    try {
      val nowIso = formatIsoUtc(System.currentTimeMillis())
      var resp = SupabaseNetworkClient.restApi.getActiveStories(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        expiresAtFilter = "gt.$nowIso"
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getActiveStories(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          expiresAtFilter = "gt.$nowIso",
          select = "*"
        )
      }
      if (!resp.isSuccessful || resp.body() == null) {
        return@withContext Result.failure(Exception("Unable to load stories (${resp.code()})."))
      }

      val viewedStoryIds: Set<String> = if (currentUserId.isNotBlank()) {
        try {
          val vResp = SupabaseNetworkClient.restApi.getMyStoryViews(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            viewerIdFilter = "eq.$currentUserId"
          )
          if (vResp.isSuccessful) vResp.body().orEmpty().map { it.storyId }.toSet() else emptySet()
        } catch (_: Exception) { emptySet() }
      } else emptySet()

      val stories = resp.body()!!.mapNotNull { dto ->
        val id = dto.id ?: return@mapNotNull null
        val expiresMillis = parseIsoMillis(dto.expiresAt)
        if (expiresMillis != null && expiresMillis <= System.currentTimeMillis()) {
          return@mapNotNull null
        }
        val remainingHours = if (expiresMillis != null) {
          (((expiresMillis - System.currentTimeMillis()) / 3_600_000L).toInt()).coerceIn(1, 24)
        } else 24

        val author = dto.profiles?.let { mapProfileDtoToUser(it) }
          ?: User(id = dto.authorId, username = "vyber", displayName = "VYBE Member")

        val knownStoryBuckets = setOf("stories", "posts", "avatars", "chat-media")
        val resolvedMediaUrl = if (!dto.storagePath.isNullOrBlank() && dto.storagePath.contains('/')) {
          val sp = dto.storagePath.trim()
          val firstSeg = sp.substringBefore('/')
          val (bucket, obj) = if (firstSeg in knownStoryBuckets) {
            firstSeg to sp.substringAfter('/')
          } else {
            "stories" to sp
          }
          resolveAccessibleMediaUrl(bucket, obj, accessToken)
        } else {
          val extracted = extractBucketAndObjectPath(dto.mediaUrl)
          if (extracted != null) {
            resolveAccessibleMediaUrl(extracted.first, extracted.second, accessToken)
          } else {
            dto.mediaUrl
          }
        }

        val mediaType = try {
          StoryMediaType.valueOf(dto.resolvedMediaType)
        } catch (_: Exception) {
          if (resolvedMediaUrl.contains(".mp4", true) || resolvedMediaUrl.contains(".webm", true)) {
            StoryMediaType.VIDEO
          } else StoryMediaType.PHOTO
        }

        val audience = try {
          StoryAudience.valueOf(dto.audience ?: "EVERYONE")
        } catch (_: Exception) {
          StoryAudience.EVERYONE
        }

        Story(
          id = id,
          author = author,
          mediaUrl = resolvedMediaUrl,
          caption = dto.caption ?: "",
          mediaType = mediaType,
          audience = audience,
          musicTrackTitle = dto.musicTitle,
          timestamp = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
          expiresHoursRemaining = remainingHours,
          isViewed = viewedStoryIds.contains(id),
          reactionsCount = 0,
          location = dto.locationName,
          textBackgroundColor = dto.textBgKey,
          createdAtIso = dto.createdAt,
          expiresAtIso = dto.expiresAt,
          storagePath = dto.storagePath,
          clientUploadId = dto.clientUploadId
        )
      }

      Result.success(stories)
    } catch (e: Exception) {
      Log.w(TAG, "fetchActiveStories error: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to sync stories.")))
    }
  }

  suspend fun createStoryOnSupabase(
    story: Story,
    accessToken: String = ""
  ): Result<Story> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(IllegalStateException("Please sign in again to share a story."))

    try {
      val canonicalAuthorId = SupabaseConfig.extractJwtSubject(
        resolveValidAccessToken(accessToken)
      ) ?: story.author.id
      val expiresIso = formatIsoUtc(System.currentTimeMillis() + 24L * 3_600_000L)
      val audienceStr = when (story.audience) {
        StoryAudience.VYBE_MATCHES, StoryAudience.CLOSE_FRIENDS -> "VYBE_MATCHES"
        StoryAudience.FOLLOWERS -> "FOLLOWERS"
        StoryAudience.ONLY_ME -> "ONLY_ME"
        else -> "EVERYONE"
      }

      val dto = SupabaseStoryInsertDto(
        authorId = canonicalAuthorId,
        mediaUrl = story.mediaUrl.ifBlank { "text://story" },
        mediaType = story.mediaType.name,
        caption = story.caption,
        audience = audienceStr,
        musicTitle = story.musicTrackTitle,
        locationName = story.location,
        textBgKey = story.textBackgroundColor,
        storagePath = story.storagePath,
        clientUploadId = story.clientUploadId,
        expiresAt = expiresIso
      )

      var activeAuthHeader = authHeader
      var resp = SupabaseNetworkClient.restApi.insertStory(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = activeAuthHeader,
        story = dto
      )
      if (!resp.isSuccessful && resp.code() in listOf(401, 403)) {
        val refreshed = forceRefreshSessionToken()
        val refreshedHeader = SupabaseConfig.buildAuthHeader(refreshed)
        if (!refreshedHeader.isNullOrBlank() && refreshedHeader != activeAuthHeader) {
          activeAuthHeader = refreshedHeader
          resp = SupabaseNetworkClient.restApi.insertStory(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = activeAuthHeader,
            story = dto.copy(authorId = SupabaseConfig.extractJwtSubject(refreshed) ?: canonicalAuthorId)
          )
        }
      }
      if (!resp.isSuccessful && resp.code() == 400) {
        resp = SupabaseNetworkClient.restApi.insertStoryLegacy(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = activeAuthHeader,
          story = SupabaseStoryLegacyInsertDto(
            authorId = canonicalAuthorId,
            mediaUrl = story.mediaUrl.ifBlank { "text://story" },
            storyType = story.mediaType.name,
            caption = story.caption,
            expiresAt = expiresIso
          )
        )
      }

      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        val created = resp.body()!!.first()
        val createdIso = created.createdAt ?: TimestampUtils.nowIsoUtc()
        Result.success(
          story.copy(
            id = created.id ?: story.id,
            timestamp = TimestampUtils.formatRelative(createdIso, "Just now"),
            expiresHoursRemaining = 24,
            createdAtIso = createdIso,
            expiresAtIso = created.expiresAt ?: expiresIso
          )
        )
      } else {
        val err = parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Unable to publish story (${resp.code()}).")
        Result.failure(Exception(err))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error while publishing story.")))
    }
  }

  suspend fun markStoryViewedOnSupabase(
    storyId: String,
    viewerId: String,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured || storyId.isBlank() || viewerId.isBlank()) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(Unit)
    try {
      val resp = SupabaseNetworkClient.restApi.upsertStoryView(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        view = SupabaseStoryViewDto(storyId = storyId, viewerId = viewerId)
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception("Story view sync pending"))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun fetchStoryViewerIdsOnSupabase(
    storyId: String,
    accessToken: String = ""
  ): List<String> = withContext(Dispatchers.IO) {
    if (!isConfigured || storyId.isBlank()) return@withContext emptyList()
    val authHeader = authHeaderFor(accessToken) ?: return@withContext emptyList()
    try {
      val resp = SupabaseNetworkClient.restApi.getStoryViewsForStory(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        storyIdFilter = "eq.$storyId"
      )
      if (resp.isSuccessful) {
        resp.body().orEmpty().map { it.viewerId }.distinct()
      } else {
        emptyList()
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  suspend fun deleteStoryOnSupabase(
    storyId: String,
    storagePathOrUrl: String? = null,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.deleteStory(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$storyId"
      )
      if (resp.isSuccessful) {
        if (!storagePathOrUrl.isNullOrBlank() && !storagePathOrUrl.startsWith("text://")) {
          deleteStorageObject(storagePathOrUrl, accessToken)
        }
        Result.success(Unit)
      } else {
        Result.failure(Exception("Failed to delete story (${resp.code()})."))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to delete story.")))
    }
  }

  suspend fun fetchVybeMatchUserIds(
    userId: String,
    accessToken: String = ""
  ): Result<Set<String>> = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank()) return@withContext Result.success(emptySet())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptySet())
    try {
      val resp = SupabaseNetworkClient.restApi.getVybeMatches(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = "eq.$userId"
      )
      if (resp.isSuccessful && resp.body() != null) {
        Result.success(resp.body()!!.map { it.matchedUserId }.toSet())
      } else {
        Result.failure(Exception("Unable to load VYBE Matches"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun addVybeMatch(
    userId: String,
    matchedUserId: String,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.insertVybeMatch(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseVybeMatchDto(userId = userId, matchedUserId = matchedUserId)
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Could not add VYBE Match.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error updating VYBE Matches.")))
    }
  }

  suspend fun removeVybeMatch(
    userId: String,
    matchedUserId: String,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.deleteVybeMatch(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = "eq.$userId",
        matchedUserIdFilter = "eq.$matchedUserId"
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception("Could not remove VYBE Match."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error updating VYBE Matches.")))
    }
  }

  // =========================================================================
  // 7. MESSAGING & CONVERSATIONS (REAL USER-OWNED INBOX ONLY)
  // =========================================================================

  suspend fun fetchConversationsForUser(
    myUserId: String,
    blockedIds: Set<String> = emptySet(),
    restrictedIds: Set<String> = emptySet(),
    accessToken: String = ""
  ): Result<List<Conversation>> = withContext(Dispatchers.IO) {
    if (!isConfigured || myUserId.isBlank()) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      val myMembershipsResp = SupabaseNetworkClient.restApi.getMyConversationMemberships(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = "eq.$myUserId"
      )
      if (!myMembershipsResp.isSuccessful || myMembershipsResp.body().isNullOrEmpty()) {
        return@withContext Result.success(emptyList())
      }

      val myMemberships = myMembershipsResp.body()!!
      val convIds = myMemberships.map { it.conversationId }.distinct()
      val inFilter = "in.(${convIds.joinToString(",")})"

      val allMembersResp = SupabaseNetworkClient.restApi.getMembersForConversations(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        conversationIdsInFilter = inFilter
      )
      val membersByConv = allMembersResp.body().orEmpty().groupBy { it.conversationId }

      val conversations = myMemberships.mapNotNull { myMember ->
        val convId = myMember.conversationId
        val convMeta = myMember.conversations
        val isGroup = convMeta?.isGroup ?: false
        val participants = membersByConv[convId].orEmpty()
        val peerMembers = participants.filter { !it.userId.equals(myUserId, ignoreCase = true) }
        val peerDtos = peerMembers.mapNotNull { it.profiles }
        val peerUser = peerDtos.firstOrNull()?.let { mapProfileDtoToUser(it) }
          ?: if (!isGroup) {
            val fallbackMember = peerMembers.firstOrNull() ?: return@mapNotNull null
            User(
              id = fallbackMember.userId,
              username = "vybe_${fallbackMember.userId.take(6).lowercase()}",
              displayName = "VYBE Member"
            )
          } else {
            User(id = convId, username = "group", displayName = convMeta?.groupName ?: "Group")
          }

        val msgResp = SupabaseNetworkClient.restApi.getMessages(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          conversationIdFilter = "eq.$convId",
          order = "created_at.desc",
          limit = 60
        )
        val rawMessages = msgResp.body().orEmpty().asReversed()
        val mappedMessages = rawMessages
          .filter { m -> m.isDeletedForEveryone != true }
          .map { m ->
            DirectMessage(
              id = m.id ?: "m_${System.currentTimeMillis()}",
              senderId = m.senderId,
              text = m.content,
              timestamp = TimestampUtils.formatMessageTime(m.createdAt, "Now"),
              createdAtIso = m.createdAt,
              isMe = m.senderId.equals(myUserId, ignoreCase = true),
              mediaUrl = m.mediaUrl,
              mediaType = m.mediaType ?: "TEXT",
              isDeletedForEveryone = false,
              replyToId = m.replyToMessageId,
              status = MessageStatus.SENT
            )
          }
        val lastMsg = mappedMessages.lastOrNull()
        val lastIso = lastMsg?.createdAtIso ?: convMeta?.updatedAt ?: convMeta?.createdAt

        Conversation(
          id = convId,
          peerUser = peerUser,
          lastMessage = lastMsg?.text ?: "Conversation started",
          lastMessageTimestamp = TimestampUtils.formatRelative(lastIso, lastMsg?.timestamp ?: "Recently"),
          lastMessageCreatedAtIso = lastIso,
          unreadCount = 0,
          isGroup = isGroup,
          groupName = convMeta?.groupName,
          groupMembers = participants.mapNotNull { it.profiles?.let { p -> mapProfileDtoToUser(p) } },
          messages = mappedMessages,
          isHidden = myMember.isHidden ?: false,
          chatTheme = myMember.chatTheme ?: "DEFAULT",
          customNickname = myMember.customNickname,
          isMuted = myMember.isMuted ?: false,
          isBlocked = blockedIds.contains(peerUser.id),
          isRestricted = restrictedIds.contains(peerUser.id)
        )
      }

      Result.success(conversations)
    } catch (e: Exception) {
      Log.w(TAG, "fetchConversationsForUser warning: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to sync inbox.")))
    }
  }

  private val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

  fun isValidUuid(value: String?): Boolean {
    return !value.isNullOrBlank() && uuidRegex.matches(value.trim())
  }

  private fun extractUuidFromRpcPayload(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim().removeSurrounding("\"")
    if (isValidUuid(trimmed)) return trimmed
    return Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
      .find(raw)
      ?.value
  }

  suspend fun getOrCreateDirectConversation(
    myUserId: String,
    peerUserId: String,
    accessToken: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase not configured."))
    var authHeader = authHeaderFor(accessToken)
    if (authHeader == null) {
      val refreshed = forceRefreshSessionToken()
      authHeader = SupabaseConfig.buildAuthHeader(refreshed)
    }
    if (authHeader == null) {
      return@withContext Result.failure(Exception("Please sign in to send messages."))
    }

    try {
      // 0. Reuse existing 1-on-1 conversation if both users are already members
      try {
        val myMembershipsResp = SupabaseNetworkClient.restApi.getMyConversationMemberships(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          userIdFilter = "eq.$myUserId"
        )
        val nonGroupIds = myMembershipsResp.body().orEmpty()
          .filter { it.conversations?.isGroup != true }
          .sortedByDescending { it.conversations?.updatedAt ?: it.conversations?.createdAt ?: "" }
          .map { it.conversationId }
          .filter { isValidUuid(it) }
          .distinct()
        if (nonGroupIds.isNotEmpty()) {
          val membersResp = SupabaseNetworkClient.restApi.getMembersForConversations(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            conversationIdsInFilter = "in.(${nonGroupIds.joinToString(",")})"
          )
          val grouped = membersResp.body().orEmpty().groupBy { it.conversationId }
          val matchedExistingId = nonGroupIds.firstOrNull { cid ->
            grouped[cid].orEmpty().any { m -> m.userId.equals(peerUserId, ignoreCase = true) }
          }
          if (!matchedExistingId.isNullOrBlank()) {
            return@withContext Result.success(matchedExistingId)
          }
        }
      } catch (_: Exception) {
        // Proceed to RPC / creation fallback
      }

      // 1. Atomic server-side RPC passing both p_peer_id and p_other_user_id (avoids PostgREST HTTP 300 PGRST203)
      val rpcResp = SupabaseNetworkClient.restApi.getOrCreateDirectConversation(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcPeerConversationRequest(peerId = peerUserId, otherUserId = peerUserId)
      )
      if (rpcResp.isSuccessful) {
        val parsedUuid = extractUuidFromRpcPayload(rpcResp.body()?.string())
        if (!parsedUuid.isNullOrBlank()) {
          return@withContext Result.success(parsedUuid)
        }
      } else if (rpcResp.code() != 404 && rpcResp.code() != 300) {
        val rawErr = rpcResp.errorBody()?.string().orEmpty()
        val rpcErr = parseErrorMessage(rawErr, "")
        Log.w(TAG, "getOrCreateDirectConversation RPC HTTP ${rpcResp.code()}: $rawErr")
        if (rpcErr.contains("Mutual follow", true) ||
          rpcErr.contains("disabled", true) ||
          rpcErr.contains("block", true) ||
          rpcErr.contains("private", true)
        ) {
          return@withContext Result.failure(Exception(rpcErr))
        }
      }

      // 2. RLS-safe direct table creation using client-generated UUID + Prefer: return=minimal
      //    (avoids SELECT RETURNING * failing before conversation_members rows exist)
      val generatedConvId = java.util.UUID.randomUUID().toString()
      val minConvResp = SupabaseNetworkClient.restApi.insertConversationMinimal(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        conversation = SupabaseConversationInsertDto(
          id = generatedConvId,
          isGroup = false,
          createdBy = myUserId
        )
      )
      if (minConvResp.isSuccessful) {
        val membersResp = SupabaseNetworkClient.restApi.insertConversationMembers(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          members = listOf(
            SupabaseConversationMemberInsertDto(conversationId = generatedConvId, userId = myUserId),
            SupabaseConversationMemberInsertDto(conversationId = generatedConvId, userId = peerUserId)
          )
        )
        if (membersResp.isSuccessful) {
          return@withContext Result.success(generatedConvId)
        } else {
          Log.w(TAG, "insertConversationMembers minimal HTTP ${membersResp.code()}: ${membersResp.errorBody()?.string()}")
        }
      } else {
        Log.w(TAG, "insertConversationMinimal HTTP ${minConvResp.code()}: ${minConvResp.errorBody()?.string()}")
      }

      // 3. Legacy representation fallback
      val convResp = SupabaseNetworkClient.restApi.insertConversation(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        conversation = SupabaseConversationInsertDto(isGroup = false, createdBy = myUserId)
      )
      if (convResp.isSuccessful && !convResp.body().isNullOrEmpty()) {
        val convId = convResp.body()!!.first().id ?: return@withContext Result.failure(Exception("Missing conversation ID."))
        val membersResp = SupabaseNetworkClient.restApi.insertConversationMembers(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          members = listOf(
            SupabaseConversationMemberInsertDto(conversationId = convId, userId = myUserId),
            SupabaseConversationMemberInsertDto(conversationId = convId, userId = peerUserId)
          )
        )
        if (membersResp.isSuccessful) {
          return@withContext Result.success(convId)
        }
      }
      Result.failure(Exception("Unable to start conversation right now. Please try again."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to open conversation.")))
    }
  }

  suspend fun createRemoteGroupConversation(
    creatorId: String,
    groupName: String,
    memberIds: List<String>,
    accessToken: String = ""
  ): Result<String> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase not configured."))
    var authHeader = authHeaderFor(accessToken)
    if (authHeader == null) {
      val refreshed = forceRefreshSessionToken()
      authHeader = SupabaseConfig.buildAuthHeader(refreshed)
    }
    if (authHeader == null) {
      return@withContext Result.failure(Exception("Please sign in to create a group."))
    }

    try {
      val generatedGroupId = java.util.UUID.randomUUID().toString()
      val minResp = SupabaseNetworkClient.restApi.insertConversationMinimal(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        conversation = SupabaseConversationInsertDto(
          id = generatedGroupId,
          createdBy = creatorId,
          isGroup = true,
          groupName = groupName.trim().ifBlank { "VYBE Group" }
        )
      )
      if (minResp.isSuccessful) {
        val allParticipantIds = (listOf(creatorId) + memberIds)
          .map { it.trim() }
          .filter { isValidUuid(it) }
          .distinct()
        val membersResp = SupabaseNetworkClient.restApi.insertConversationMembers(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          members = allParticipantIds.map { uid ->
            SupabaseConversationMemberInsertDto(conversationId = generatedGroupId, userId = uid)
          }
        )
        if (membersResp.isSuccessful) {
          return@withContext Result.success(generatedGroupId)
        } else {
          Log.w(TAG, "createRemoteGroupConversation members HTTP ${membersResp.code()}: ${membersResp.errorBody()?.string()}")
        }
      }
      Result.failure(Exception("Unable to create group conversation."))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to create group conversation.")))
    }
  }

  suspend fun sendMessage(
    conversationId: String,
    senderId: String,
    content: String,
    mediaUrl: String? = null,
    mediaType: String = "TEXT",
    replyToId: String? = null,
    accessToken: String = ""
  ): Result<SupabaseMessageDto> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase not configured"))
    var authHeader = authHeaderFor(accessToken)
    if (authHeader == null) {
      val refreshed = forceRefreshSessionToken()
      authHeader = SupabaseConfig.buildAuthHeader(refreshed)
    }
    if (authHeader == null) {
      return@withContext Result.failure(Exception("Please sign in again to send messages."))
    }
    try {
      val validReplyId = replyToId?.takeIf { isValidUuid(it) }
      val dto = SupabaseMessageInsertDto(
        conversationId = conversationId,
        senderId = senderId,
        content = content,
        mediaUrl = mediaUrl,
        mediaType = mediaType,
        replyToMessageId = validReplyId
      )
      var resp = SupabaseNetworkClient.restApi.insertMessage(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        message = dto
      )

      // Retry once with refreshed JWT if token expired right on boundary
      if (!resp.isSuccessful && resp.code() == 401) {
        val refreshedJwt = forceRefreshSessionToken()
        val freshHeader = SupabaseConfig.buildAuthHeader(refreshedJwt)
        if (freshHeader != null) {
          authHeader = freshHeader
          val refreshedSenderId = SupabaseConfig.extractJwtSubject(refreshedJwt) ?: senderId
          resp = SupabaseNetworkClient.restApi.insertMessage(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            message = dto.copy(senderId = refreshedSenderId)
          )
        }
      }

      // If reply_to_message_id failed FK lookup (e.g. target message deleted), still deliver message without reply FK
      if (!resp.isSuccessful && validReplyId != null && (resp.code() == 400 || resp.code() == 409)) {
        resp = SupabaseNetworkClient.restApi.insertMessage(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          message = dto.copy(replyToMessageId = null)
        )
      }

      if (resp.isSuccessful && !resp.body().isNullOrEmpty()) {
        Result.success(resp.body()!!.first())
      } else {
        val rawBody = resp.errorBody()?.string().orEmpty()
        Log.w(TAG, "sendMessage HTTP ${resp.code()} for conv=$conversationId: $rawBody")
        val err = parseErrorMessage(rawBody, "Failed to deliver message.")
        Result.failure(Exception(err))
      }
    } catch (e: Exception) {
      Log.w(TAG, "sendMessage exception: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Message failed to send. Check your internet connection.")))
    }
  }

  suspend fun fetchMessages(
    conversationId: String,
    accessToken: String = "",
    limit: Int = 100
  ): Result<List<SupabaseMessageDto>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    try {
      val resp = SupabaseNetworkClient.restApi.getMessages(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeaderFor(accessToken),
        conversationIdFilter = "eq.$conversationId",
        order = "created_at.desc",
        limit = limit
      )
      if (resp.isSuccessful && resp.body() != null) {
        // Reverse descending newest-first page so UI renders oldest -> newest chronologically
        Result.success(resp.body()!!.asReversed().filter { it.isDeletedForEveryone != true })
      } else {
        Result.failure(Exception("Failed to fetch messages"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteMessageForEveryone(
    messageId: String,
    mediaUrl: String? = null,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured || messageId.isBlank() || messageId.startsWith("m_")) {
      return@withContext Result.success(Unit)
    }
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required to delete message."))
    try {
      // 1. Try SECURITY DEFINER RPC (deletes message row + touches conversation updated_at for realtime sync)
      var deletedHard = false
      try {
        val rpcResp = SupabaseNetworkClient.restApi.deleteMessageForEveryoneRpc(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          request = SupabaseRpcDeleteMessageRequest(messageId = messageId)
        )
        if (rpcResp.isSuccessful && rpcResp.body() == true) {
          deletedHard = true
        }
      } catch (_: Exception) {
        // Fallback to REST DELETE below if RPC migration is not yet applied
      }

      // 2. Direct REST DELETE (enforced by messages_delete_sender RLS policy)
      if (!deletedHard) {
        val delResp = SupabaseNetworkClient.restApi.deleteMessage(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idFilter = "eq.$messageId"
        )
        deletedHard = delResp.isSuccessful
      }

      // 3. Soft-delete fallback in case older database lacks DELETE policy (still filtered out on sync)
      SupabaseNetworkClient.restApi.patchMessageDeleted(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$messageId",
        body = mapOf(
          "is_deleted_for_everyone" to true,
          "content" to "",
          "media_url" to null
        )
      )

      // 4. Clean up attached media in Supabase Storage if present
      if (!mediaUrl.isNullOrBlank()) {
        deleteStorageObject(mediaUrl, accessToken)
      }

      Result.success(Unit)
    } catch (e: Exception) {
      Log.w(TAG, "deleteMessageForEveryone warning: ${e.message}")
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to delete message for everyone.")))
    }
  }

  suspend fun editMessage(
    messageId: String,
    newContent: String,
    accessToken: String = ""
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured || messageId.isBlank() || messageId.startsWith("m_")) {
      return@withContext Result.success(Unit)
    }
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.patchMessageDeleted(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$messageId",
        body = mapOf("content" to newContent)
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception("Failed to edit message."))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  // =========================================================================
  // 8. REAL NOTIFICATIONS (RECIPIENT-SCOPED, DEDUPLICATED, SYNCED)
  // =========================================================================

  suspend fun fetchNotifications(
    recipientId: String,
    accessToken: String = ""
  ): Result<List<NotificationItem>> = withContext(Dispatchers.IO) {
    if (!isConfigured || recipientId.isBlank()) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      var resp = SupabaseNetworkClient.restApi.getNotifications(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        recipientIdFilter = "eq.$recipientId",
        select = "*,actor:actor_id($PUBLIC_PROFILE_SELECT_COLUMNS)"
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getNotifications(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          recipientIdFilter = "eq.$recipientId",
          select = "*"
        )
      }
      if (resp.isSuccessful && resp.body() != null) {
        val rawDtos = resp.body()!!
        // Batch-fetch target posts/reels so every LIKE/COMMENT notification has preview & type
        val postTargetIds = rawDtos.mapNotNull { dto ->
          val t = dto.type.uppercase()
          if (t in setOf("LIKE", "REACTION", "COMMENT", "COMMENT_OR_REPLY")) dto.targetId?.takeIf { it.isNotBlank() }
          else null
        }.distinct()

        val postsById: Map<String, SupabasePostDto> = if (postTargetIds.isNotEmpty()) {
          try {
            val postResp = SupabaseNetworkClient.restApi.getPostsByIds(
              apiKey = SupabaseConfig.supabaseAnonKey,
              authHeader = authHeader,
              idsInFilter = "in.(${postTargetIds.joinToString(",")})"
            )
            postResp.body().orEmpty().mapNotNull { p -> p.id?.let { it to p } }.toMap()
          } catch (_: Exception) {
            emptyMap()
          }
        } else {
          emptyMap()
        }

        val seenKeys = mutableSetOf<String>()
        val items = rawDtos.mapNotNull { dto ->
          val id = dto.id ?: return@mapNotNull null
          val normalizedType = dto.type.uppercase()
          val timeBucket = (parseIsoMillis(dto.createdAt) ?: 0L) / 15_000L
          val dedupKey = when {
            !dto.eventKey.isNullOrBlank() -> "ek_${dto.eventKey}"
            normalizedType in setOf("COMMENT", "COMMENT_OR_REPLY") ->
              "cmt_${dto.actorId}_${dto.targetId}_$timeBucket"
            else -> "${normalizedType}_${dto.actorId}_${dto.targetId}"
          }
          if (!seenKeys.add(dedupKey)) return@mapNotNull null

          val notifType = when (normalizedType) {
            "LIKE", "REACTION" -> com.example.data.model.NotificationType.LIKE
            "COMMENT", "COMMENT_OR_REPLY" -> com.example.data.model.NotificationType.COMMENT_OR_REPLY
            "FOLLOW", "FOLLOW_REQUEST", "FOLLOW_ACCEPTED" -> com.example.data.model.NotificationType.FOLLOW
            "DIRECT_MESSAGE", "MESSAGE" -> com.example.data.model.NotificationType.DIRECT_MESSAGE
            "GROUP_MESSAGE" -> com.example.data.model.NotificationType.GROUP_MESSAGE
            "BUSINESS_VERIFICATION_UPDATE" -> com.example.data.model.NotificationType.BUSINESS_VERIFICATION_UPDATE
            "SECURITY_ACCOUNT_UPDATE", "ANNOUNCEMENT", "BROADCAST" -> com.example.data.model.NotificationType.SECURITY_ACCOUNT_UPDATE
            else -> com.example.data.model.NotificationType.LIKE
          }

          val targetPost = dto.targetId?.let { postsById[it] }
          val isReelContent = targetPost?.mediaType?.equals("VIDEO", ignoreCase = true) == true ||
            (targetPost?.isVybesReel == true)
          val previewUrl = targetPost?.postMedia?.firstOrNull()?.mediaUrl?.takeIf { it.isNotBlank() }
          val snippet = targetPost?.caption?.trim()?.takeIf { it.isNotEmpty() }

          val dest = when (notifType) {
            com.example.data.model.NotificationType.FOLLOW -> "USER_PROFILE"
            com.example.data.model.NotificationType.DIRECT_MESSAGE,
            com.example.data.model.NotificationType.GROUP_MESSAGE -> "CHAT_DETAIL"
            com.example.data.model.NotificationType.BUSINESS_VERIFICATION_UPDATE -> "VERIFICATION_CENTER"
            com.example.data.model.NotificationType.LIKE,
            com.example.data.model.NotificationType.COMMENT_OR_REPLY -> "POST_DETAIL"
            else -> "NOTIFICATIONS"
          }

          val actorUser = dto.actor?.let { mapProfileDtoToUser(it) }
            ?: dto.actorId?.takeIf { it.isNotBlank() }?.let { aid ->
              User(id = aid, username = "vyber", displayName = "VYBE Member")
            }

          val resolvedTitle = if (notifType == com.example.data.model.NotificationType.LIKE && actorUser != null && actorUser.username != "vyber") {
            "@${actorUser.username} reacted to your ${if (isReelContent) "video" else "post"}"
          } else {
            dto.title
          }

          NotificationItem(
            id = id,
            type = notifType,
            title = resolvedTitle,
            message = dto.message,
            timestamp = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
            createdAtIso = dto.createdAt,
            isRead = dto.isRead ?: false,
            actorUser = actorUser,
            destinationScreen = dest,
            targetEntityId = dto.targetId ?: dto.actorId,
            contentPreviewUrl = previewUrl,
            contentSnippet = snippet,
            isReel = isReelContent,
            eventKey = dto.eventKey ?: "notif_$id"
          )
        }
        Result.success(items)
      } else {
        Result.failure(Exception("Unable to load notifications"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun buildCanonicalNotificationEventKey(
    type: String,
    actorId: String,
    recipientId: String,
    targetId: String?,
    conversationId: String?,
    message: String
  ): String {
    val t = type.trim().uppercase()
    return when (t) {
      "LIKE", "REACTION" -> "like:${targetId.orEmpty()}:$actorId"
      "FOLLOW" -> "follow:$actorId:$recipientId"
      "FOLLOW_REQUEST" -> "follow_request:$actorId:$recipientId"
      "FOLLOW_ACCEPTED" -> "follow_accepted:$actorId:$recipientId"
      "COMMENT", "COMMENT_OR_REPLY" ->
        "comment:${targetId.orEmpty()}:$actorId:${message.trim().take(60).hashCode()}"
      "DIRECT_MESSAGE", "GROUP_MESSAGE", "MESSAGE" ->
        "msg:${conversationId ?: targetId.orEmpty()}:$actorId:${System.currentTimeMillis() / 2000L}"
      else -> "${t.lowercase()}:${targetId.orEmpty()}:$actorId"
    }
  }

  suspend fun createInteractionNotificationIfNeeded(
    recipientId: String,
    actorId: String,
    type: String,
    title: String,
    message: String,
    targetId: String? = null,
    conversationId: String? = null,
    eventKey: String? = null,
    actorUsername: String? = null,
    actorDisplayName: String? = null,
    actorAvatarUrl: String? = null,
    mediaUrl: String? = null,
    groupName: String? = null,
    accessToken: String = ""
  ) = withContext(Dispatchers.IO) {
    if (!isConfigured || recipientId.isBlank() || actorId.isBlank() || recipientId == actorId) return@withContext
    val authHeader = authHeaderFor(accessToken) ?: return@withContext
    val canonicalKey = eventKey?.takeIf { it.isNotBlank() }
      ?: buildCanonicalNotificationEventKey(type, actorId, recipientId, targetId, conversationId, message)

    var persistedNotifId: String? = null
    try {
      // Check if PostgreSQL trigger (trg_reaction_change / trg_comment_change / trg_follow_change)
      // already inserted the corresponding notification row in the last 20 seconds so we never double-insert!
      val recentResp = SupabaseNetworkClient.restApi.getNotifications(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        recipientIdFilter = "eq.$recipientId",
        select = "id,actor_id,type,target_id,event_key,created_at",
        limit = 8
      )
      val nowMs = System.currentTimeMillis()
      val existingMatch = recentResp.body().orEmpty().firstOrNull { row ->
        row.eventKey == canonicalKey || (
          row.actorId == actorId &&
            row.type.equals(type, ignoreCase = true) &&
            (targetId == null || row.targetId == targetId) &&
            ((nowMs - (parseIsoMillis(row.createdAt) ?: 0L)) in -5_000L..25_000L)
          )
      }
      if (existingMatch != null) {
        persistedNotifId = existingMatch.id
      } else {
        val dto = SupabaseNotificationInsertDto(
          recipientId = recipientId,
          actorId = actorId,
          type = type,
          title = title,
          message = message,
          targetId = targetId ?: conversationId,
          eventKey = canonicalKey,
          isRead = false
        )
        var upResp = SupabaseNetworkClient.restApi.upsertNotificationByEventKey(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          notification = dto
        )
        if (!upResp.isSuccessful) {
          upResp = SupabaseNetworkClient.restApi.insertNotification(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            notification = dto.copy(eventKey = null)
          )
        }
        persistedNotifId = upResp.body()?.firstOrNull()?.id
      }
    } catch (_: Exception) {
      // Safe fallback when RLS restricts cross-user notification SELECT; still attempt deduplicated insert
      try {
        val upResp = SupabaseNetworkClient.restApi.upsertNotificationByEventKey(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          notification = SupabaseNotificationInsertDto(
            recipientId = recipientId,
            actorId = actorId,
            type = type,
            title = title,
            message = message,
            targetId = targetId ?: conversationId,
            eventKey = canonicalKey,
            isRead = false
          )
        )
        persistedNotifId = upResp.body()?.firstOrNull()?.id
      } catch (_: Exception) {}
    }

    // Dispatch data-only FCM HTTP v1 push + Realtime broadcast using the exact same canonicalKey!
    com.example.notifications.VybeRealtimePushManager.sendInstantUserPush(
      recipientId = recipientId,
      actorId = actorId,
      type = type,
      title = title,
      body = message,
      targetId = targetId,
      conversationId = conversationId,
      notificationId = persistedNotifId,
      eventKey = canonicalKey,
      actorUsername = actorUsername,
      actorDisplayName = actorDisplayName,
      actorAvatarUrl = actorAvatarUrl,
      mediaUrl = mediaUrl,
      groupName = groupName,
      accessToken = accessToken
    )
    triggerBackendPush(
      recipientId = recipientId,
      actorId = actorId,
      type = type,
      title = title,
      body = message,
      targetId = targetId,
      conversationId = conversationId,
      notificationId = persistedNotifId,
      eventKey = canonicalKey,
      actorUsername = actorUsername,
      actorDisplayName = actorDisplayName,
      actorAvatarUrl = actorAvatarUrl,
      mediaUrl = mediaUrl,
      groupName = groupName,
      accessToken = accessToken
    )
  }

  suspend fun registerDeviceToken(
    userId: String,
    fcmToken: String,
    accessToken: String = ""
  ): DeviceTokenRegistrationResult = withContext(Dispatchers.IO) {
    val cleanUserId = userId.trim()
    val cleanToken = fcmToken.trim()
    val masked = maskToken(cleanToken)

    if (cleanUserId.isBlank() || cleanToken.isBlank()) {
      Log.w(TAG, "[FCM] Registration rejected: empty userId or fcmToken")
      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = DeviceTokenErrorType.EMPTY_CREDENTIALS,
        message = "User ID and FCM token must not be empty",
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, error = fail.message)
      return@withContext fail
    }

    if (!isConfigured) {
      Log.w(TAG, "[FCM] Registration aborted: Supabase backend is not configured")
      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = DeviceTokenErrorType.UNAUTHENTICATED,
        message = "Supabase backend not configured",
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, error = fail.message)
      return@withContext fail
    }

    val resolvedToken = resolveValidAccessToken(accessToken.ifBlank { SessionManager.get()?.accessToken.orEmpty() })
    if (resolvedToken.isNullOrBlank()) {
      Log.w(TAG, "[FCM] Registration failed: no valid access token available")
      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = DeviceTokenErrorType.UNAUTHENTICATED,
        statusCode = 401,
        message = "Authentication required to register device token",
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, statusCode = 401, error = fail.message)
      return@withContext fail
    }

    // Verify authenticated JWT subject matches the target user UUID to satisfy RLS requirement
    val jwtSubject = SupabaseConfig.extractJwtSubject(resolvedToken)
    if (!jwtSubject.isNullOrBlank() && !jwtSubject.equals(cleanUserId, ignoreCase = true)) {
      Log.e(TAG, "[FCM] Auth mismatch: JWT sub ($jwtSubject) does not match registration userId ($cleanUserId)")
      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = DeviceTokenErrorType.AUTH_MISMATCH,
        statusCode = 403,
        message = "Session user mismatch: token sub does not match userId",
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, statusCode = 403, error = fail.message)
      return@withContext fail
    }

    val authHeader = "Bearer $resolvedToken"
    val nowIso = TimestampUtils.currentIsoTimestamp()
    val model = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim().take(110).ifBlank { "Android Phone" }

    // Attempt 1: Direct PostgREST upsert with unique (user_id, fcm_token)
    try {
      val resp = SupabaseNetworkClient.restApi.upsertDeviceToken(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseDeviceTokenDto(
          userId = cleanUserId,
          fcmToken = cleanToken,
          deviceModel = model,
          platform = "android",
          isActive = true,
          lastSeenAt = nowIso,
          updatedAt = nowIso
        )
      )

      val code = resp.code()
      if (resp.isSuccessful) {
        val returnedRecords = resp.body().orEmpty()
        val hasConfirmedRecord = returnedRecords.any {
          it.userId.equals(cleanUserId, ignoreCase = true) && it.fcmToken == cleanToken
        } || returnedRecords.isNotEmpty() || code in 200..204

        if (hasConfirmedRecord) {
          Log.i(TAG, "[FCM] Device token registered in Supabase successfully: user=$cleanUserId, token=$masked, HTTP $code")
          val success = DeviceTokenRegistrationResult.Success(
            userId = cleanUserId,
            tokenMasked = masked,
            deviceModel = model
          )
          SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = true, statusCode = code)
          return@withContext success
        }
      }

      // If REST upsert returned a non-success status code, parse sanitized error body
      val rawErr = resp.errorBody()?.string().orEmpty()
      val sanitizedErr = parseErrorMessage(rawErr, "Device token registration failed (HTTP $code)")
      val errorType = when {
        code == 401 || code == 403 || rawErr.contains("42501") || rawErr.contains("policy", ignoreCase = true) -> DeviceTokenErrorType.RLS_VIOLATION
        code == 404 || rawErr.contains("42P01") || rawErr.contains("user_device_tokens", ignoreCase = true) -> DeviceTokenErrorType.TABLE_MISSING
        code >= 500 -> DeviceTokenErrorType.SERVER_ERROR
        else -> DeviceTokenErrorType.UNKNOWN
      }

      Log.w(TAG, "[FCM] Supabase REST upsert failed: HTTP $code, errorType=$errorType, msg=$sanitizedErr")

      // Attempt 2: Fallback to verified backend endpoint /api/v1/push/register-token
      try {
        val payload = JSONObject().apply {
          put("user_id", cleanUserId)
          put("userId", cleanUserId)
          put("fcm_token", cleanToken)
          put("fcmToken", cleanToken)
          put("device_model", model)
          put("deviceModel", model)
          put("platform", "android")
        }.toString()

        val req = okhttp3.Request.Builder()
          .url("${SupabaseConfig.vybeBackendBaseUrl}/api/v1/push/register-token")
          .addHeader("Authorization", authHeader)
          .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
          .build()

        val backendResp = SupabaseNetworkClient.okHttpClient.newCall(req).execute()
        backendResp.use { bResp ->
          val bCode = bResp.code
          val bBody = bResp.body?.string().orEmpty()
          if (bResp.isSuccessful && (bBody.contains("\"success\":true") || bBody.contains("\"registered\":true"))) {
            Log.i(TAG, "[FCM] Device token registered via verified backend gateway: user=$cleanUserId, token=$masked")
            val success = DeviceTokenRegistrationResult.Success(cleanUserId, masked, model)
            SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = true, statusCode = bCode)
            return@withContext success
          } else {
            Log.w(TAG, "[FCM] Backend fallback registration failed: HTTP $bCode, body=${bBody.take(150)}")
          }
        }
      } catch (be: Exception) {
        Log.w(TAG, "[FCM] Backend fallback network failure: ${be.message}")
      }

      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = errorType,
        statusCode = code,
        message = sanitizedErr,
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, statusCode = code, error = sanitizedErr)
      fail
    } catch (e: Exception) {
      val isNetwork = e is java.io.IOException || e is java.net.SocketException || e is java.net.UnknownHostException
      val errType = if (isNetwork) DeviceTokenErrorType.NETWORK_ERROR else DeviceTokenErrorType.UNKNOWN
      val cleanMsg = friendlyNetworkMessage(e, "Network error during device token registration")
      Log.w(TAG, "[FCM] Exception registering device token: type=$errType, msg=$cleanMsg")

      val fail = DeviceTokenRegistrationResult.Failure(
        errorType = errType,
        statusCode = null,
        message = cleanMsg,
        tokenMasked = masked
      )
      SessionManager.get()?.recordFcmRegistrationResult(cleanUserId, cleanToken, success = false, statusCode = null, error = cleanMsg)
      fail
    }
  }

  suspend fun unregisterDeviceToken(
    userId: String,
    fcmToken: String,
    accessToken: String = ""
  ) = withContext(Dispatchers.IO) {
    if (!isConfigured || userId.isBlank() || fcmToken.isBlank()) return@withContext
    val authHeader = authHeaderFor(accessToken) ?: return@withContext
    try {
      SupabaseNetworkClient.restApi.patchDeviceToken(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = "eq.$userId",
        fcmTokenFilter = "eq.$fcmToken",
        patch = SupabaseDeviceTokenPatchDto(
          isActive = false,
          updatedAt = TimestampUtils.currentIsoTimestamp()
        )
      )
    } catch (_: Exception) {}
  }

  suspend fun triggerBackendPush(
    recipientId: String,
    actorId: String,
    type: String,
    title: String,
    body: String,
    targetId: String? = null,
    conversationId: String? = null,
    notificationId: String? = null,
    eventKey: String? = null,
    actorUsername: String? = null,
    actorDisplayName: String? = null,
    actorAvatarUrl: String? = null,
    mediaUrl: String? = null,
    groupName: String? = null,
    accessToken: String? = null
  ) = withContext(Dispatchers.IO) {
    if (recipientId.isBlank() || recipientId == actorId) return@withContext
    val authHeader = authHeaderFor(accessToken)
    val canonicalKey = eventKey?.takeIf { it.isNotBlank() }
      ?: buildCanonicalNotificationEventKey(type, actorId, recipientId, targetId, conversationId, body)

    val json = JSONObject().apply {
      put("recipient_id", recipientId)
      put("recipientId", recipientId)
      put("actor_id", actorId)
      put("actorId", actorId)
      put("type", type)
      put("title", title)
      put("body", body)
      put("message", body)
      put("event_key", canonicalKey)
      put("eventKey", canonicalKey)
      if (!targetId.isNullOrBlank()) {
        put("target_id", targetId)
        put("targetId", targetId)
      }
      if (!conversationId.isNullOrBlank()) {
        put("conversation_id", conversationId)
        put("conversationId", conversationId)
      }
      if (!notificationId.isNullOrBlank()) {
        put("notification_id", notificationId)
        put("notificationId", notificationId)
      }
      if (!actorUsername.isNullOrBlank()) {
        put("actor_username", actorUsername)
        put("actorUsername", actorUsername)
      }
      if (!actorDisplayName.isNullOrBlank()) {
        put("actor_display_name", actorDisplayName)
        put("actorDisplayName", actorDisplayName)
      }
      if (!actorAvatarUrl.isNullOrBlank()) {
        put("actor_avatar_url", actorAvatarUrl)
        put("actorAvatarUrl", actorAvatarUrl)
      }
      if (!mediaUrl.isNullOrBlank()) {
        put("media_url", mediaUrl)
        put("mediaUrl", mediaUrl)
      }
      if (!groupName.isNullOrBlank()) {
        put("group_name", groupName)
        put("groupName", groupName)
      }
    }.toString()

    val jsonBody = json.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
    // 1. Primary serverless Supabase Edge Function (`push-dispatch`) using FCM HTTP v1 data-only payload
    var dispatched = false
    if (isConfigured && authHeader != null) {
      try {
        val edgeReq = okhttp3.Request.Builder()
          .url("${SupabaseConfig.getFunctionsBaseUrl()}push-dispatch")
          .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
          .addHeader("Authorization", authHeader)
          .post(jsonBody)
          .build()
        SupabaseNetworkClient.okHttpClient.newCall(edgeReq).execute().use { resp ->
          val respStr = resp.body?.string().orEmpty()
          if (resp.isSuccessful) {
            val parsed = try { JSONObject(respStr) } catch (_: Exception) { null }
            val fcmConfigured = parsed?.optBoolean("fcmConfigured", true) ?: true
            val delivered = parsed?.optInt("delivered", 0) ?: 0
            if (fcmConfigured && (delivered > 0 || parsed?.optBoolean("success", false) == true)) {
              dispatched = true
            } else {
              Log.w(TAG, "[FCM] push-dispatch did not deliver: fcmConfigured=$fcmConfigured, delivered=$delivered, reason=${parsed?.optString("error").orEmpty()}")
            }
          } else {
            Log.w(TAG, "[FCM] push-dispatch HTTP ${resp.code}: ${respStr.take(150)}")
          }
        }
      } catch (e: Exception) {
        Log.w(TAG, "[FCM] push-dispatch exception: ${e.message}")
      }
    }

    // 2. Fallback to hosted VYBE Cloud Run push endpoint (`/api/v1/push/send`)
    if (!dispatched && authHeader != null) {
      try {
        val apiReq = okhttp3.Request.Builder()
          .url("${SupabaseConfig.vybeBackendBaseUrl}/api/v1/push/send")
          .addHeader("Authorization", authHeader)
          .post(jsonBody)
          .build()
        SupabaseNetworkClient.okHttpClient.newCall(apiReq).execute().close()
      } catch (_: Exception) {}
    }
  }

  suspend fun triggerBackendAdminBroadcastPush(
    title: String,
    body: String,
    destination: String = "NOTIFICATIONS",
    mediaUrl: String? = null,
    eventKey: String,
    accessToken: String? = null
  ) = withContext(Dispatchers.IO) {
    val authHeader = authHeaderFor(accessToken) ?: return@withContext
    val json = JSONObject().apply {
      put("broadcast", true)
      put("title", title)
      put("body", body)
      put("message", body)
      put("destination", destination)
      put("event_key", eventKey)
      put("eventKey", eventKey)
      if (!mediaUrl.isNullOrBlank()) {
        put("media_url", mediaUrl)
        put("mediaUrl", mediaUrl)
      }
    }.toString()
    val jsonBody = json.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())

    var dispatched = false
    if (isConfigured) {
      try {
        val edgeReq = okhttp3.Request.Builder()
          .url("${SupabaseConfig.getFunctionsBaseUrl()}push-dispatch")
          .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
          .addHeader("Authorization", authHeader)
          .post(jsonBody)
          .build()
        SupabaseNetworkClient.okHttpClient.newCall(edgeReq).execute().use { resp ->
          dispatched = resp.isSuccessful
        }
      } catch (_: Exception) {}
    }

    if (!dispatched) {
      try {
        val apiReq = okhttp3.Request.Builder()
          .url("${SupabaseConfig.vybeBackendBaseUrl}/api/v1/push/broadcast")
          .addHeader("Authorization", authHeader)
          .post(jsonBody)
          .build()
        SupabaseNetworkClient.okHttpClient.newCall(apiReq).execute().close()
      } catch (_: Exception) {}
    }
  }

  // =========================================================================
  // OFFICIAL VYBE BADGES, APPLICATIONS & AUDIT TRAIL
  // =========================================================================

  suspend fun fetchVerificationRequests(
    userId: String? = null,
    status: String? = null,
    accessToken: String? = null
  ): Result<List<com.example.data.model.BadgeVerificationRequest>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      var resp = SupabaseNetworkClient.restApi.getVerificationRequests(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = userId?.takeIf { it.isNotBlank() }?.let { "eq.$it" },
        statusFilter = status?.takeIf { it.isNotBlank() }?.let { "eq.$it" }
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getVerificationRequests(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          userIdFilter = userId?.takeIf { it.isNotBlank() }?.let { "eq.$it" },
          statusFilter = status?.takeIf { it.isNotBlank() }?.let { "eq.$it" },
          select = "*"
        )
      }
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception("Failed to load badge applications (${resp.code()})."))
      }
      val mapped = resp.body().orEmpty().map { dto ->
        val prof = dto.profiles?.let { mapProfileDtoToUser(it) }
        com.example.data.model.BadgeVerificationRequest(
          id = dto.id,
          userId = dto.userId,
          username = prof?.username ?: "vyber",
          displayName = prof?.displayName?.ifBlank { dto.fullName.orEmpty() } ?: dto.fullName.orEmpty(),
          avatarUrl = prof?.avatarUrl.orEmpty(),
          requestType = (dto.requestType ?: "VERIFIED").uppercase(),
          fullName = dto.fullName.orEmpty(),
          category = dto.category.orEmpty(),
          identityDocumentUrl = dto.identityDocumentUrl,
          statement = dto.statement?.ifBlank { dto.adminNotes.orEmpty() } ?: dto.adminNotes.orEmpty(),
          status = (dto.status ?: "PENDING").uppercase(),
          rejectionReason = dto.rejectionReason,
          adminNotes = dto.adminNotes,
          vipExpiresAtIso = dto.vipExpiresAt,
          userResponseStatus = (dto.userResponseStatus ?: "NONE").uppercase(),
          createdAtIso = dto.createdAt,
          timestampLabel = TimestampUtils.formatRelative(dto.createdAt, "Recently")
        )
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun submitBadgeVerificationApplication(
    userId: String,
    requestType: String,
    fullName: String,
    category: String,
    identityDocumentUrl: String?,
    statement: String,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Please sign in before submitting an application."))
    try {
      var resp = SupabaseNetworkClient.restApi.insertVerificationRequest(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseVerificationRequestInsertDto(
          userId = userId,
          requestType = requestType.trim().uppercase(),
          fullName = fullName.trim(),
          category = category.trim(),
          identityDocumentUrl = identityDocumentUrl?.trim()?.takeIf { it.isNotBlank() },
          statement = statement.trim(),
          status = "PENDING"
        )
      )
      if (!resp.isSuccessful && resp.code() == 400) {
        // Fallback if `statement` column was not yet migrated; store statement in `admin_notes`
        val fallbackJson = JSONObject().apply {
          put("user_id", userId)
          put("request_type", requestType.trim().uppercase())
          put("full_name", fullName.trim())
          put("category", category.trim())
          if (!identityDocumentUrl.isNullOrBlank()) put("identity_document_url", identityDocumentUrl.trim())
          put("admin_notes", statement.trim())
          put("status", "PENDING")
        }.toString()
        val req = okhttp3.Request.Builder()
          .url("${SupabaseConfig.getRestBaseUrl()}verification_requests")
          .addHeader("apikey", SupabaseConfig.supabaseAnonKey)
          .addHeader("Authorization", authHeader)
          .addHeader("Prefer", "return=minimal")
          .post(fallbackJson.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
          .build()
        SupabaseNetworkClient.okHttpClient.newCall(req).execute().use { r ->
          if (r.isSuccessful) return@withContext Result.success(Unit)
        }
      }
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Unable to submit application.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error submitting badge application.")))
    }
  }

  suspend fun adminAssignOfficialBadge(
    adminId: String,
    targetUserId: String,
    badgeCategory: String,
    isGrant: Boolean,
    vipExpiresAtIso: String? = null,
    reason: String? = null,
    requireAcceptance: Boolean = false,
    workerMandatory: Boolean = false,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val rpcResp = SupabaseNetworkClient.restApi.adminAssignBadgeRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminAssignBadgeRequest(
          targetUserId = targetUserId,
          badgeCategory = badgeCategory.trim().uppercase(),
          isGrant = isGrant,
          adminId = adminId,
          vipExpiresAt = vipExpiresAtIso?.trim()?.takeIf { it.isNotBlank() },
          reason = reason?.trim()?.takeIf { it.isNotBlank() },
          requireAcceptance = requireAcceptance,
          workerMandatory = workerMandatory
        )
      )
      if (rpcResp.isSuccessful) {
        return@withContext Result.success(Unit)
      }
      // Fallback to hosted VYBE admin API endpoint (`/api/v1/admin/badges/assign`)
      val apiJson = JSONObject().apply {
        put("target_user_id", targetUserId)
        put("badge_category", badgeCategory.trim().uppercase())
        put("is_grant", isGrant)
        if (!vipExpiresAtIso.isNullOrBlank()) put("vip_expires_at", vipExpiresAtIso.trim())
        if (!reason.isNullOrBlank()) put("reason", reason.trim())
        put("require_acceptance", requireAcceptance)
        put("worker_mandatory", workerMandatory)
      }.toString()
      val req = okhttp3.Request.Builder()
        .url("${SupabaseConfig.vybeBackendBaseUrl}/api/v1/admin/badges/assign")
        .addHeader("Authorization", authHeader)
        .post(apiJson.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
        .build()
      SupabaseNetworkClient.okHttpClient.newCall(req).execute().use { r ->
        if (r.isSuccessful) return@withContext Result.success(Unit)
      }
      val errText = parseErrorMessage(rpcResp.errorBody()?.string().orEmpty(), "Admin badge update failed (${rpcResp.code()}).")
      Result.failure(Exception(errText))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to update user badge.")))
    }
  }

  suspend fun adminReviewBadgeApplication(
    adminId: String,
    requestId: String,
    decision: String,
    notes: String?,
    vipExpiresAtIso: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val rpcResp = SupabaseNetworkClient.restApi.adminReviewVerificationRequestRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminReviewVerificationRequest(
          requestId = requestId,
          decision = decision.trim().uppercase(),
          notes = notes?.trim()?.takeIf { it.isNotBlank() },
          adminId = adminId,
          vipExpiresAt = vipExpiresAtIso?.trim()?.takeIf { it.isNotBlank() }
        )
      )
      if (rpcResp.isSuccessful) return@withContext Result.success(Unit)
      val errText = parseErrorMessage(rpcResp.errorBody()?.string().orEmpty(), "Unable to review application (${rpcResp.code()}).")
      Result.failure(Exception(errText))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error reviewing badge application.")))
    }
  }

  suspend fun respondToBadgeOfferRemote(
    userId: String,
    action: String,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    val actionUpper = action.trim().uppercase()
    try {
      val rpcResp = SupabaseNetworkClient.restApi.userRespondBadgeOfferRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcUserRespondBadgeOfferRequest(action = actionUpper)
      )
      if (rpcResp.isSuccessful) return@withContext Result.success(Unit)

      // Safe fallback to self-profile badge_display_status patch (RLS allows self update of display status only)
      val displayValue = when (actionUpper) {
        "DECLINE" -> "DECLINED"
        "HIDE" -> "HIDDEN"
        else -> "ACCEPTED"
      }
      val patchResp = SupabaseNetworkClient.restApi.patchProfile(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$userId",
        patch = SupabaseProfilePatchDto(badgeDisplayStatus = displayValue)
      )
      if (patchResp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(rpcResp.errorBody()?.string().orEmpty(), "Unable to update badge preference.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Unable to update badge preference.")))
    }
  }

  suspend fun fetchAdminAuditLogsRemote(accessToken: String? = null): List<com.example.data.model.AdminAuditLog> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext emptyList()
    val authHeader = authHeaderFor(accessToken) ?: return@withContext emptyList()
    try {
      val resp = SupabaseNetworkClient.restApi.getAdminAuditLogs(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) return@withContext emptyList()
      resp.body().orEmpty().map { dto ->
        com.example.data.model.AdminAuditLog(
          id = dto.id,
          adminEmail = dto.adminEmail ?: dto.adminId ?: "admin@vybe.social",
          adminRole = "Administrator",
          action = dto.action ?: "ADMIN_ACTION",
          targetType = dto.targetType ?: "USER",
          targetId = dto.targetId ?: "",
          details = dto.details?.toString() ?: "",
          timestamp = TimestampUtils.formatRelative(dto.createdAt, "Recently")
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  // =========================================================================
  // VYBE COMMAND CENTER: PLATFORM CONFIG, RBAC, MODERATION, SUPPORT & APPEALS
  // =========================================================================

  private fun anyToBool(value: Any?, default: Boolean = true): Boolean {
    return when (value) {
      is Boolean -> value
      is Number -> value.toInt() != 0
      is String -> value.equals("true", ignoreCase = true) || value == "1"
      else -> default
    }
  }

  private fun anyToInt(value: Any?, default: Int = 0): Int {
    return when (value) {
      is Number -> value.toInt()
      is String -> value.toIntOrNull() ?: default
      else -> default
    }
  }

  private fun deriveCapabilitiesForRole(role: String): com.example.data.model.AdminCapabilities {
    return when (role.trim().uppercase()) {
      "OWNER_ADMIN", "SUPER_ADMIN" -> com.example.data.model.AdminCapabilities(
        viewDashboard = true, viewAnalytics = true, viewAuditLogs = true, exportData = true,
        moderateContent = true, resolveReports = true, moderateCircles = true, moderateGrow = true,
        moderateExperiences = true, manageAudio = true, suspendUsers = true, banUsers = true,
        grantBadges = true, grantWorkerBadge = true, manageVerifications = true, manageBusinesses = true,
        manageSupportTickets = true, reviewAppeals = true, manageStaff = true,
        managePlatformConfig = true, sendBroadcastPush = true, publishGrowPrograms = true
      )
      "ADMIN", "MODERATOR" -> com.example.data.model.AdminCapabilities(
        viewDashboard = true, viewAnalytics = true, viewAuditLogs = true,
        moderateContent = true, resolveReports = true, moderateCircles = true, moderateGrow = true,
        moderateExperiences = true, manageAudio = true, suspendUsers = true, grantBadges = true,
        manageVerifications = true, reviewAppeals = true
      )
      "SUPPORT_ADMIN" -> com.example.data.model.AdminCapabilities(
        viewDashboard = true, manageSupportTickets = true, reviewAppeals = true,
        manageBusinesses = true, manageVerifications = true
      )
      "ANALYST" -> com.example.data.model.AdminCapabilities(
        viewDashboard = true, viewAnalytics = true, viewAuditLogs = true, exportData = true
      )
      else -> com.example.data.model.AdminCapabilities()
    }
  }

  suspend fun fetchPlatformConfigRemote(accessToken: String? = null): com.example.data.model.PlatformConfig? = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext null
    try {
      val authHeader = authHeaderFor(accessToken)
      val resp = SupabaseNetworkClient.restApi.getPlatformConfig(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) return@withContext null
      val row = resp.body()?.firstOrNull() ?: return@withContext null
      val flags = row.featureFlags.orEmpty()
      val safety = row.safetyLimits.orEmpty()
      fun pickFlag(vararg keys: String, default: Boolean = true): Boolean {
        for (k in keys) {
          if (flags.containsKey(k)) return anyToBool(flags[k], default)
        }
        return default
      }
      val regRaw = (row.registrationMode ?: "OPEN").trim().uppercase()
      val regMode = if (regRaw in setOf("OPEN", "INVITE_ONLY", "CLOSED")) regRaw else "OPEN"
      com.example.data.model.PlatformConfig(
        storiesEnabled = pickFlag("stories2", "stories_enabled", "stories"),
        circlesEnabled = pickFlag("growthCircles", "circles_enabled", "circles"),
        growEnabled = pickFlag("growEcosystem", "grow_enabled", "grow"),
        opportunitiesEnabled = pickFlag("opportunitiesEnabled", "opportunities_enabled", "growEcosystem"),
        directMessagesEnabled = pickFlag("directMessagesEnabled", "direct_messages_enabled", "directMessages"),
        voiceRoomsEnabled = pickFlag("unloadRooms", "unload", "voice_rooms_enabled"),
        crossedPathsEnabled = pickFlag("crossedPaths", "crossed_paths", "crossed_paths_enabled"),
        timeCapsulesEnabled = pickFlag("timeCapsules", "time_capsule", "time_capsules_enabled"),
        unfilteredEnabled = pickFlag("unfiltered", "unfilteredEnabled"),
        whatNextEnabled = pickFlag("what_next", "whatNextEnabled"),
        doubleTakeEnabled = pickFlag("double_take", "doubleTakeEnabled"),
        liveStreamEnabled = pickFlag("live_stream", "liveStreamEnabled"),
        voiceCallsEnabled = pickFlag("voice_calls", "voiceCallsEnabled"),
        spiritualModeEnabled = pickFlag("spiritualMode", "spiritualModeEnabled"),
        maintenanceMode = row.maintenanceMode ?: false,
        maintenanceMessage = row.maintenanceMessage?.takeIf { it.isNotBlank() }
          ?: "VYBE is undergoing scheduled performance upgrades. We'll be back shortly!",
        announcementBanner = row.announcementBanner.orEmpty(),
        announcementActive = row.announcementActive ?: false,
        announcementLink = row.announcementLink.orEmpty(),
        communityGuidelinesUrl = row.communityGuidelinesUrl?.takeIf { it.isNotBlank() }
          ?: "https://vybeonline.netlify.app/community-guidelines",
        minAndroidVersionCode = (row.minAndroidVersionCode ?: 1).coerceAtLeast(1),
        latestAndroidVersionCode = (row.latestAndroidVersionCode ?: 1).coerceAtLeast(1),
        forceUpdateUrl = row.forceUpdateUrl.orEmpty(),
        registrationMode = regMode,
        safetyLimits = com.example.data.model.PlatformSafetyLimits(
          maxPostLength = anyToInt(safety["maxPostLength"], 2000).coerceAtLeast(100),
          maxMediaPerPost = anyToInt(safety["maxMediaPerPost"], 10).coerceIn(1, 20),
          maxReportsBeforeAutoHide = anyToInt(safety["maxReportsBeforeAutoHide"], 5).coerceAtLeast(1),
          newAccountCooldownMinutes = anyToInt(safety["newAccountCooldownMinutes"], 0).coerceAtLeast(0)
        )
      )
    } catch (e: Exception) {
      Log.w(TAG, "fetchPlatformConfigRemote error: ${e.message}")
      null
    }
  }

  suspend fun savePlatformConfigRemote(
    adminId: String,
    config: com.example.data.model.PlatformConfig,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Owner Admin authentication required."))
    try {
      val flags = mapOf(
        "stories2" to config.storiesEnabled,
        "growthCircles" to config.circlesEnabled,
        "growEcosystem" to config.growEnabled,
        "opportunitiesEnabled" to config.opportunitiesEnabled,
        "directMessagesEnabled" to config.directMessagesEnabled,
        "unload" to config.voiceRoomsEnabled,
        "unloadRooms" to config.voiceRoomsEnabled,
        "crossed_paths" to config.crossedPathsEnabled,
        "crossedPaths" to config.crossedPathsEnabled,
        "time_capsule" to config.timeCapsulesEnabled,
        "timeCapsules" to config.timeCapsulesEnabled,
        "unfiltered" to config.unfilteredEnabled,
        "what_next" to config.whatNextEnabled,
        "double_take" to config.doubleTakeEnabled,
        "live_stream" to config.liveStreamEnabled,
        "voice_calls" to config.voiceCallsEnabled,
        "spiritualMode" to config.spiritualModeEnabled
      )
      val safety = mapOf(
        "maxPostLength" to config.safetyLimits.maxPostLength,
        "maxMediaPerPost" to config.safetyLimits.maxMediaPerPost,
        "maxReportsBeforeAutoHide" to config.safetyLimits.maxReportsBeforeAutoHide,
        "newAccountCooldownMinutes" to config.safetyLimits.newAccountCooldownMinutes
      )
      val resp = SupabaseNetworkClient.restApi.upsertPlatformConfig(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabasePlatformConfigUpsertDto(
          id = 1,
          featureFlags = flags,
          maintenanceMode = config.maintenanceMode,
          maintenanceMessage = config.maintenanceMessage.trim(),
          announcementBanner = config.announcementBanner.trim(),
          announcementActive = config.announcementActive,
          announcementLink = config.announcementLink.trim(),
          communityGuidelinesUrl = config.communityGuidelinesUrl.trim(),
          minAndroidVersionCode = config.minAndroidVersionCode.coerceAtLeast(1),
          latestAndroidVersionCode = config.latestAndroidVersionCode.coerceAtLeast(1),
          forceUpdateUrl = config.forceUpdateUrl.trim(),
          registrationMode = config.registrationMode.trim().uppercase().let {
            if (it in setOf("OPEN", "INVITE_ONLY", "CLOSED")) it else "OPEN"
          },
          safetyLimits = safety,
          updatedBy = adminId.takeIf { it.isNotBlank() },
          updatedAt = TimestampUtils.currentIsoTimestamp()
        )
      )
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Owner Admin permission required to update configuration.")))
      }
      try {
        SupabaseNetworkClient.restApi.writeAdminAuditLogRpc(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          request = SupabaseRpcWriteAuditLogRequest(
            action = "PLATFORM_CONFIG_UPDATED",
            targetType = "PLATFORM_CONFIG",
            targetId = "1",
            details = mapOf(
              "maintenanceMode" to config.maintenanceMode,
              "registrationMode" to config.registrationMode,
              "growEnabled" to config.growEnabled,
              "announcementActive" to config.announcementActive
            )
          )
        )
      } catch (_: Exception) {}
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Failed to update platform configuration.")))
    }
  }

  suspend fun fetchAdminIdentityRemote(accessToken: String? = null): com.example.data.model.AdminIdentityInfo? = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext null
    val authHeader = authHeaderFor(accessToken) ?: return@withContext null
    try {
      val resp = SupabaseNetworkClient.restApi.getMyAdminRoleRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) return@withContext null
      val body = resp.body() ?: return@withContext null
      val isAdmin = anyToBool(body["is_admin"], false)
      val role = (body["role"]?.toString() ?: if (isAdmin) "MODERATOR" else "USER").trim().uppercase()
      val isOwner = anyToBool(body["is_owner"], role == "OWNER_ADMIN" || role == "SUPER_ADMIN")
      val email = body["email"]?.toString().orEmpty()
      val rawPerms = (body["permissions"] as? Map<*, *>).orEmpty()
      val defaults = deriveCapabilitiesForRole(role)
      val perms = if (rawPerms.isEmpty()) {
        defaults
      } else {
        com.example.data.model.AdminCapabilities(
          viewDashboard = anyToBool(rawPerms["viewDashboard"], defaults.viewDashboard),
          viewAnalytics = anyToBool(rawPerms["viewAnalytics"], defaults.viewAnalytics),
          viewAuditLogs = anyToBool(rawPerms["viewAuditLogs"], defaults.viewAuditLogs),
          exportData = anyToBool(rawPerms["exportData"], defaults.exportData),
          moderateContent = anyToBool(rawPerms["moderateContent"], defaults.moderateContent),
          resolveReports = anyToBool(rawPerms["resolveReports"], defaults.resolveReports),
          moderateCircles = anyToBool(rawPerms["moderateCircles"], defaults.moderateCircles),
          moderateGrow = anyToBool(rawPerms["moderateGrow"], defaults.moderateGrow),
          moderateExperiences = anyToBool(rawPerms["moderateExperiences"], defaults.moderateExperiences),
          manageAudio = anyToBool(rawPerms["manageAudio"], defaults.manageAudio),
          suspendUsers = anyToBool(rawPerms["suspendUsers"], defaults.suspendUsers),
          banUsers = anyToBool(rawPerms["banUsers"], defaults.banUsers),
          grantBadges = anyToBool(rawPerms["grantBadges"], defaults.grantBadges),
          grantWorkerBadge = anyToBool(rawPerms["grantWorkerBadge"], defaults.grantWorkerBadge),
          manageVerifications = anyToBool(rawPerms["manageVerifications"], defaults.manageVerifications),
          manageBusinesses = anyToBool(rawPerms["manageBusinesses"], defaults.manageBusinesses),
          manageSupportTickets = anyToBool(rawPerms["manageSupportTickets"], defaults.manageSupportTickets),
          reviewAppeals = anyToBool(rawPerms["reviewAppeals"], defaults.reviewAppeals),
          manageStaff = anyToBool(rawPerms["manageStaff"], defaults.manageStaff),
          managePlatformConfig = anyToBool(rawPerms["managePlatformConfig"], defaults.managePlatformConfig),
          sendBroadcastPush = anyToBool(rawPerms["sendBroadcastPush"], defaults.sendBroadcastPush),
          publishGrowPrograms = anyToBool(rawPerms["publishGrowPrograms"], defaults.publishGrowPrograms)
        )
      }
      com.example.data.model.AdminIdentityInfo(
        isAdmin = isAdmin,
        isOwner = isOwner,
        role = role,
        email = email,
        permissions = perms
      )
    } catch (e: Exception) {
      Log.w(TAG, "fetchAdminIdentityRemote error: ${e.message}")
      null
    }
  }

  suspend fun fetchAdminDashboardMetricsRemote(accessToken: String? = null): com.example.data.model.AdminDashboardStats? = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext null
    val authHeader = authHeaderFor(accessToken) ?: return@withContext null
    try {
      val resp = SupabaseNetworkClient.restApi.getAdminDashboardMetricsRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) return@withContext null
      val raw = resp.body() ?: return@withContext null
      val statsMap = (raw["stats"] as? Map<*, *>) ?: raw
      val users = (statsMap["users"] as? Map<*, *>).orEmpty()
      val content = (statsMap["content"] as? Map<*, *>).orEmpty()
      val mod = (statsMap["moderation"] as? Map<*, *>).orEmpty()
      val eco = (statsMap["ecosystem"] as? Map<*, *>).orEmpty()
      val push = (statsMap["push"] as? Map<*, *>).orEmpty()

      com.example.data.model.AdminDashboardStats(
        totalUsers = anyToInt(users["total"] ?: statsMap["total_users"]),
        activeUsers24h = anyToInt(users["dau"] ?: statsMap["dau_users"]),
        activeUsers7d = anyToInt(users["wau"] ?: statsMap["wau_users"]),
        totalPosts = anyToInt(content["totalPosts"] ?: statsMap["total_posts"]),
        totalStories = anyToInt(content["stories"] ?: statsMap["total_stories"]),
        totalCommunities = anyToInt(eco["circles"] ?: statsMap["total_circles"]),
        verifiedCreators = anyToInt(users["verified"] ?: 0),
        pendingReports = anyToInt(mod["pendingReports"] ?: statsMap["pending_reports"]),
        backendStatus = "OPERATIONAL",
        openTickets = anyToInt(mod["openTickets"]),
        pendingAppeals = anyToInt(mod["pendingAppeals"]),
        pendingVerifications = anyToInt(mod["verificationPending"]),
        businessPending = anyToInt(mod["businessPending"]),
        suspendedUsers = anyToInt(users["suspended"]),
        bannedUsers = anyToInt(users["banned"]),
        totalCircles = anyToInt(eco["circles"]),
        totalPrograms = anyToInt(eco["growthPrograms"]),
        activeDevices = anyToInt(push["activeDevices"])
      )
    } catch (e: Exception) {
      Log.w(TAG, "fetchAdminDashboardMetricsRemote error: ${e.message}")
      null
    }
  }

  suspend fun fetchAdminReportsRemote(accessToken: String? = null): Result<List<com.example.data.model.AdminReport>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      var resp = SupabaseNetworkClient.restApi.getAdminReports(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getAdminReports(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          select = "*"
        )
      }
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception("Unable to load reports (${resp.code()})."))
      }
      val mapped = resp.body().orEmpty().map { dto ->
        val rawType = (dto.targetType ?: "POST").trim().uppercase()
        val parsedType = when {
          rawType.contains("REEL") -> com.example.data.model.ReportTargetType.REEL
          rawType.contains("STORY") -> com.example.data.model.ReportTargetType.STORY
          rawType.contains("COMMENT") -> com.example.data.model.ReportTargetType.COMMENT
          rawType.contains("ROOM") -> com.example.data.model.ReportTargetType.ROOM
          rawType.contains("COMMUNITY") || rawType.contains("CIRCLE") -> com.example.data.model.ReportTargetType.COMMUNITY_POST
          rawType.contains("USER") || rawType.contains("PROFILE") -> com.example.data.model.ReportTargetType.USER_PROFILE
          rawType.contains("SHOP") -> com.example.data.model.ReportTargetType.SHOP_REVIEW
          rawType.contains("CROSSED") -> com.example.data.model.ReportTargetType.CROSSED_PATHS_MESSAGE
          else -> com.example.data.model.ReportTargetType.POST
        }
        val rawStatus = (dto.status ?: "OPEN").trim().uppercase()
        val parsedStatus = when (rawStatus) {
          "RESOLVED", "ACTION_TAKEN" -> com.example.data.model.ReportStatus.ACTION_TAKEN
          "DISMISSED" -> com.example.data.model.ReportStatus.DISMISSED
          "INVESTIGATING" -> com.example.data.model.ReportStatus.INVESTIGATING
          else -> com.example.data.model.ReportStatus.PENDING
        }
        val reporterName = dto.profiles?.username ?: dto.reporterId?.take(8) ?: "member"
        com.example.data.model.AdminReport(
          id = dto.id,
          targetType = parsedType,
          targetId = dto.targetId.orEmpty(),
          summaryText = dto.adminNotes?.takeIf { it.isNotBlank() } ?: "Target ${rawType}: ${dto.targetId.orEmpty()}",
          reportedByUsername = reporterName,
          reportedUser = dto.targetId?.take(12).orEmpty(),
          reason = dto.reason?.ifBlank { "Community guideline flag" } ?: "Community guideline flag",
          timestamp = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
          status = parsedStatus,
          severity = if (rawStatus == "OPEN" && (dto.reason.orEmpty().contains("harass", true) || dto.reason.orEmpty().contains("abuse", true))) "High" else "Medium",
          rawTargetType = rawType,
          rawStatus = rawStatus,
          adminNotes = dto.adminNotes
        )
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun adminResolveReportRemote(
    reportId: String,
    status: String,
    notes: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.adminResolveReportRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminResolveReportRequest(
          reportId = reportId,
          status = status,
          notes = notes?.trim()?.takeIf { it.isNotBlank() }
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Unable to resolve report.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error resolving report.")))
    }
  }

  suspend fun adminModerateContentRemote(
    postId: String,
    action: String,
    reason: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.adminModerateContentRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminModerateContentRequest(
          postId = postId,
          action = action.trim().uppercase(),
          reason = reason?.trim()?.takeIf { it.isNotBlank() }
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Content moderation failed.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error moderating content.")))
    }
  }

  suspend fun adminSetUserStatusRemote(
    targetUserId: String,
    action: String,
    reason: String? = null,
    durationHours: Int = 24,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.adminSetUserStatusRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminSetUserStatusRequest(
          targetUserId = targetUserId,
          action = action.trim().uppercase(),
          reason = reason?.trim()?.takeIf { it.isNotBlank() },
          durationHours = durationHours.coerceIn(1, 8760)
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "User moderation action failed.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error updating user moderation status.")))
    }
  }

  suspend fun fetchAdminBusinessApplicationsRemote(accessToken: String? = null): Result<List<com.example.data.model.BusinessApplication>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      val resp = SupabaseNetworkClient.restApi.getAdminBusinessProfiles(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader
      )
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception("Unable to load commercial applications (${resp.code()})."))
      }
      val mapped = resp.body().orEmpty().map { dto ->
        val statusEnum = try {
          com.example.data.model.BusinessVerificationStatus.valueOf((dto.verificationStatus ?: "PENDING").trim().uppercase())
        } catch (_: Exception) {
          com.example.data.model.BusinessVerificationStatus.PENDING
        }
        com.example.data.model.BusinessApplication(
          id = dto.id,
          ownerId = dto.ownerId,
          businessName = dto.businessName?.ifBlank { "VYBE Business" } ?: "VYBE Business",
          category = dto.category?.ifBlank { "Local Business" } ?: "Local Business",
          registrationNumberOrGst = dto.gstNumber.orEmpty(),
          contactEmail = dto.contactEmail.orEmpty(),
          contactPhone = dto.contactPhone.orEmpty(),
          address = dto.fullAddress?.ifBlank { dto.city.orEmpty() } ?: dto.city.orEmpty(),
          status = statusEnum,
          submittedAt = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
          reviewerNotes = dto.verificationNotes
        )
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun adminReviewBusinessApplicationRemote(
    businessId: String,
    status: String,
    notes: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.adminReviewBusinessApplicationRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminReviewBusinessRequest(
          businessId = businessId,
          status = status.trim().uppercase(),
          notes = notes?.trim()?.takeIf { it.isNotBlank() }
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Business verification update failed.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error reviewing business application.")))
    }
  }

  private fun mapSupportTicketDto(dto: SupabaseSupportTicketDto): com.example.data.model.SupportTicket {
    val msgs = dto.messages.orEmpty()
      .sortedBy { it.createdAt.orEmpty() }
      .map { m ->
        com.example.data.model.SupportTicketMessage(
          id = m.id,
          ticketId = m.ticketId,
          senderId = m.senderId.orEmpty(),
          isStaffReply = m.isStaffReply ?: false,
          message = m.message.orEmpty(),
          createdAt = TimestampUtils.formatRelative(m.createdAt, "Recently")
        )
      }
    val latestStaffReply = msgs.lastOrNull { it.isStaffReply }?.message ?: dto.resolutionNotes
    return com.example.data.model.SupportTicket(
      id = dto.id,
      userId = dto.userId,
      category = (dto.category ?: "GENERAL").trim().uppercase(),
      priority = (dto.priority ?: "NORMAL").trim().uppercase(),
      subject = dto.subject.orEmpty(),
      message = dto.description.orEmpty(),
      status = (dto.status ?: "OPEN").trim().uppercase(),
      createdAt = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
      createdAtIso = dto.createdAt,
      resolutionNotes = dto.resolutionNotes,
      agentResponse = latestStaffReply,
      username = dto.user?.username.orEmpty(),
      displayName = dto.user?.displayName.orEmpty(),
      messages = msgs
    )
  }

  suspend fun fetchSupportTicketsRemote(
    userIdOnly: String? = null,
    accessToken: String? = null
  ): Result<List<com.example.data.model.SupportTicket>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      var resp = SupabaseNetworkClient.restApi.getSupportTickets(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = userIdOnly?.takeIf { it.isNotBlank() }?.let { "eq.$it" }
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getSupportTickets(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          userIdFilter = userIdOnly?.takeIf { it.isNotBlank() }?.let { "eq.$it" },
          select = "*"
        )
      }
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception("Unable to load support tickets (${resp.code()})."))
      }
      Result.success(resp.body().orEmpty().map { mapSupportTicketDto(it) })
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun createSupportTicketRemote(
    userId: String,
    category: String,
    priority: String,
    subject: String,
    description: String,
    accessToken: String? = null
  ): Result<com.example.data.model.SupportTicket> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Please sign in to submit a support ticket."))
    val mappedCat = when (category.trim().uppercase()) {
      "GENERAL", "ACCOUNT", "BUG", "SAFETY", "APPEAL", "BILLING", "CREATOR", "BUSINESS" -> category.trim().uppercase()
      else -> when {
        category.contains("Account", true) || category.contains("Verification", true) -> "ACCOUNT"
        category.contains("Privacy", true) || category.contains("Safety", true) -> "SAFETY"
        category.contains("Bug", true) -> "BUG"
        category.contains("Creator", true) -> "CREATOR"
        category.contains("Business", true) -> "BUSINESS"
        category.contains("Appeal", true) -> "APPEAL"
        else -> "GENERAL"
      }
    }
    val mappedPriority = priority.trim().uppercase().let {
      if (it in setOf("LOW", "NORMAL", "HIGH", "URGENT")) it else "NORMAL"
    }
    try {
      val resp = SupabaseNetworkClient.restApi.insertSupportTicket(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseSupportTicketInsertDto(
          userId = userId,
          category = mappedCat,
          priority = mappedPriority,
          subject = subject.trim(),
          description = description.trim(),
          status = "OPEN"
        )
      )
      if (resp.isSuccessful) {
        val created = resp.body()?.firstOrNull()?.let { mapSupportTicketDto(it) }
          ?: return@withContext Result.failure(Exception("Empty support ticket response."))
        Result.success(created)
      } else {
        Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Could not create support ticket.")))
      }
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error creating support ticket.")))
    }
  }

  suspend fun replySupportTicketRemote(
    ticketId: String,
    senderId: String,
    message: String,
    isStaffReply: Boolean,
    nextStatus: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.insertSupportTicketMessage(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseSupportTicketMessageInsertDto(
          ticketId = ticketId,
          senderId = senderId,
          isStaffReply = isStaffReply,
          message = message.trim()
        )
      )
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Could not send ticket reply.")))
      }
      if (isStaffReply) {
        val targetStatus = nextStatus?.trim()?.uppercase()?.takeIf {
          it in setOf("OPEN", "IN_PROGRESS", "WAITING_USER", "RESOLVED", "CLOSED")
        } ?: "WAITING_USER"
        SupabaseNetworkClient.restApi.patchSupportTicket(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          idFilter = "eq.$ticketId",
          patch = SupabaseSupportTicketPatchDto(
            status = targetStatus,
            assignedTo = senderId,
            updatedAt = TimestampUtils.currentIsoTimestamp(),
            resolvedAt = if (targetStatus == "RESOLVED" || targetStatus == "CLOSED") TimestampUtils.currentIsoTimestamp() else null
          )
        )
        try {
          SupabaseNetworkClient.restApi.writeAdminAuditLogRpc(
            apiKey = SupabaseConfig.supabaseAnonKey,
            authHeader = authHeader,
            request = SupabaseRpcWriteAuditLogRequest(
              action = "SUPPORT_TICKET_REPLIED",
              targetType = "SUPPORT_TICKETS",
              targetId = ticketId,
              details = mapOf("status" to targetStatus)
            )
          )
        } catch (_: Exception) {}
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error sending reply.")))
    }
  }

  suspend fun updateSupportTicketStatusRemote(
    ticketId: String,
    status: String,
    resolutionNotes: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    val cleanStatus = status.trim().uppercase().let {
      if (it in setOf("OPEN", "IN_PROGRESS", "WAITING_USER", "RESOLVED", "CLOSED")) it else "IN_PROGRESS"
    }
    try {
      val resp = SupabaseNetworkClient.restApi.patchSupportTicket(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$ticketId",
        patch = SupabaseSupportTicketPatchDto(
          status = cleanStatus,
          resolutionNotes = resolutionNotes?.trim()?.takeIf { it.isNotBlank() },
          updatedAt = TimestampUtils.currentIsoTimestamp(),
          resolvedAt = if (cleanStatus == "RESOLVED" || cleanStatus == "CLOSED") TimestampUtils.currentIsoTimestamp() else null
        )
      )
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Could not update ticket status.")))
      }
      try {
        SupabaseNetworkClient.restApi.writeAdminAuditLogRpc(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          request = SupabaseRpcWriteAuditLogRequest(
            action = "TICKET_$cleanStatus",
            targetType = "SUPPORT_TICKETS",
            targetId = ticketId,
            details = mapOf("resolutionNotes" to resolutionNotes.orEmpty())
          )
        )
      } catch (_: Exception) {}
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error updating ticket.")))
    }
  }

  suspend fun fetchModerationAppealsRemote(
    userIdOnly: String? = null,
    accessToken: String? = null
  ): Result<List<com.example.data.model.ModerationAppeal>> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(emptyList())
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(emptyList())
    try {
      var resp = SupabaseNetworkClient.restApi.getModerationAppeals(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        userIdFilter = userIdOnly?.takeIf { it.isNotBlank() }?.let { "eq.$it" }
      )
      if (!resp.isSuccessful) {
        resp = SupabaseNetworkClient.restApi.getModerationAppeals(
          apiKey = SupabaseConfig.supabaseAnonKey,
          authHeader = authHeader,
          userIdFilter = userIdOnly?.takeIf { it.isNotBlank() }?.let { "eq.$it" },
          select = "*"
        )
      }
      if (!resp.isSuccessful) {
        return@withContext Result.failure(Exception("Unable to load moderation appeals (${resp.code()})."))
      }
      val mapped = resp.body().orEmpty().map { dto ->
        com.example.data.model.ModerationAppeal(
          id = dto.id,
          userId = dto.userId,
          targetType = (dto.targetType ?: "ACCOUNT").trim().uppercase(),
          targetId = dto.targetId.orEmpty(),
          reason = dto.reason.orEmpty(),
          evidenceUrl = dto.evidenceUrl,
          status = (dto.status ?: "PENDING").trim().uppercase(),
          decisionNotes = dto.decisionNotes,
          createdAt = TimestampUtils.formatRelative(dto.createdAt, "Recently"),
          username = dto.user?.username.orEmpty(),
          displayName = dto.user?.displayName.orEmpty(),
          isBanned = dto.user?.isBanned ?: false,
          isSuspended = dto.user?.isSuspended ?: false
        )
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun submitModerationAppealRemote(
    userId: String,
    targetType: String,
    targetId: String,
    reason: String,
    evidenceUrl: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.failure(Exception("Supabase backend is not configured."))
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Please sign in to submit an appeal."))
    val cleanTargetType = targetType.trim().uppercase().let {
      if (it in setOf("ACCOUNT", "POST", "CIRCLE", "COMMENT")) it else "ACCOUNT"
    }
    try {
      val resp = SupabaseNetworkClient.restApi.insertModerationAppeal(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        body = SupabaseModerationAppealInsertDto(
          userId = userId,
          targetType = cleanTargetType,
          targetId = targetId.trim().ifBlank { userId },
          reason = reason.trim(),
          evidenceUrl = evidenceUrl?.trim()?.takeIf { it.isNotBlank() },
          status = "PENDING"
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Could not submit appeal.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error submitting appeal.")))
    }
  }

  suspend fun adminReviewAppealRemote(
    appealId: String,
    decision: String,
    notes: String? = null,
    accessToken: String? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Admin authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.adminReviewAppealRpc(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        request = SupabaseRpcAdminReviewAppealRequest(
          appealId = appealId,
          decision = decision.trim().uppercase(),
          notes = notes?.trim()?.takeIf { it.isNotBlank() }
        )
      )
      if (resp.isSuccessful) Result.success(Unit)
      else Result.failure(Exception(parseErrorMessage(resp.errorBody()?.string().orEmpty(), "Appeal review failed.")))
    } catch (e: Exception) {
      Result.failure(Exception(friendlyNetworkMessage(e, "Network error reviewing appeal.")))
    }
  }

  suspend fun markAllNotificationsRead(recipientId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured || recipientId.isBlank()) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(Unit)
    try {
      val resp = SupabaseNetworkClient.restApi.markNotificationsRead(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        recipientIdFilter = "eq.$recipientId",
        body = mapOf("is_read" to true)
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to mark read"))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun markNotificationRead(notificationId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured || notificationId.isBlank()) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken) ?: return@withContext Result.success(Unit)
    try {
      SupabaseNetworkClient.restApi.markSingleNotificationRead(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$notificationId",
        body = mapOf("is_read" to true)
      )
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteNotification(notificationId: String, accessToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext Result.success(Unit)
    val authHeader = authHeaderFor(accessToken)
      ?: return@withContext Result.failure(Exception("Authentication required."))
    try {
      val resp = SupabaseNetworkClient.restApi.deleteNotification(
        apiKey = SupabaseConfig.supabaseAnonKey,
        authHeader = authHeader,
        idFilter = "eq.$notificationId"
      )
      if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("Failed to delete notification"))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun fetchReelsByMusicTrack(
    trackId: String,
    currentUserId: String? = null,
    accessToken: String = ""
  ): Result<List<Post>> = withContext(Dispatchers.IO) {
    val cleanId = trackId.trim()
    if (!isConfigured || cleanId.isBlank()) return@withContext Result.success(emptyList())
    val postsRes = fetchPosts(
      currentUserId = currentUserId,
      accessToken = accessToken,
      offset = 0,
      limit = 80
    )
    postsRes.map { posts ->
      posts.filter { post ->
        post.musicAttachment?.trackId == cleanId ||
          post.audioTrackTitle?.contains(cleanId, ignoreCase = true) == true
      }
    }
  }

  // =========================================================================
  // 9. HELPERS (TIMESTAMPS, AGE & ERROR PARSING)
  // =========================================================================

  private fun calculateAge(dateOfBirth: String): Int {
    return try {
      val parts = dateOfBirth.split("-")
      if (parts.size == 3) {
        val y = parts[0].toInt()
        val m = parts[1].toInt()
        val d = parts[2].toInt()
        val cal = java.util.Calendar.getInstance()
        val cy = cal.get(java.util.Calendar.YEAR)
        val cm = cal.get(java.util.Calendar.MONTH) + 1
        val cd = cal.get(java.util.Calendar.DAY_OF_MONTH)
        var calculated = cy - y
        if (cm < m || (cm == m && cd < d)) calculated--
        calculated
      } else 20
    } catch (_: Exception) {
      20
    }
  }

  private fun formatIsoUtc(epochMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(epochMillis))
  }

  private fun parseIsoMillis(iso: String?): Long? {
    return TimestampUtils.parseIsoMillis(iso)
  }

  private fun formatRelativeTimestamp(iso: String?): String {
    return TimestampUtils.formatRelative(iso, fallback = iso?.take(10) ?: "Recently")
  }

  private fun formatShortClock(iso: String?): String {
    val millis = parseIsoMillis(iso) ?: return "Now"
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
  }

  private fun parseErrorMessage(jsonBody: String, fallback: String): String {
    if (jsonBody.isBlank()) return fallback
    return try {
      val trimmed = jsonBody.trim()
      val json = if (trimmed.startsWith("[")) JSONArray(trimmed).optJSONObject(0) ?: return fallback else JSONObject(trimmed)
      val raw = when {
        json.has("error_description") && !json.isNull("error_description") -> json.getString("error_description")
        json.has("msg") && !json.isNull("msg") -> json.getString("msg")
        json.has("message") && !json.isNull("message") -> json.getString("message")
        json.has("error") && !json.isNull("error") -> json.getString("error")
        else -> fallback
      }
      when {
        raw.contains("otp_expired", true) || raw.contains("Token has expired", true) ->
          "This verification or recovery link has expired. Please request a new one."
        raw.contains("Invalid login credentials", true) ->
          "Incorrect email or password. Please try again."
        raw.contains("Email not confirmed", true) ->
          "Your email address is not confirmed yet. Please check your inbox."
        else -> raw
      }
    } catch (_: Exception) {
      fallback
    }
  }

  private fun friendlyNetworkMessage(e: Exception, fallback: String): String {
    val msg = e.message.orEmpty()
    return when {
      e is java.net.UnknownHostException || msg.contains("Unable to resolve host", true) ->
        "No internet connection. Please reconnect and try again."
      e is java.net.SocketTimeoutException || msg.contains("timeout", true) ->
        "The server took too long to respond. Please retry."
      msg.isNotBlank() -> msg
      else -> fallback
    }
  }
}
