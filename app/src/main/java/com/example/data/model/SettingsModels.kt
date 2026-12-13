package com.example.data.model

enum class AppThemeMode(val title: String) {
  DARK("Dark Cyber-Luxe"),
  LIGHT("Light Clean"),
  SYSTEM("System Default")
}

data class SupportTicketMessage(
  val id: String,
  val ticketId: String,
  val senderId: String = "",
  val isStaffReply: Boolean = false,
  val message: String,
  val createdAt: String = "Just now"
)

data class SupportTicket(
  val id: String,
  val userId: String = "",
  val category: String, // GENERAL, ACCOUNT, BUG, SAFETY, APPEAL, BILLING, CREATOR, BUSINESS
  val priority: String = "NORMAL", // LOW, NORMAL, HIGH, URGENT
  val subject: String,
  val message: String,
  val status: String = "OPEN", // OPEN, IN_PROGRESS, WAITING_USER, RESOLVED, CLOSED
  val createdAt: String,
  val createdAtIso: String? = null,
  val resolutionNotes: String? = null,
  val agentResponse: String? = null,
  val username: String = "",
  val displayName: String = "",
  val messages: List<SupportTicketMessage> = emptyList()
)

data class ModerationAppeal(
  val id: String,
  val userId: String = "",
  val targetType: String = "ACCOUNT", // ACCOUNT, POST, CIRCLE, COMMENT
  val targetId: String = "",
  val reason: String = "",
  val evidenceUrl: String? = null,
  val status: String = "PENDING", // PENDING, UNDER_REVIEW, APPROVED, REJECTED
  val decisionNotes: String? = null,
  val createdAt: String = "Recently",
  val username: String = "",
  val displayName: String = "",
  val isBanned: Boolean = false,
  val isSuspended: Boolean = false
)

data class TimeManagementStats(
  val todayUsageMinutes: Int = 42,
  val dailyAverageMinutes: Int = 38,
  val weeklyTotalHours: Float = 4.4f,
  val breakReminderMinutes: Int = 45,
  val isBreakReminderEnabled: Boolean = true,
  val dailyLimitMinutes: Int = 90,
  val isDailyLimitEnabled: Boolean = false
)

data class ActiveDeviceSession(
  val id: String,
  val deviceModel: String,
  val platform: String,
  val locationApprox: String,
  val lastActiveTimestamp: String,
  val isCurrent: Boolean
)

data class NotificationPreferences(
  val pushDirectMessages: Boolean = true,
  val pushPostReactions: Boolean = true,
  val pushComments: Boolean = true,
  val pushTimeCapsuleUnlocks: Boolean = true,
  val pushCrossedPathsRequests: Boolean = true,
  val pushUnloadRoomActivity: Boolean = false,
  val emailSecurityAlerts: Boolean = true,
  val emailWeeklyDigest: Boolean = false
)

data class UserActivityItem(
  val id: String,
  val type: String, // "POST_CREATED", "COMMENT_ADDED", "REACTION_GIVEN", "STORY_SHARED", "CAPSULE_SEALED"
  val title: String,
  val details: String,
  val timestamp: String
)
