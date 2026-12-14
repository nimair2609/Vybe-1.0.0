package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.notifications.VybeNotificationHelper
import com.example.notifications.VybeNotificationSyncJobService
import com.example.util.VybeCacheManager
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.util.concurrent.atomic.AtomicInteger

/**
 * Application entry point for VYBE.
 *
 * Ensures notification channels exist even when the app process is cold-started in the background
 * by Firebase Cloud Messaging, registers native OS JobScheduler background sync for when the app is
 * closed or backgrounded, initializes the single shared media cache / Coil ImageLoader, and tracks
 * foreground/background lifecycle state accurately.
 */
class VybeApplication : Application(), ImageLoaderFactory {

  private val startedActivitiesCount = AtomicInteger(0)

  override fun newImageLoader(): ImageLoader = VybeCacheManager.getImageLoader(this)

  override fun onCreate() {
    super.onCreate()

    // 0. Initialize single application-level media & image cache manager and local/session stores
    try {
      VybeCacheManager.init(this)
      Coil.setImageLoader(VybeCacheManager.getImageLoader(this))
    } catch (e: Throwable) {
      Log.w("VybeApplication", "VybeCacheManager init notice: ${e.message}")
    }
    try {
      val um = getSystemService(android.content.Context.USER_SERVICE) as? android.os.UserManager
      val isUnlocked = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
        um?.isUserUnlocked ?: true
      } else true
      if (isUnlocked) {
        com.example.data.session.SessionManager.getInstance(this)
        com.example.data.local.VybeLocalStore.getInstance(this)
      }
    } catch (e: Throwable) {
      Log.w("VybeApplication", "Local store init notice: ${e.message}")
    }

    // 1. Initialize FirebaseApp with fallback options to ensure FCM token acquisition works
    // even before a custom google-services.json is attached.
    try {
      if (FirebaseApp.getApps(this).isEmpty()) {
        try {
          FirebaseApp.initializeApp(this)
        } catch (_: Throwable) {}
      }
      val existingApp = FirebaseApp.getApps(this).firstOrNull()
      val currentKey = existingApp?.options?.apiKey.orEmpty()
      val needsKeyFallback = existingApp == null ||
        ((currentKey.isBlank() || currentKey == "API_KEY_FROM_BUILD_CONFIG") && BuildConfig.GOOGLE_API_KEY.isNotBlank())
      if (needsKeyFallback) {
        try { existingApp?.delete() } catch (_: Throwable) {}
        val fallbackBuilder = FirebaseOptions.Builder()
          .setApplicationId("1:675799521050:android:e80aea6e02d0b1dda47ea3")
          .setProjectId("vybe-1c966")
          .setGcmSenderId("675799521050")
        if (BuildConfig.GOOGLE_API_KEY.isNotBlank()) {
          fallbackBuilder.setApiKey(BuildConfig.GOOGLE_API_KEY)
        }
        FirebaseApp.initializeApp(this, fallbackBuilder.build())
      }
    } catch (e: Throwable) {
      Log.w("VybeApplication", "FirebaseApp init fallback notice: ${e.message}")
    }

    // 2. Initialize high-priority notification channels (Heads-up banners, sound, vibration)
    try {
      VybeNotificationHelper.initNotificationChannels(this)
    } catch (_: Throwable) {}

    // 3. Register native OS JobScheduler to sync notifications periodically when the app is NOT OPEN
    try {
      VybeNotificationSyncJobService.schedule(this)
    } catch (_: Throwable) {}

    // 4. Track activity lifecycle for immediate background handling
    registerActivityLifecycleCallbacks(
      object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

        override fun onActivityStarted(activity: Activity) {
          if (startedActivitiesCount.incrementAndGet() > 0) {
            VybeNotificationHelper.isAppInForeground = true
          }
        }

        override fun onActivityResumed(activity: Activity) {
          VybeNotificationHelper.isAppInForeground = true
        }

        override fun onActivityPaused(activity: Activity) {}

        override fun onActivityStopped(activity: Activity) {
          if (startedActivitiesCount.decrementAndGet().coerceAtLeast(0).also { startedActivitiesCount.set(it) } == 0) {
            VybeNotificationHelper.isAppInForeground = false
            VybeNotificationHelper.activeOpenConversationId = null
            // Trigger quick background check in 10s after app is minimized
            try {
              VybeNotificationSyncJobService.scheduleQuickCheck(this@VybeApplication, 10_000L)
            } catch (_: Throwable) {}
          }
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

        override fun onActivityDestroyed(activity: Activity) {}
      }
    )
  }
}
