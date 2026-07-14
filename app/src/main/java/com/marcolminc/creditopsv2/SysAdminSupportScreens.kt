package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class SupportOverviewState(
    val loading: Boolean = true,
    val error: String? = null,
    val totalUsers: Int? = null,
    val activeDevices: Int? = null,
    val disabledDevices: Int? = null,
    val pendingPinResets: Int? = null,
    val healthLabel: String = "System health unavailable",
    val healthDetail: String = "Open support console again to refresh the latest status.",
    val tickets: List<SupportTicketUi> = emptyList(),
    val checkedAt: String = "Just now"
)

private data class SupportTicketUi(
    val title: String,
    val subtitle: String,
    val type: SupportTicketType
)

private enum class SupportTicketType { ResetPin, DisableDevice, ForceLogout, CreateUser, General }

@Composable
fun SysAdminSupportDashboard(
    user: User,
    onNavigateTo: (Screen) -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(SupportOverviewState()) }

    fun loadDashboard() {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            state = SupportOverviewState(
                loading = false,
                error = "Session expired. Please sign in again."
            )
            return
        }

        state = state.copy(loading = true, error = null)
        scope.launch {
            try {
                val overviewResponse = NetworkClient.api.supportOverview(auth)
                val usersResponse = NetworkClient.api.supportUsers(auth, perPage = 15, page = 1)
                val devicesResponse = NetworkClient.api.supportDevices(auth, perPage = 15, page = 1)
                val auditResponse = NetworkClient.api.supportAuditEvents(auth, perPage = 10, page = 1)

                val overviewJson = if (overviewResponse.isSuccessful) overviewResponse.body() else null
                val usersJson = if (usersResponse.isSuccessful) usersResponse.body() else null
                val devicesJson = if (devicesResponse.isSuccessful) devicesResponse.body() else null
                val auditJson = if (auditResponse.isSuccessful) auditResponse.body() else null

                val errorText = listOf(
                    overviewResponse.takeUnless { it.isSuccessful }?.let { "overview ${it.code()}" },
                    usersResponse.takeUnless { it.isSuccessful }?.let { "users ${it.code()}" },
                    devicesResponse.takeUnless { it.isSuccessful }?.let { "devices ${it.code()}" },
                    auditResponse.takeUnless { it.isSuccessful }?.let { "audits ${it.code()}" }
                ).filterNotNull().joinToString()

                state = SupportOverviewState(
                    loading = false,
                    error = errorText.takeIf { it.isNotBlank() }?.let { "Could not refresh: $it" },
                    totalUsers = firstIntValue(
                        overviewJson,
                        "total_users", "users_total", "user_count", "users_count", "totalUsers"
                    ) ?: totalFromPaginatedPayload(usersJson),
                    activeDevices = firstIntValue(
                        overviewJson,
                        "active_devices", "devices_active", "active_device_count", "activeDevices"
                    ) ?: countItemsWithStatus(devicesJson, "active"),
                    disabledDevices = firstIntValue(
                        overviewJson,
                        "disabled_devices", "devices_disabled", "disabled_device_count", "disabledDevices"
                    ) ?: countItemsWithStatus(devicesJson, "disabled"),
                    pendingPinResets = firstIntValue(
                        overviewJson,
                        "pending_pin_resets", "must_change_pin_count", "pendingPinResets", "pin_resets_pending"
                    ) ?: countUsersMustChangePin(usersJson),
                    healthLabel = resolveHealthLabel(overviewJson),
                    healthDetail = resolveHealthDetail(overviewJson),
                    tickets = supportTicketsFromAudit(auditJson).take(4),
                    checkedAt = formattedCheckedAt()
                )
            } catch (e: Exception) {
                state = SupportOverviewState(
                    loading = false,
                    error = "Could not connect to support portal: ${e.message ?: e::class.java.simpleName}"
                )
            }
        }
    }

    LaunchedEffect(Unit) { loadDashboard() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                RoleChip("System Admin · Support")
                Text(
                    text = "Welcome, ${user.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Technical support portal only",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            }
            FilledTonalIconButton(onClick = { loadDashboard() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh support console")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (state.loading) {
            SupportDashboardSkeleton()
        } else {
            state.error?.let { message ->
                SupportStatusCard(
                    icon = Icons.Default.ErrorOutline,
                    title = message,
                    subtitle = "Check connection, session, or sys_admin permissions.",
                    tone = SupportTone.Error,
                    trailing = null
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            SupportStatusCard(
                icon = Icons.Default.CheckCircle,
                title = state.healthLabel,
                subtitle = state.healthDetail,
                tone = SupportTone.Success,
                trailing = state.checkedAt
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SupportMetricCard(
                    title = "Total users",
                    value = state.totalUsers,
                    icon = Icons.Default.Group,
                    modifier = Modifier.weight(1f)
                )
                SupportMetricCard(
                    title = "Active devices",
                    value = state.activeDevices,
                    icon = Icons.Default.Devices,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SupportMetricCard(
                    title = "Disabled devices",
                    value = state.disabledDevices,
                    icon = Icons.Default.Block,
                    modifier = Modifier.weight(1f),
                    tone = SupportTone.Error
                )
                SupportMetricCard(
                    title = "Pending PIN resets",
                    value = state.pendingPinResets,
                    icon = Icons.Default.LockReset,
                    modifier = Modifier.weight(1f),
                    tone = SupportTone.Warning
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent support tickets",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = { onNavigateTo(Screen.SysAdminAudits) }) {
                    Text("View all", fontWeight = FontWeight.Bold)
                }
            }

            if (state.tickets.isEmpty()) {
                SupportEmptyTickets()
            } else {
                state.tickets.forEach { ticket ->
                    SupportTicketRow(ticket = ticket, onClick = { onNavigateTo(Screen.SysAdminAudits) })
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun SysAdminComingSoonScreen(
    title: String,
    subtitle: String,
    icon: ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f),
            modifier = Modifier.padding(top = 8.dp),
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
        )
    }
}

@Composable
private fun RoleChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private enum class SupportTone { Primary, Success, Warning, Error, Tertiary }

@Composable
private fun SupportStatusCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tone: SupportTone,
    trailing: String?
) {
    val toneColor = supportToneColor(tone)
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, null, tint = toneColor, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    trailing?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SupportMetricCard(
    title: String,
    value: Int?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: SupportTone = SupportTone.Primary
) {
    val toneColor = supportToneColor(tone)
    OutlinedCard(
        modifier = modifier.height(100.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = toneColor, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value?.toString() ?: "—",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SupportTicketRow(ticket: SupportTicketUi, onClick: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(supportTypeColor(ticket.type).copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(ticketIcon(ticket.type), null, tint = supportTypeColor(ticket.type), modifier = Modifier.size(21.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ticket.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ticket.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SupportDashboardSkeleton() {
    SupportStatusCard(
        icon = Icons.Default.SupportAgent,
        title = "Loading support console",
        subtitle = "Fetching support overview, users, devices, and audit events.",
        tone = SupportTone.Tertiary,
        trailing = null
    )
    Spacer(modifier = Modifier.height(10.dp))
    repeat(2) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            SkeletonBox(modifier = Modifier.weight(1f).height(100.dp), shape = RoundedCornerShape(16.dp))
            SkeletonBox(modifier = Modifier.weight(1f).height(100.dp), shape = RoundedCornerShape(16.dp))
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SupportEmptyTickets() {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FactCheck, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "No recent support tickets found.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.70f)
            )
        }
    }
}

@Composable
private fun supportToneColor(tone: SupportTone): Color {
    return when (tone) {
        SupportTone.Primary -> MaterialTheme.colorScheme.primary
        SupportTone.Success -> Color(0xFF2E7D32)
        SupportTone.Warning -> Color(0xFFF39C12)
        SupportTone.Error -> MaterialTheme.colorScheme.error
        SupportTone.Tertiary -> MaterialTheme.colorScheme.tertiary
    }
}

@Composable
private fun supportTypeColor(type: SupportTicketType): Color {
    return when (type) {
        SupportTicketType.ResetPin -> MaterialTheme.colorScheme.tertiary
        SupportTicketType.DisableDevice -> Color(0xFFF39C12)
        SupportTicketType.ForceLogout -> MaterialTheme.colorScheme.error
        SupportTicketType.CreateUser -> MaterialTheme.colorScheme.primary
        SupportTicketType.General -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.60f)
    }
}

private fun ticketIcon(type: SupportTicketType): ImageVector {
    return when (type) {
        SupportTicketType.ResetPin -> Icons.Default.LockReset
        SupportTicketType.DisableDevice -> Icons.Default.Block
        SupportTicketType.ForceLogout -> Icons.Default.Logout
        SupportTicketType.CreateUser -> Icons.Default.PersonAdd
        SupportTicketType.General -> Icons.Default.SupportAgent
    }
}

private fun resolveHealthLabel(payload: JsonElement?): String {
    val status = firstStringValue(payload, "status", "health", "system_status", "systemHealth")?.lowercase(Locale.ROOT)
    return when {
        status == null -> "Support overview loaded"
        status.contains("ok") || status.contains("healthy") || status.contains("operational") -> "All systems operational"
        status.contains("degraded") || status.contains("warning") -> "System health degraded"
        status.contains("down") || status.contains("failed") -> "System issue detected"
        else -> status.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
}

private fun resolveHealthDetail(payload: JsonElement?): String {
    return firstStringValue(payload, "message", "summary", "health_message", "description")
        ?: "API, device support, and audit visibility are available."
}

private fun firstIntValue(payload: JsonElement?, vararg keys: String): Int? {
    return valuesByKey(payload, keys.toSet()).firstNotNullOfOrNull { element ->
        runCatching {
            when {
                element.isJsonPrimitive && element.asJsonPrimitive.isNumber -> element.asInt
                element.isJsonPrimitive && element.asJsonPrimitive.isString -> element.asString.toIntOrNull()
                else -> null
            }
        }.getOrNull()
    }
}

private fun firstStringValue(payload: JsonElement?, vararg keys: String): String? {
    return valuesByKey(payload, keys.toSet()).firstNotNullOfOrNull { element ->
        runCatching {
            if (element.isJsonPrimitive) element.asString.takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }
}

private fun totalFromPaginatedPayload(payload: JsonElement?): Int? {
    val root = payload?.asObjectOrNull() ?: return null
    readInt(root, "total")?.let { return it }
    val data = root.get("data")?.asObjectOrNull()
    readInt(data, "total")?.let { return it }
    val meta = root.get("meta")?.asObjectOrNull() ?: data?.get("meta")?.asObjectOrNull()
    readInt(meta, "total")?.let { return it }
    return dataItems(payload).takeIf { it.isNotEmpty() }?.size
}

private fun countItemsWithStatus(payload: JsonElement?, status: String): Int? {
    val items = dataItems(payload)
    if (items.isEmpty()) return null
    return items.count { item ->
        val itemStatus = firstStringValue(item, "status", "device_status")?.lowercase(Locale.ROOT)
        itemStatus == status
    }
}

private fun countUsersMustChangePin(payload: JsonElement?): Int? {
    val items = dataItems(payload)
    if (items.isEmpty()) return null
    return items.count { item ->
        valuesByKey(item, setOf("must_change_pin", "mustChangePin")).any { value ->
            runCatching { value.asBoolean }.getOrDefault(false)
        }
    }
}

private fun supportTicketsFromAudit(payload: JsonElement?): List<SupportTicketUi> {
    return dataItems(payload).mapNotNull { item ->
        val event = firstStringValue(item, "event", "action", "description", "activity") ?: return@mapNotNull null
        val reason = firstStringValue(item, "support_reason", "reason", "note", "notes") ?: "Support action recorded."
        val target = firstStringValue(item, "target_user_name", "user_name", "target_name", "subject_name")
        val type = ticketTypeFrom(event)
        val title = when (type) {
            SupportTicketType.ResetPin -> "Reset PIN${target.labelSuffix()}"
            SupportTicketType.DisableDevice -> "Disable device${target.labelSuffix()}"
            SupportTicketType.ForceLogout -> "Force logout${target.labelSuffix()}"
            SupportTicketType.CreateUser -> "Create user${target.labelSuffix()}"
            SupportTicketType.General -> event.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
        SupportTicketUi(title = title, subtitle = reason, type = type)
    }
}

private fun String?.labelSuffix(): String = if (isNullOrBlank()) "" else " — $this"

private fun ticketTypeFrom(text: String): SupportTicketType {
    val normalized = text.lowercase(Locale.ROOT)
    return when {
        normalized.contains("reset") && normalized.contains("pin") -> SupportTicketType.ResetPin
        normalized.contains("disable") && normalized.contains("device") -> SupportTicketType.DisableDevice
        normalized.contains("force") && normalized.contains("logout") -> SupportTicketType.ForceLogout
        normalized.contains("create") && normalized.contains("user") -> SupportTicketType.CreateUser
        else -> SupportTicketType.General
    }
}

private fun dataItems(payload: JsonElement?): List<JsonElement> {
    val root = payload?.asObjectOrNull() ?: return emptyList()
    val data = root.get("data") ?: return emptyList()
    if (data.isJsonArray) return data.asJsonArray.map { it }
    val dataObject = data.asObjectOrNull() ?: return emptyList()
    val nested = dataObject.get("data")
    if (nested != null && nested.isJsonArray) return nested.asJsonArray.map { it }
    return emptyList()
}

private fun valuesByKey(payload: JsonElement?, keys: Set<String>): List<JsonElement> {
    val found = mutableListOf<JsonElement>()
    fun visit(element: JsonElement?) {
        when {
            element == null || element.isJsonNull -> Unit
            element.isJsonObject -> {
                val obj = element.asJsonObject
                obj.entrySet().forEach { (key, value) ->
                    if (key in keys) found.add(value)
                    visit(value)
                }
            }
            element.isJsonArray -> element.asJsonArray.forEach { visit(it) }
        }
    }
    visit(payload)
    return found
}

private fun readInt(obj: JsonObject?, key: String): Int? {
    val value = obj?.get(key) ?: return null
    return runCatching {
        when {
            value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> value.asInt
            value.isJsonPrimitive && value.asJsonPrimitive.isString -> value.asString.toIntOrNull()
            else -> null
        }
    }.getOrNull()
}

private fun JsonElement.asObjectOrNull(): JsonObject? {
    return if (isJsonObject) asJsonObject else null
}

private fun formattedCheckedAt(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
