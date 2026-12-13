package com.example.data.model

data class CreatorStats(
  val totalImpressions30d: Int = 0,
  val engagementRatePercent: Float = 0f,
  val netFollowersGain30d: Int = 0,
  val profileVisits30d: Int = 0,
  val estimatedMonthlyEarningsInr: Int = 0,
  val pendingPayoutInr: Int = 0,
  val confirmedPayoutInr: Int = 0,
  val isMonetizationApproved: Boolean = false,
  val brandCollaborationReadiness: String = "Not Applied"
)

enum class ReportTargetType {
  POST, REEL, STORY, COMMENT, ROOM, COMMUNITY_POST, USER_PROFILE, SHOP_REVIEW, CROSSED_PATHS_MESSAGE
}

enum class ReportStatus {
  PENDING, INVESTIGATING, ACTION_TAKEN, DISMISSED
}

data class AdminReport(
  val id: String,
  val targetType: ReportTargetType,
  val targetId: String,
  val summaryText: String,
  val reportedByUsername: String,
  val reportedUser: String,
  val reason: String,
  val timestamp: String,
  val status: ReportStatus = ReportStatus.PENDING,
  val severity: String = "Medium",
  val rawTargetType: String = targetType.name,
  val rawStatus: String = status.name,
  val adminNotes: String? = null
)

enum class NotificationType {
  LIKE,
  COMMENT_OR_REPLY,
  FOLLOW,
  DIRECT_MESSAGE,
  GROUP_MESSAGE,
  ROOM_INVITATION,
  TIME_CAPSULE_INVITATION,
  TIME_CAPSULE_UNLOCK,
  DOUBLE_TAKE_RESPONSE,
  CROSSED_PATHS_INTERACTION,
  BUSINESS_VERIFICATION_UPDATE,
  LIVE_STREAM_ALERT,
  SECURITY_ACCOUNT_UPDATE,
  SHOP_REVIEW
}

data class NotificationItem(
  val id: String,
  val type: NotificationType,
  val title: String,
  val message: String,
  val timestamp: String,
  val createdAtIso: String? = null,
  val isRead: Boolean = false,
  val actorUser: User? = null,
  val destinationScreen: String? = null,
  val targetEntityId: String? = null,
  val contentPreviewUrl: String? = null,
  val contentSnippet: String? = null,
  val isReel: Boolean = false,
  val eventKey: String? = null
)

enum class AdminSubRole(val displayName: String) {
  OWNER_ADMIN("Owner / Super Admin"),
  TECHNICAL_ADMIN("Technical Administrator"),
  CONTENT_MODERATOR("Content Moderator"),
  COMPLIANCE_OFFICER("Trust & Safety Compliance"),
  GROWTH_ANALYST("Growth & Advertising Analyst")
}

data class AdminAppSettings(
  val appName: String = "VYBE",
  val companyName: String = "NR Next | NR Group",
  val isMaintenanceMode: Boolean = false,
  val registrationMode: String = "OPEN",
  val minAgeRequirement: Int = 13,
  val matureContentAgeGate: Int = 18,
  val maxDailyDmLimit: Int = 50,
  val isMonetizationSandboxEnabled: Boolean = true
)

enum class AdCampaignPlacement(val displayName: String) {
  FEED_NATIVE("Feed Native Card"),
  EXPLORE_BANNER("Explore Zone Banner"),
  STORIES_INTERSTITIAL("Stories Interstitial");

  val label: String
    get() = displayName
}

enum class AdCampaignStatus {
  ACTIVE, PAUSED, SCHEDULED, DRAFT, COMPLETED, ARCHIVED
}

data class AdCampaign(
  val id: String,
  val advertiserName: String,
  val campaignTitle: String,
  val placement: AdCampaignPlacement = AdCampaignPlacement.FEED_NATIVE,
  val creativeUrl: String = "",
  val targetCtaUrl: String = "",
  val ctaButtonText: String = "Learn More",
  val dailyBudgetInr: Int = 1000,
  val totalBudgetInr: Int = 10000,
  val spentInr: Int = 0,
  val impressions: Int = 0,
  val clicks: Int = 0,
  val status: AdCampaignStatus = AdCampaignStatus.ACTIVE,
  val startDateIso: String = "2026-10-01",
  val endDateIso: String = "2026-12-31"
)

enum class IntegrationHealth {
  HEALTHY, DEGRADED, MISSING, ERROR
}

data class AdminIntegrationItem(
  val id: String,
  val name: String,
  val provider: String,
  val category: String,
  val purpose: String,
  val status: IntegrationHealth = IntegrationHealth.HEALTHY,
  val maskedSecret: String = "••••••••",
  val lastCheckedIso: String = "Live",
  val requiredFields: List<String> = emptyList(),
  val documentationUrl: String = "",
  val setupInstructions: String = "",
  val isDynamicallyToggleable: Boolean = false,
  val isEnabled: Boolean = true
)

data class AdminAuditLog(
  val id: String,
  val adminEmail: String,
  val adminRole: String,
  val action: String,
  val targetType: String,
  val targetId: String,
  val details: String,
  val timestamp: String
)

data class AdminDashboardStats(
  val totalUsers: Int = 0,
  val activeUsers24h: Int = 0,
  val activeUsers7d: Int = 0,
  val totalPosts: Int = 0,
  val totalReels: Int = 0,
  val totalStories: Int = 0,
  val totalCommunities: Int = 0,
  val verifiedCreators: Int = 0,
  val pendingReports: Int = 0,
  val activeAdCampaigns: Int = 0,
  val totalImpressionsCount: Int = 0,
  val totalClicksCount: Int = 0,
  val storageUsageMb: Float = 0f,
  val apiErrorCount24h: Int = 0,
  val backendStatus: String = "UNCONFIGURED",
  val realtimeLatencyMs: Int = 0,
  val openTickets: Int = 0,
  val pendingAppeals: Int = 0,
  val pendingVerifications: Int = 0,
  val businessPending: Int = 0,
  val suspendedUsers: Int = 0,
  val bannedUsers: Int = 0,
  val totalCircles: Int = 0,
  val totalPrograms: Int = 0,
  val activeDevices: Int = 0
)

data class PlatformSafetyLimits(
  val maxPostLength: Int = 2000,
  val maxMediaPerPost: Int = 10,
  val maxReportsBeforeAutoHide: Int = 5,
  val newAccountCooldownMinutes: Int = 0
)

data class PlatformConfig(
  val storiesEnabled: Boolean = true,
  val circlesEnabled: Boolean = true,
  val growEnabled: Boolean = true,
  val opportunitiesEnabled: Boolean = true,
  val directMessagesEnabled: Boolean = true,
  val voiceRoomsEnabled: Boolean = true,
  val crossedPathsEnabled: Boolean = true,
  val timeCapsulesEnabled: Boolean = true,
  val unfilteredEnabled: Boolean = true,
  val whatNextEnabled: Boolean = true,
  val doubleTakeEnabled: Boolean = true,
  val liveStreamEnabled: Boolean = true,
  val voiceCallsEnabled: Boolean = true,
  val spiritualModeEnabled: Boolean = true,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "VYBE is undergoing scheduled performance upgrades. We'll be back shortly!",
  val announcementBanner: String = "",
  val announcementActive: Boolean = false,
  val announcementLink: String = "",
  val communityGuidelinesUrl: String = "https://vybeonline.netlify.app/community-guidelines",
  val minAndroidVersionCode: Int = 1,
  val latestAndroidVersionCode: Int = 1,
  val forceUpdateUrl: String = "",
  val registrationMode: String = "OPEN",
  val safetyLimits: PlatformSafetyLimits = PlatformSafetyLimits()
)

data class AdminCapabilities(
  val viewDashboard: Boolean = false,
  val viewAnalytics: Boolean = false,
  val viewAuditLogs: Boolean = false,
  val exportData: Boolean = false,
  val moderateContent: Boolean = false,
  val resolveReports: Boolean = false,
  val moderateCircles: Boolean = false,
  val moderateGrow: Boolean = false,
  val moderateExperiences: Boolean = false,
  val manageAudio: Boolean = false,
  val suspendUsers: Boolean = false,
  val banUsers: Boolean = false,
  val grantBadges: Boolean = false,
  val grantWorkerBadge: Boolean = false,
  val manageVerifications: Boolean = false,
  val manageBusinesses: Boolean = false,
  val manageSupportTickets: Boolean = false,
  val reviewAppeals: Boolean = false,
  val manageStaff: Boolean = false,
  val managePlatformConfig: Boolean = false,
  val sendBroadcastPush: Boolean = false,
  val publishGrowPrograms: Boolean = false
)

data class AdminIdentityInfo(
  val isAdmin: Boolean = false,
  val isOwner: Boolean = false,
  val role: String = "USER",
  val email: String = "",
  val permissions: AdminCapabilities = AdminCapabilities()
)

data class LicensedMusicTrack(
  val trackId: String = "",
  val title: String = "",
  val artist: String = "",
  val albumName: String = "",
  val durationSeconds: Int = 30,
  val previewUrl: String? = null,
  val coverArtUrl: String? = null,
  val isTrending: Boolean = false,
  val usageCount: Int = 0
) {
  val displayLabel: String
    get() = if (artist.isNotBlank()) "$title — $artist" else title

  fun toAttachment(): MusicAttachment = MusicAttachment(
    trackId = trackId,
    title = title,
    artist = artist,
    previewUrl = previewUrl,
    streamUrl = previewUrl,
    durationSeconds = durationSeconds,
    coverUrl = coverArtUrl
  )
}

data class BadgeVerificationRequest(
  val id: String,
  val userId: String,
  val username: String,
  val displayName: String,
  val avatarUrl: String = "",
  val requestType: String = "VERIFIED", // VERIFIED, VIP, SHOP, WORKER
  val fullName: String = "",
  val category: String = "",
  val identityDocumentUrl: String? = null,
  val statement: String = "",
  val status: String = "PENDING", // PENDING, APPROVED, REJECTED, MORE_INFO_REQUIRED, EXPIRED
  val rejectionReason: String? = null,
  val adminNotes: String? = null,
  val vipExpiresAtIso: String? = null,
  val userResponseStatus: String = "NONE", // NONE, PENDING_ACCEPTANCE, ACCEPTED, DECLINED
  val createdAtIso: String? = null,
  val timestampLabel: String = "Recently"
) {
  val reviewerNotes: String?
    get() = adminNotes
}
