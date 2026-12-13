package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.VybeViewModel
import com.example.ui.components.VybeEmptyState
import com.example.ui.components.VybeSurfaceCard
import com.example.ui.components.contrastingContentColor
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeVerifiedGold

fun LazyListScope.adminOverviewItems(
  stats: AdminDashboardStats,
  identity: AdminIdentityInfo,
  auditLogs: List<AdminAuditLog>,
  onRefresh: () -> Unit,
  onNavigateTab: (AdminTab) -> Unit
) {
  item(key = "overview_role_card") {
    val palette = LocalVybePalette.current
    VybeSurfaceCard(containerColor = palette.elevated) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "VYBE Command Center",
            fontFamily = PlusJakartaSansFontFamily,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = "Role: ${identity.role} • Backend: ${stats.backendStatus}",
            fontSize = 11.sp,
            color = palette.textSecondary
          )
        }
        OutlinedButton(
          onClick = onRefresh,
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("admin_overview_refresh_btn")
        ) {
          Icon(Icons.Default.Refresh, contentDescription = "Refresh metrics", modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Sync", fontSize = 12.sp, color = palette.textPrimary)
        }
      }
    }
  }

  item(key = "overview_kpi_grid") {
    val palette = LocalVybePalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OverviewKpiCard(
          label = "Total Users",
          value = stats.totalUsers.toString(),
          sub = "DAU: ${stats.activeUsers24h} • WAU: ${stats.activeUsers7d}",
          tint = palette.accent,
          onClick = {},
          modifier = Modifier.weight(1f)
        )
        OverviewKpiCard(
          label = "Pending Reports",
          value = stats.pendingReports.toString(),
          sub = "Trust & Safety Queue",
          tint = if (stats.pendingReports > 0) palette.danger else palette.success,
          onClick = { onNavigateTab(AdminTab.MODERATION) },
          modifier = Modifier.weight(1f)
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OverviewKpiCard(
          label = "Open Tickets",
          value = stats.openTickets.toString(),
          sub = "Appeals pending: ${stats.pendingAppeals}",
          tint = VybeVerifiedGold,
          onClick = { onNavigateTab(AdminTab.SUPPORT) },
          modifier = Modifier.weight(1f)
        )
        OverviewKpiCard(
          label = "Badges & Shops",
          value = "${stats.pendingVerifications + stats.businessPending}",
          sub = "Verifications: ${stats.pendingVerifications} • Shops: ${stats.businessPending}",
          tint = palette.accentSecondary,
          onClick = { onNavigateTab(AdminTab.VERIFICATIONS) },
          modifier = Modifier.weight(1f)
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OverviewKpiCard(
          label = "Content & Ecosystem",
          value = stats.totalPosts.toString(),
          sub = "Stories: ${stats.totalStories} • Circles: ${stats.totalCircles} • Grow: ${stats.totalPrograms}",
          tint = palette.textPrimary,
          onClick = {},
          modifier = Modifier.weight(1f)
        )
        OverviewKpiCard(
          label = "Enforcement & Push",
          value = "${stats.suspendedUsers + stats.bannedUsers}",
          sub = "Susp: ${stats.suspendedUsers} • Ban: ${stats.bannedUsers} • Push: ${stats.activeDevices}",
          tint = palette.warning,
          onClick = {},
          modifier = Modifier.weight(1f)
        )
      }
    }
  }

  item(key = "overview_audit_header") {
    val palette = LocalVybePalette.current
    Text(
      text = "Recent Administrative Audit Logs (${auditLogs.size})",
      fontFamily = PlusJakartaSansFontFamily,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = palette.textPrimary
    )
  }

  if (auditLogs.isEmpty()) {
    item(key = "overview_audit_empty") {
      VybeEmptyState(
        icon = Icons.Default.History,
        title = "No Audit Entries Yet",
        subtitle = "Administrative moderation and configuration changes appear here in real time."
      )
    }
  } else {
    items(auditLogs.take(15), key = { "ov_log_${it.id}" }) { log ->
      val palette = LocalVybePalette.current
      VybeSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = log.action,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accent
          )
          Text(
            text = log.timestamp,
            fontSize = 10.sp,
            color = palette.textSecondary
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = log.details.ifBlank { "${log.targetType} (${log.targetId})" },
          fontSize = 12.sp,
          color = palette.textPrimary
        )
        Text(
          text = "${log.adminRole} • ${log.adminEmail}",
          fontSize = 10.sp,
          color = palette.textMuted
        )
      }
    }
  }
}

@Composable
private fun OverviewKpiCard(
  label: String,
  value: String,
  sub: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  VybeSurfaceCard(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Text(label, fontSize = 11.sp, color = palette.textSecondary, fontWeight = FontWeight.Medium)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = value,
      fontFamily = PlusJakartaSansFontFamily,
      fontSize = 22.sp,
      fontWeight = FontWeight.ExtraBold,
      color = tint
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(sub, fontSize = 10.sp, color = palette.textMuted, maxLines = 2)
  }
}

fun LazyListScope.adminSupportAndAppealsItems(
  tickets: List<SupportTicket>,
  appeals: List<ModerationAppeal>,
  identity: AdminIdentityInfo,
  viewModel: VybeViewModel,
  onFeedback: (String) -> Unit
) {
  val canManageTickets = identity.isOwner || identity.permissions.manageSupportTickets
  val canReviewAppeals = identity.isOwner || identity.permissions.reviewAppeals

  item(key = "admin_tickets_header") {
    val palette = LocalVybePalette.current
    Text(
      text = "Support Desk Queue (${tickets.size})",
      fontFamily = PlusJakartaSansFontFamily,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = palette.textPrimary
    )
  }

  if (!canManageTickets) {
    item(key = "admin_tickets_locked") {
      VybeEmptyState(
        icon = Icons.Default.Lock,
        title = "Support Queue Restricted",
        subtitle = "Your role (${identity.role}) does not include support ticket management."
      )
    }
  } else if (tickets.isEmpty()) {
    item(key = "admin_tickets_empty") {
      VybeEmptyState(
        icon = Icons.Default.SupportAgent,
        title = "No Support Tickets",
        subtitle = "All user support requests have been cleared."
      )
    }
  } else {
    items(tickets, key = { "adm_tk_${it.id}" }) { ticket ->
      AdminTicketCard(
        ticket = ticket,
        onReply = { replyText, nextStatus ->
          viewModel.replySupportTicket(
            ticketId = ticket.id,
            message = replyText,
            isStaffReply = true,
            nextStatus = nextStatus
          ) { _, msg -> onFeedback(msg ?: "Reply recorded.") }
        },
        onUpdateStatus = { status ->
          viewModel.updateSupportTicketStatus(ticket.id, status) { _, msg ->
            onFeedback(msg ?: "Ticket updated to $status.")
          }
        }
      )
    }
  }

  item(key = "admin_appeals_header") {
    val palette = LocalVybePalette.current
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Moderation Appeals Queue (${appeals.size})",
      fontFamily = PlusJakartaSansFontFamily,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = palette.textPrimary
    )
  }

  if (!canReviewAppeals) {
    item(key = "admin_appeals_locked") {
      VybeEmptyState(
        icon = Icons.Default.Lock,
        title = "Appeals Queue Restricted",
        subtitle = "Your role (${identity.role}) does not include appeal reviews."
      )
    }
  } else if (appeals.isEmpty()) {
    item(key = "admin_appeals_empty") {
      VybeEmptyState(
        icon = Icons.Default.Gavel,
        title = "No Pending Appeals",
        subtitle = "No moderation appeals await review."
      )
    }
  } else {
    items(appeals, key = { "adm_ap_${it.id}" }) { appeal ->
      AdminAppealCard(
        appeal = appeal,
        onDecision = { decision, notes ->
          viewModel.reviewModerationAppeal(
            appealId = appeal.id,
            decision = decision,
            notes = notes
          ) { _, msg -> onFeedback(msg ?: "Appeal updated.") }
        }
      )
    }
  }
}

@Composable
private fun AdminTicketCard(
  ticket: SupportTicket,
  onReply: (String, String) -> Unit,
  onUpdateStatus: (String) -> Unit
) {
  val palette = LocalVybePalette.current
  var replyInput by remember(ticket.id) { mutableStateOf("") }
  val statusTint = when (ticket.status.uppercase()) {
    "RESOLVED", "CLOSED" -> palette.success
    "IN_PROGRESS", "WAITING_USER" -> VybeVerifiedGold
    else -> palette.accent
  }

  VybeSurfaceCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_ticket_card_${ticket.id}")
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = ticket.subject.ifBlank { "Support Request" },
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          color = palette.textPrimary
        )
        Text(
          text = "${ticket.category} • ${ticket.priority} • @${ticket.username.ifBlank { ticket.userId.take(8) }}",
          fontSize = 11.sp,
          color = palette.textSecondary
        )
      }
      Surface(
        color = statusTint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp)
      ) {
        Text(
          text = ticket.status,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = statusTint,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(ticket.message, fontSize = 12.sp, color = palette.textPrimary)

    if (ticket.messages.isNotEmpty()) {
      Spacer(modifier = Modifier.height(8.dp))
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ticket.messages.takeLast(4).forEach { msg ->
          Surface(
            color = if (msg.isStaffReply) palette.accent.copy(alpha = 0.12f) else palette.elevated,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "${if (msg.isStaffReply) "Staff" else "User"}: ${msg.message}",
              fontSize = 11.sp,
              color = palette.textPrimary,
              modifier = Modifier.padding(8.dp)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
      value = replyInput,
      onValueChange = { replyInput = it },
      label = { Text("Staff Reply") },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("admin_ticket_reply_input_${ticket.id}")
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      OutlinedButton(
        onClick = { onUpdateStatus("IN_PROGRESS") },
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
          .weight(1f)
          .defaultMinSize(minHeight = 48.dp)
      ) {
        Text("In Progress", fontSize = 11.sp, color = palette.textPrimary)
      }
      OutlinedButton(
        onClick = { onUpdateStatus("RESOLVED") },
        border = BorderStroke(1.dp, palette.success.copy(alpha = 0.6f)),
        modifier = Modifier
          .weight(1f)
          .defaultMinSize(minHeight = 48.dp)
      ) {
        Text("Resolve", fontSize = 11.sp, color = palette.success, fontWeight = FontWeight.Bold)
      }
      Button(
        onClick = {
          val clean = replyInput.trim()
          if (clean.isNotBlank()) {
            onReply(clean, "WAITING_USER")
            replyInput = ""
          }
        },
        enabled = replyInput.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.accent,
          contentColor = contrastingContentColor(palette.accent)
        ),
        modifier = Modifier
          .weight(1f)
          .defaultMinSize(minHeight = 48.dp)
          .testTag("admin_ticket_reply_btn_${ticket.id}")
      ) {
        Text("Send", fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun AdminAppealCard(
  appeal: ModerationAppeal,
  onDecision: (String, String) -> Unit
) {
  val palette = LocalVybePalette.current
  var notesInput by remember(appeal.id) { mutableStateOf(appeal.decisionNotes.orEmpty()) }
  val statusTint = when (appeal.status.uppercase()) {
    "APPROVED" -> palette.success
    "REJECTED" -> palette.danger
    else -> VybeVerifiedGold
  }

  VybeSurfaceCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_appeal_card_${appeal.id}")
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${appeal.targetType} Appeal • @${appeal.username.ifBlank { appeal.userId.take(8) }}",
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          color = palette.textPrimary
        )
        Text(
          text = "Submitted ${appeal.createdAt}" +
            (if (appeal.isBanned) " • BANNED" else "") +
            (if (appeal.isSuspended) " • SUSPENDED" else ""),
          fontSize = 11.sp,
          color = palette.textSecondary
        )
      }
      Surface(color = statusTint.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(
          text = appeal.status,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = statusTint,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(appeal.reason, fontSize = 12.sp, color = palette.textPrimary)
    if (!appeal.evidenceUrl.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text("Evidence: ${appeal.evidenceUrl}", fontSize = 11.sp, color = palette.accentSecondary)
    }

    if (appeal.status == "PENDING" || appeal.status == "UNDER_REVIEW") {
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = notesInput,
        onValueChange = { notesInput = it },
        label = { Text("Decision Notes") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { onDecision("REJECTED", notesInput.ifBlank { "Appeal upheld by Trust & Safety." }) },
          border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.6f)),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("admin_appeal_reject_${appeal.id}")
        ) {
          Text("Reject", color = palette.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = { onDecision("APPROVED", notesInput.ifBlank { "Account / content restored upon appeal." }) },
          colors = ButtonDefaults.buttonColors(containerColor = palette.success, contentColor = Color.White),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("admin_appeal_approve_${appeal.id}")
        ) {
          Text("Approve & Restore", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

fun LazyListScope.adminPlatformControlsItems(
  config: PlatformConfig,
  identity: AdminIdentityInfo,
  viewModel: VybeViewModel,
  onFeedback: (String) -> Unit
) {
  if (!identity.isOwner && !identity.permissions.managePlatformConfig) {
    item(key = "controls_owner_only") {
      VybeEmptyState(
        icon = Icons.Default.Lock,
        title = "Owner Admin Required",
        subtitle = "Global feature flags, maintenance mode, and rollout controls are locked to OWNER_ADMIN."
      )
    }
    return
  }

  item(key = "platform_controls_editor") {
    PlatformControlsEditorCard(
      initialConfig = config,
      onSave = { updated ->
        viewModel.savePlatformConfig(updated) { _, msg ->
          onFeedback(msg ?: "Platform configuration updated.")
        }
      }
    )
  }
}

@Composable
private fun PlatformControlsEditorCard(
  initialConfig: PlatformConfig,
  onSave: (PlatformConfig) -> Unit
) {
  val palette = LocalVybePalette.current
  var draft by remember(initialConfig) { mutableStateOf(initialConfig) }
  var minVerText by remember(initialConfig) { mutableStateOf(initialConfig.minAndroidVersionCode.toString()) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    VybeSurfaceCard {
      Text(
        "Platform Governance & Emergency Controls",
        fontFamily = PlusJakartaSansFontFamily,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )
      Spacer(modifier = Modifier.height(8.dp))

      ConfigToggleRow(
        title = "Maintenance Mode",
        subtitle = "Blocks non-admin user access during upgrades",
        checked = draft.maintenanceMode,
        testTag = "control_maintenance_switch"
      ) { draft = draft.copy(maintenanceMode = it) }

      OutlinedTextField(
        value = draft.maintenanceMessage,
        onValueChange = { draft = draft.copy(maintenanceMessage = it) },
        label = { Text("Maintenance Banner Message") },
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(10.dp))
      Text("Registration Gate", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Spacer(modifier = Modifier.height(4.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("OPEN", "INVITE_ONLY", "CLOSED").forEach { mode ->
          FilterChip(
            selected = draft.registrationMode == mode,
            onClick = { draft = draft.copy(registrationMode = mode) },
            label = { Text(mode, fontSize = 11.sp) },
            modifier = Modifier.testTag("control_reg_$mode")
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      ConfigToggleRow(
        title = "Global Announcement Banner",
        subtitle = "Displays top notice strip across Android & Web",
        checked = draft.announcementActive,
        testTag = "control_announcement_switch"
      ) { draft = draft.copy(announcementActive = it) }

      OutlinedTextField(
        value = draft.announcementBanner,
        onValueChange = { draft = draft.copy(announcementBanner = it) },
        label = { Text("Announcement Text") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = draft.announcementLink,
        onValueChange = { draft = draft.copy(announcementLink = it) },
        label = { Text("Announcement Action URL (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = minVerText,
          onValueChange = { raw ->
            minVerText = raw.filter { it.isDigit() }
            val parsed = minVerText.toIntOrNull()?.coerceAtLeast(1) ?: 1
            draft = draft.copy(minAndroidVersionCode = parsed)
          },
          label = { Text("Min Android VersionCode") },
          singleLine = true,
          modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
          value = draft.forceUpdateUrl,
          onValueChange = { draft = draft.copy(forceUpdateUrl = it) },
          label = { Text("Force Update URL") },
          singleLine = true,
          modifier = Modifier.weight(1.4f)
        )
      }
    }

    VybeSurfaceCard {
      Text(
        "Live Feature Toggles (Social & Grow)",
        fontFamily = PlusJakartaSansFontFamily,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )
      Spacer(modifier = Modifier.height(6.dp))

      ConfigToggleRow("VYBE Grow Ecosystem", "Enables Grow workspace & switcher", draft.growEnabled, "flag_grow") {
        draft = draft.copy(growEnabled = it)
      }
      ConfigToggleRow("Growth Circles", "Enables Circles discovery & hubs", draft.circlesEnabled, "flag_circles") {
        draft = draft.copy(circlesEnabled = it)
      }
      ConfigToggleRow("Spiritual Mode", "Enables mindful sanctuary mode", draft.spiritualModeEnabled, "flag_spiritual") {
        draft = draft.copy(spiritualModeEnabled = it)
      }
      ConfigToggleRow("Unload Voice Rooms", "Live group audio spaces", draft.voiceRoomsEnabled, "flag_unload") {
        draft = draft.copy(voiceRoomsEnabled = it)
      }
      ConfigToggleRow("Unfiltered Zone", "Raw live-camera feed", draft.unfilteredEnabled, "flag_unfiltered") {
        draft = draft.copy(unfilteredEnabled = it)
      }
      ConfigToggleRow("What Next Polls", "Interactive audience predictions", draft.whatNextEnabled, "flag_what_next") {
        draft = draft.copy(whatNextEnabled = it)
      }
      ConfigToggleRow("Time Capsules", "Scheduled memory capsules", draft.timeCapsulesEnabled, "flag_capsules") {
        draft = draft.copy(timeCapsulesEnabled = it)
      }
      ConfigToggleRow("Double Take", "Two-sided prompt matching", draft.doubleTakeEnabled, "flag_double_take") {
        draft = draft.copy(doubleTakeEnabled = it)
      }
      ConfigToggleRow("Crossed Paths", "Nearby serendipity encounters", draft.crossedPathsEnabled, "flag_crossed_paths") {
        draft = draft.copy(crossedPathsEnabled = it)
      }
      ConfigToggleRow("Live Broadcasts", "Interactive video streaming", draft.liveStreamEnabled, "flag_live_stream") {
        draft = draft.copy(liveStreamEnabled = it)
      }

      Spacer(modifier = Modifier.height(12.dp))
      Button(
        onClick = { onSave(draft) },
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.accent,
          contentColor = contrastingContentColor(palette.accent)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
          .testTag("save_platform_config_button")
      ) {
        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Publish Platform Configuration", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun ConfigToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit
) {
  val palette = LocalVybePalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Text(subtitle, fontSize = 11.sp, color = palette.textSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag)
    )
  }
}
