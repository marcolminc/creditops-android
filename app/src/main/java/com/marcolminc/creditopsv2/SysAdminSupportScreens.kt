package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import retrofit2.Response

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
    val id: Int? = null,
    val title: String,
    val subtitle: String,
    val type: SupportTicketType
)

private enum class SupportTicketType { ResetPin, DisableDevice, ForceLogout, CreateUser, General }

private enum class SupportCreateTab(val label: String) { User("User"), Region("Region"), Branch("Branch") }


data class SysAdminUserUi(
    val id: Int,
    val name: String,
    val phone: String,
    val role: String,
    val status: String,
    val branchId: Int? = null,
    val regionId: Int? = null,
    val branchName: String? = null,
    val regionName: String? = null,
    val mustChangePin: Boolean = false,
    val activeDevices: Int? = null
) {
    val isDisabled: Boolean get() = status.lowercase(Locale.ROOT).contains("disabled")

    fun roleLabel(): String = supportRoleLabel(role)

    fun scopeLabel(): String {
        return when {
            !branchName.isNullOrBlank() -> branchName
            !regionName.isNullOrBlank() -> regionName
            branchId != null -> "Assigned branch"
            regionId != null -> "Assigned region"
            role == "sys_admin" -> "Support"
            role in listOf("ceo", "auditor") -> "All branches"
            else -> "No branch/region"
        }
    }
}



private data class SysAdminDeviceUi(
    val id: Int,
    val userId: Int? = null,
    val userName: String = "Unknown user",
    val userPhone: String? = null,
    val userRole: String? = null,
    val deviceId: String = "",
    val deviceName: String = "Unknown device",
    val platform: String = "android",
    val appVersion: String? = null,
    val osVersion: String? = null,
    val status: String = "active",
    val lastSeenAt: String? = null
) {
    val isDisabled: Boolean get() = status.lowercase(Locale.ROOT).contains("disabled")

    fun ownerLabel(): String {
        val roleLabel = userRole?.takeIf { it.isNotBlank() }?.let { supportRoleLabel(it) }
        return listOfNotNull(userName, roleLabel).joinToString(" · ")
    }

    fun deviceSubtitle(): String {
        return listOfNotNull(
            platform.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() },
            osVersion?.takeIf { it.isNotBlank() }?.let { "OS $it" },
            appVersion?.takeIf { it.isNotBlank() }?.let { "App $it" }
        ).joinToString(" · ").ifBlank { "Device metadata not captured" }
    }
}

private enum class SupportDeviceActionType { Disable, Reactivate, RemoteWipe, Remove }

private data class SupportDeviceActionRequestUi(
    val device: SysAdminDeviceUi,
    val type: SupportDeviceActionType
)

private data class SysAdminAuditUi(
    val id: Int,
    val event: String,
    val actorName: String = "System",
    val actorPhone: String? = null,
    val actorRole: String? = null,
    val branchName: String? = null,
    val regionName: String? = null,
    val auditableType: String? = null,
    val auditableId: Int? = null,
    val supportReason: String? = null,
    val createdAt: String? = null,
    val details: String? = null
) {
    fun eventLabel(): String = supportEventLabel(event)

    fun actorLabel(): String {
        val role = actorRole?.takeIf { it.isNotBlank() }?.let { supportRoleLabel(it) }
        return listOfNotNull(actorName.takeIf { it.isNotBlank() }, role)
            .joinToString(" · ")
            .ifBlank { "System" }
    }

    fun scopeLabel(): String = listOfNotNull(
        branchName?.takeIf { it.isNotBlank() },
        regionName?.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { "All support scope" }

    fun targetLabel(): String {
        val type = auditableType?.takeIf { it.isNotBlank() }?.let { supportTargetTypeLabel(it) }
        return when {
            type != null && auditableId != null -> "$type #$auditableId"
            type != null -> type
            auditableId != null -> "Record #$auditableId"
            else -> "No target record"
        }
    }

    fun matches(query: String, category: SupportAuditCategory): Boolean {
        val normalized = query.trim().lowercase(Locale.ROOT)
        val categoryMatch = category == SupportAuditCategory.All || category.matches(event)
        if (!categoryMatch) return false
        if (normalized.isBlank()) return true
        return listOf(
            event, eventLabel(), actorName, actorPhone.orEmpty(), actorRole.orEmpty(),
            branchName.orEmpty(), regionName.orEmpty(), auditableType.orEmpty(),
            supportReason.orEmpty(), details.orEmpty()
        ).any { it.lowercase(Locale.ROOT).contains(normalized) }
    }
}

private enum class SupportAuditCategory(val label: String) {
    All("All"), Device("Device"), Pin("PIN"), User("User"), Auth("Auth");

    fun matches(event: String): Boolean {
        val normalized = event.lowercase(Locale.ROOT)
        return when (this) {
            All -> true
            Device -> normalized.contains("device") || normalized.contains("remote_wipe")
            Pin -> normalized.contains("pin") || normalized.contains("password")
            User -> normalized.contains("user") || normalized.contains("staff")
            Auth -> normalized.contains("auth") || normalized.contains("login") || normalized.contains("security_question")
        }
    }
}

private fun supportRoleLabel(role: String): String = when (role) {
    "fo" -> "Field Officer"
    "bm" -> "Branch Manager"
    "rm" -> "Regional Manager"
    "ceo" -> "CEO"
    "auditor" -> "Auditor"
    "sys_admin" -> "System Admin"
    else -> role.replace('_', ' ').split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }
}

private fun supportRoleOptions(): List<Pair<String, String>> = listOf(
    "fo" to "Field Officer",
    "bm" to "Branch Manager",
    "rm" to "Regional Manager",
    "ceo" to "CEO",
    "auditor" to "Auditor",
    "sys_admin" to "System Admin"
)

private data class SupportReferenceOption(
    val id: Int,
    val name: String,
    val subtitle: String? = null
)


@Composable
fun SysAdminSupportDashboard(
    user: User,
    onNavigateTo: (Screen) -> Unit,
    refreshKey: Int = 0
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(SupportOverviewState()) }
    val scrollState = rememberScrollState()
    var pullDistance by remember { mutableStateOf(0f) }
    var selectedTicket by remember { mutableStateOf<SupportTicketUi?>(null) }
    var ticketActionLoading by remember { mutableStateOf(false) }
    var ticketActionMessage by remember { mutableStateOf<String?>(null) }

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
                val ticketsResponse = NetworkClient.api.pinResetTickets(auth, perPage = 10, page = 1, status = "support_open")

                val overviewJson = if (overviewResponse.isSuccessful) overviewResponse.body() else null
                val usersJson = if (usersResponse.isSuccessful) usersResponse.body() else null
                val devicesJson = if (devicesResponse.isSuccessful) devicesResponse.body() else null
                val ticketsJson = if (ticketsResponse.isSuccessful) ticketsResponse.body() else null

                val errorText = listOf(
                    overviewResponse.takeUnless { it.isSuccessful }?.let { "overview ${it.code()}" },
                    usersResponse.takeUnless { it.isSuccessful }?.let { "users ${it.code()}" },
                    devicesResponse.takeUnless { it.isSuccessful }?.let { "devices ${it.code()}" },
                    ticketsResponse.takeUnless { it.isSuccessful }?.let { "tickets ${it.code()}" }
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
                    pendingPinResets = totalFromPaginatedPayload(ticketsJson) ?: supportTicketsFromPinResetPayload(ticketsJson).size,
                    healthLabel = resolveHealthLabel(overviewJson),
                    healthDetail = resolveHealthDetail(overviewJson),
                    tickets = supportTicketsFromPinResetPayload(ticketsJson).take(4),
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

    LaunchedEffect(refreshKey) { loadDashboard() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .pointerInput(state.loading) {
                detectVerticalDragGestures(
                    onDragCancel = { pullDistance = 0f },
                    onDragEnd = {
                        if (pullDistance > 120f && !state.loading) {
                            loadDashboard()
                        }
                        pullDistance = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (scrollState.value == 0 && dragAmount > 0f) {
                            pullDistance += dragAmount
                            change.consume()
                        }
                    }
                )
            }
            .verticalScroll(scrollState)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Welcome, ${user.name}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pull down from the top to refresh pending support work.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
            if (pullDistance > 0f && scrollState.value == 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (pullDistance > 120f) "Release to refresh" else "Pull down to refresh",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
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

            ticketActionMessage?.let { message ->
                SupportStatusCard(
                    icon = Icons.Default.CheckCircle,
                    title = message,
                    subtitle = "The pending ticket list has been refreshed.",
                    tone = SupportTone.Success,
                    trailing = null
                )
                Spacer(modifier = Modifier.height(10.dp))
            }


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

            SupportMetricCard(
                title = "Pending tickets",
                value = state.pendingPinResets,
                icon = Icons.Default.LockReset,
                modifier = Modifier.fillMaxWidth(),
                tone = SupportTone.Warning
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Pending tickets",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (state.tickets.isEmpty()) {
                SupportEmptyTickets()
            } else {
                state.tickets.forEach { ticket ->
                    SupportTicketRow(ticket = ticket, onClick = { selectedTicket = ticket })
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    selectedTicket?.let { ticket ->
        PinResetTicketWorkDialog(
            ticket = ticket,
            loading = ticketActionLoading,
            onDismiss = { if (!ticketActionLoading) selectedTicket = null },
            onResolve = { temporaryPin, reason ->
                val ticketId = ticket.id
                val auth = sessionManager.getAuthHeader()
                when {
                    ticketId == null -> state = state.copy(error = "Ticket id is missing. Refresh support console and try again.")
                    auth == null -> state = state.copy(error = "Session expired. Please sign in again.")
                    else -> scope.launch {
                        ticketActionLoading = true
                        try {
                            val response = NetworkClient.api.resolvePinResetTicket(
                                auth,
                                ticketId,
                                ResolvePinResetTicketRequest(
                                    supportReason = reason,
                                    temporaryPin = temporaryPin
                                )
                            )
                            if (response.isSuccessful) {
                                val serverPin = firstStringValue(response.body(), "temporary_pin", "temporaryPin")
                                ticketActionMessage = serverPin?.let { "Ticket resolved. Temporary PIN: $it" }
                                    ?: "Ticket resolved successfully."
                                selectedTicket = null
                                loadDashboard()
                            } else {
                                state = state.copy(error = apiErrorMessage("Could not resolve ticket", response))
                            }
                        } catch (e: Exception) {
                            state = state.copy(error = "Could not resolve ticket: ${e.message ?: e::class.java.simpleName}")
                        } finally {
                            ticketActionLoading = false
                        }
                    }
                }
            },
            onReject = { reason ->
                val ticketId = ticket.id
                val auth = sessionManager.getAuthHeader()
                when {
                    ticketId == null -> state = state.copy(error = "Ticket id is missing. Refresh support console and try again.")
                    auth == null -> state = state.copy(error = "Session expired. Please sign in again.")
                    else -> scope.launch {
                        ticketActionLoading = true
                        try {
                            val response = NetworkClient.api.rejectPinResetTicket(
                                auth,
                                ticketId,
                                SupportReasonRequest(reason)
                            )
                            if (response.isSuccessful) {
                                ticketActionMessage = "Ticket rejected."
                                selectedTicket = null
                                loadDashboard()
                            } else {
                                state = state.copy(error = apiErrorMessage("Could not reject ticket", response))
                            }
                        } catch (e: Exception) {
                            state = state.copy(error = "Could not reject ticket: ${e.message ?: e::class.java.simpleName}")
                        } finally {
                            ticketActionLoading = false
                        }
                    }
                }
            }
        )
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
fun SysAdminDevicesScreen(
    refreshKey: Int = 0,
    searchVisible: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<SysAdminDeviceUi>>(emptyList()) }
    var page by remember { mutableStateOf(1) }
    var canLoadMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var staleOnly by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<SupportDeviceActionRequestUi?>(null) }

    fun loadDevices(reset: Boolean) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        val targetPage = if (reset) 1 else page + 1
        scope.launch {
            try {
                val response = NetworkClient.api.supportDevices(
                    authorization = auth,
                    perPage = 20,
                    page = targetPage,
                    search = searchQuery.trim().ifBlank { null },
                    status = statusFilter,
                    platform = null,
                    staleDays = if (staleOnly) 7 else null
                )
                if (response.isSuccessful) {
                    val parsed = supportDevicesFromPayload(response.body())
                    devices = if (reset) parsed else devices + parsed
                    page = targetPage
                    canLoadMore = parsed.size >= 20
                } else {
                    error = apiErrorMessage("Could not load devices", response)
                }
            } catch (e: Exception) {
                error = "Could not load devices: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun performDeviceAction(action: SupportDeviceActionRequestUi, reason: String) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            pendingAction = null
            return
        }
        loading = true
        error = null
        message = null
        scope.launch {
            try {
                val body = SupportReasonRequest(reason)
                val response = when (action.type) {
                    SupportDeviceActionType.Disable -> NetworkClient.api.disableDevice(auth, action.device.id, body)
                    SupportDeviceActionType.Reactivate -> NetworkClient.api.reactivateDevice(auth, action.device.id, body)
                    SupportDeviceActionType.RemoteWipe -> NetworkClient.api.remoteWipeDevice(auth, action.device.id, body)
                    SupportDeviceActionType.Remove -> NetworkClient.api.deleteDevice(auth, action.device.id, body)
                }
                if (response.isSuccessful) {
                    message = when (action.type) {
                        SupportDeviceActionType.Disable -> "Device disabled successfully."
                        SupportDeviceActionType.Reactivate -> "Device reactivated successfully."
                        SupportDeviceActionType.RemoteWipe -> "Remote wipe command queued."
                        SupportDeviceActionType.Remove -> "Device removed and linked refresh tokens revoked."
                    }
                    loadDevices(reset = true)
                } else {
                    error = apiErrorMessage("Device action failed", response)
                }
            } catch (e: Exception) {
                error = "Device action failed: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
                pendingAction = null
            }
        }
    }

    LaunchedEffect(refreshKey, searchQuery, statusFilter, staleOnly) {
        delay(250)
        loadDevices(reset = true)
    }

    pendingAction?.let { action ->
        DeviceSupportReasonDialog(
            action = action,
            onDismiss = { pendingAction = null },
            onSubmit = { reason -> performDeviceAction(action, reason) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        if (searchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search device, owner, phone") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SupportFilterChip("All", statusFilter == null && !staleOnly) {
                statusFilter = null
                staleOnly = false
            }
            SupportFilterChip("Active", statusFilter == "active") {
                statusFilter = "active"
                staleOnly = false
            }
            SupportFilterChip("Disabled", statusFilter == "disabled") {
                statusFilter = "disabled"
                staleOnly = false
            }
            SupportFilterChip("Stale 7 days", staleOnly) {
                staleOnly = !staleOnly
                if (staleOnly) statusFilter = null
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        message?.let {
            SupportStatusCard(Icons.Default.CheckCircle, it, "The device list has been refreshed.", SupportTone.Success, null)
            Spacer(modifier = Modifier.height(10.dp))
        }
        error?.let {
            SupportStatusCard(Icons.Default.ErrorOutline, it, "Check connection, permissions, or support reason.", SupportTone.Error, null)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (loading && devices.isEmpty()) {
            SupportUsersSkeleton()
        } else if (devices.isEmpty()) {
            SupportEmptyState(
                icon = Icons.Default.Devices,
                title = "No devices found",
                subtitle = "Try another filter or wait for users to sign in and register their phones."
            )
        } else {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                devices.forEach { device ->
                    SysAdminDeviceRow(
                        device = device,
                        enabled = !loading,
                        onAction = { type -> pendingAction = SupportDeviceActionRequestUi(device, type) }
                    )
                }
                if (canLoadMore) {
                    OutlinedButton(
                        onClick = { loadDevices(reset = false) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading
                    ) {
                        Text(if (loading) "Loading..." else "Load more devices")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}


@Composable
fun SysAdminAuditsScreen(
    refreshKey: Int = 0,
    searchVisible: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var audits by remember { mutableStateOf<List<SysAdminAuditUi>>(emptyList()) }
    var page by remember { mutableStateOf(1) }
    var canLoadMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf(SupportAuditCategory.All) }

    fun loadAudits(reset: Boolean) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        val targetPage = if (reset) 1 else page + 1
        scope.launch {
            try {
                val response = NetworkClient.api.supportAuditEvents(
                    authorization = auth,
                    perPage = 25,
                    page = targetPage
                )
                if (response.isSuccessful) {
                    val parsed = supportAuditsFromPayload(response.body())
                    audits = if (reset) parsed else audits + parsed
                    page = targetPage
                    canLoadMore = parsed.size >= 25
                } else {
                    error = apiErrorMessage("Could not load audit events", response)
                }
            } catch (e: Exception) {
                error = "Could not load audit events: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(refreshKey) { loadAudits(reset = true) }

    val visibleAudits = remember(audits, searchQuery, category) {
        audits.filter { it.matches(searchQuery, category) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        if (searchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search event, actor, reason") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear audit search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SupportAuditCategory.values().forEach { item ->
                SupportFilterChip(item.label, category == item) { category = item }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        error?.let {
            SupportStatusCard(Icons.Default.ErrorOutline, it, "Audit feed is restricted to authorized system administrators.", SupportTone.Error, null)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (loading && audits.isEmpty()) {
            SupportUsersSkeleton()
        } else if (visibleAudits.isEmpty()) {
            SupportEmptyState(
                icon = Icons.Default.FactCheck,
                title = "No audit events found",
                subtitle = "Try another search/filter or refresh after support actions are performed."
            )
        } else {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleAudits.forEach { audit ->
                    SysAdminAuditRow(audit = audit)
                }
                if (canLoadMore) {
                    OutlinedButton(
                        onClick = { loadAudits(reset = false) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading
                    ) {
                        Text(if (loading) "Loading..." else "Load more audit events")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}


@Composable
fun SysAdminUsersScreen(
    refreshKey: Int,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onUserCreated: (SysAdminUserUi) -> Unit,
    onUserClick: (SysAdminUserUi) -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<SysAdminUserUi>>(emptyList()) }
    var page by remember { mutableStateOf(1) }
    var canLoadMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var roleFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var pinOnly by remember { mutableStateOf(false) }
    var showCreateUserDialog by remember { mutableStateOf(false) }
    val searchActive = searchQuery.trim().isNotBlank()

    fun loadUsers(reset: Boolean) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        val targetPage = if (reset) 1 else page + 1
        scope.launch {
            try {
                val trimmedSearch = searchQuery.trim()
                val searchingGlobally = trimmedSearch.isNotBlank()
                val response = NetworkClient.api.supportUsers(
                    authorization = auth,
                    perPage = 20,
                    page = targetPage,
                    search = trimmedSearch.ifBlank { null },
                    role = if (searchingGlobally) null else roleFilter,
                    status = if (searchingGlobally) null else statusFilter,
                    mustChangePin = if (searchingGlobally) null else pinOnly.takeIf { it }
                )
                if (response.isSuccessful) {
                    val parsed = supportUsersFromPayload(response.body())
                    users = if (reset) parsed else users + parsed
                    page = targetPage
                    canLoadMore = parsed.size >= 20
                } else {
                    error = apiErrorMessage("Could not load users", response)
                }
            } catch (e: Exception) {
                error = "Could not load users: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(refreshKey, roleFilter, statusFilter, pinOnly, searchQuery) {
        delay(250)
        loadUsers(reset = true)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .blur(if (showCreateUserDialog) 10.dp else 0.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { value ->
                        if (value.isNotBlank()) {
                            roleFilter = null
                            statusFilter = null
                            pinOnly = false
                        }
                        onSearchQueryChange(value)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search by name, phone, branch, or role") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp)
                )

                if (searchActive) {
                    Text(
                        text = "Searching all account types",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            if (!searchActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SupportFilterChip("All", roleFilter == null && statusFilter == null && !pinOnly) {
                        roleFilter = null
                        statusFilter = null
                        pinOnly = false
                    }
                    SupportFilterChip("Must change PIN", pinOnly) {
                        pinOnly = true
                        statusFilter = null
                        roleFilter = null
                    }
                    SupportFilterChip("Disabled", statusFilter == "disabled") {
                        statusFilter = "disabled"
                        roleFilter = null
                        pinOnly = false
                    }
                    supportRoleOptions().forEach { (role, label) ->
                        SupportFilterChip(label, roleFilter == role) {
                            roleFilter = role
                            statusFilter = null
                            pinOnly = false
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

        error?.let {
            SupportStatusCard(
                icon = Icons.Default.ErrorOutline,
                title = it,
                subtitle = "Check your connection, then try again.",
                tone = SupportTone.Error,
                trailing = null
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (loading && users.isEmpty()) {
            SupportUsersSkeleton()
        } else if (users.isEmpty()) {
            SupportEmptyState(
                icon = Icons.Default.Group,
                title = "No users found",
                subtitle = "Try another filter or add a user."
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                users.forEach { user ->
                    SysAdminUserRow(user = user, onClick = { onUserClick(user) })
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (canLoadMore) {
                    OutlinedButton(
                        onClick = { loadUsers(reset = false) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading
                    ) {
                        Text(if (loading) "Loading..." else "Load more users")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreateUserDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .blur(if (showCreateUserDialog) 10.dp else 0.dp)
                .padding(end = 18.dp, bottom = 18.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp, pressedElevation = 8.dp),
            icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
            text = { Text("Add") }
        )

        if (showCreateUserDialog) {
            SysAdminCreateUserDialog(
                onDismiss = { showCreateUserDialog = false },
                onCreated = { user ->
                    showCreateUserDialog = false
                    onUserCreated(user)
                    loadUsers(reset = true)
                }
            )
        }
    }
}

@Composable
fun SysAdminUserDetailScreen(
    initialUser: SysAdminUserUi?,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    var user by remember(initialUser?.id) { mutableStateOf(initialUser) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var resetDialog by remember { mutableStateOf(false) }
    var logoutDialog by remember { mutableStateOf(false) }

    fun refreshUser() {
        val id = initialUser?.id ?: return
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        scope.launch {
            try {
                val response = NetworkClient.api.staffUser(auth, id)
                if (response.isSuccessful) {
                    response.body()?.data?.let { user = it.toSysAdminUserUi() }
                } else {
                    error = apiErrorMessage("Could not refresh user", response)
                }
            } catch (e: Exception) {
                error = "Could not refresh user: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(initialUser?.id) { refreshUser() }

    val current = user
    if (current == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            SupportEmptyState(
                icon = Icons.Default.ErrorOutline,
                title = "No user selected",
                subtitle = "Return to Users and select an account."
            )
            OutlinedButton(onClick = onBack) { Text("Back to Users") }
        }
        return
    }

    if (resetDialog) {
        ResetPinDialog(
            user = current,
            onDismiss = { resetDialog = false },
            onSubmit = { pin, reason ->
                val auth = sessionManager.getAuthHeader()
                if (auth == null) {
                    error = "Session expired. Please sign in again."
                    resetDialog = false
                    return@ResetPinDialog
                }
                scope.launch {
                    loading = true
                    error = null
                    try {
                        val response = NetworkClient.api.resetStaffUserPin(
                            auth,
                            current.id,
                            ResetUserPinRequest(temporaryPin = pin, supportReason = reason)
                        )
                        if (response.isSuccessful) {
                            message = "Temporary PIN reset. User must change PIN on next login."
                            response.body()?.data?.let { user = it.toSysAdminUserUi() }
                            onChanged()
                        } else {
                            error = apiErrorMessage("PIN reset failed", response)
                        }
                    } catch (e: Exception) {
                        error = "PIN reset failed: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        loading = false
                        resetDialog = false
                    }
                }
            }
        )
    }

    if (logoutDialog) {
        ForceLogoutDialog(
            user = current,
            onDismiss = { logoutDialog = false },
            onSubmit = { reason ->
                val auth = sessionManager.getAuthHeader()
                if (auth == null) {
                    error = "Session expired. Please sign in again."
                    logoutDialog = false
                    return@ForceLogoutDialog
                }
                scope.launch {
                    loading = true
                    error = null
                    try {
                        val response = NetworkClient.api.forceLogoutStaffUser(
                            auth,
                            current.id,
                            ForceLogoutUserRequest(supportReason = reason)
                        )
                        if (response.isSuccessful) {
                            message = "User sessions revoked successfully."
                            onChanged()
                        } else {
                            error = apiErrorMessage("Force logout failed", response)
                        }
                    } catch (e: Exception) {
                        error = "Force logout failed: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        loading = false
                        logoutDialog = false
                    }
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = current.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = current.roleLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )
            Text(
                text = current.scopeLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        message?.let {
            SupportStatusCard(Icons.Default.CheckCircle, it, "Action completed successfully.", SupportTone.Success, null)
            Spacer(modifier = Modifier.height(10.dp))
        }
        error?.let {
            SupportStatusCard(Icons.Default.ErrorOutline, it, "Check the details and try again.", SupportTone.Error, null)
            Spacer(modifier = Modifier.height(10.dp))
        }

        SysAdminUserFactRow("Account status", current.status, if (current.isDisabled) SupportTone.Error else SupportTone.Success)
        SysAdminUserFactRow("Role", current.roleLabel(), SupportTone.Primary)
        SysAdminUserFactRow("Scope", current.scopeLabel(), SupportTone.Tertiary)
        SysAdminUserFactRow("Must change PIN", if (current.mustChangePin) "true" else "false", if (current.mustChangePin) SupportTone.Warning else SupportTone.Success)
        SysAdminUserFactRow("Registered devices", current.activeDevices?.let { "$it active device(s)" } ?: "Open Devices tab to view", SupportTone.Tertiary)

        Spacer(modifier = Modifier.height(14.dp))
        Text("Support actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(onClick = { resetDialog = true }, modifier = Modifier.fillMaxWidth(), enabled = !loading) {
            Icon(Icons.Default.LockReset, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Reset PIN")
        }
        OutlinedButton(onClick = { logoutDialog = true }, modifier = Modifier.fillMaxWidth(), enabled = !loading) {
            Icon(Icons.Default.Logout, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Force logout", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun SysAdminCreateUserScreen(
    onBack: () -> Unit,
    onCreated: (SysAdminUserUi) -> Unit
) {
    SysAdminCreateUserDialog(onDismiss = onBack, onCreated = onCreated)
}

@Composable
fun SysAdminCreateUserDialog(
    onDismiss: () -> Unit,
    onCreated: (SysAdminUserUi) -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var selectedTab by remember { mutableStateOf(SupportCreateTab.User) }

    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("fo") }
    var selectedBranch by remember { mutableStateOf<SupportReferenceOption?>(null) }
    var selectedRegion by remember { mutableStateOf<SupportReferenceOption?>(null) }
    var temporaryPin by remember { mutableStateOf("") }
    var supportReason by remember { mutableStateOf("") }

    var regionName by remember { mutableStateOf("") }
    var regionCode by remember { mutableStateOf("") }

    var branchName by remember { mutableStateOf("") }
    var branchCode by remember { mutableStateOf("") }
    var branchRegion by remember { mutableStateOf<SupportReferenceOption?>(null) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf<String?>(null) }
    var referencesLoading by remember { mutableStateOf(false) }
    var referenceError by remember { mutableStateOf<String?>(null) }
    var branches by remember { mutableStateOf<List<SupportReferenceOption>>(emptyList()) }
    var regions by remember { mutableStateOf<List<SupportReferenceOption>>(emptyList()) }

    fun loadReferences() {
        val auth = sessionManager.getAuthHeader() ?: return
        referencesLoading = true
        referenceError = null
        scope.launch {
            try {
                val branchResponse = NetworkClient.api.branches(auth, perPage = 100, page = 1)
                val regionResponse = NetworkClient.api.regions(auth, perPage = 100, page = 1)
                branches = if (branchResponse.isSuccessful) supportReferenceOptionsFromPayload(branchResponse.body()) else emptyList()
                regions = if (regionResponse.isSuccessful) supportReferenceOptionsFromPayload(regionResponse.body()) else emptyList()
                val failures = listOf(
                    branchResponse.takeUnless { it.isSuccessful }?.let { "branches ${it.code()}" },
                    regionResponse.takeUnless { it.isSuccessful }?.let { "regions ${it.code()}" }
                ).filterNotNull()
                referenceError = failures.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Could not load ")
            } catch (e: Exception) {
                referenceError = "Could not load branch/region lists: ${e.message ?: e::class.java.simpleName}"
            } finally {
                referencesLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadReferences() }

    LaunchedEffect(selectedTab) {
        error = null
        success = null
        focusManager.clearFocus()
    }

    LaunchedEffect(role) {
        when (role) {
            "fo", "bm" -> selectedRegion = null
            "rm" -> selectedBranch = null
            else -> {
                selectedBranch = null
                selectedRegion = null
            }
        }
    }

    fun validateUser(): String? {
        val digits = phone.filter { it.isDigit() }
        return when {
            name.trim().length < 3 -> "Enter the user's full name."
            !(digits.length == 10 && digits.startsWith("0")) -> "Phone must use local format, for example 0712345678."
            role !in listOf("fo", "bm", "rm", "ceo", "auditor", "sys_admin") -> "Select a valid role."
            role in listOf("fo", "bm") && selectedBranch == null -> "Select the branch for this ${supportRoleLabel(role)} account."
            role == "rm" && selectedRegion == null -> "Select the region for this Regional Manager account."
            temporaryPin.length != 6 || temporaryPin.any { !it.isDigit() } -> "Temporary PIN must be exactly 6 digits."
            supportReason.trim().length < 10 -> "Support reason must explain why this account is being created."
            else -> null
        }
    }

    fun validateRegion(): String? {
        return when {
            regionName.trim().length < 3 -> "Enter a clear region name."
            regionCode.trim().length < 2 -> "Enter a short region code."
            else -> null
        }
    }

    fun validateBranch(): String? {
        return when {
            branchRegion == null -> "Select the region this branch belongs to."
            branchName.trim().length < 3 -> "Enter a clear branch name."
            branchCode.trim().length < 2 -> "Enter a short branch code."
            else -> null
        }
    }

    fun submitUser() {
        val validation = validateUser()
        if (validation != null) {
            error = validation
            return
        }
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        success = null
        scope.launch {
            try {
                val response = NetworkClient.api.createStaffUser(
                    auth,
                    CreateStaffUserRequest(
                        name = name.trim(),
                        phone = phone.filter { it.isDigit() },
                        role = role,
                        branchId = selectedBranch?.id,
                        regionId = selectedRegion?.id,
                        temporaryPin = temporaryPin,
                        supportReason = supportReason.trim()
                    )
                )
                if (response.isSuccessful) {
                    val created = response.body()?.data
                    if (created != null) {
                        onCreated(created.toSysAdminUserUi())
                    } else {
                        error = "User created, but the server returned no user body. Refresh the Users list."
                    }
                } else {
                    error = apiErrorMessage("Could not create user", response)
                }
            } catch (e: Exception) {
                error = "Could not create user: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun submitRegion() {
        val validation = validateRegion()
        if (validation != null) {
            error = validation
            return
        }
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        success = null
        scope.launch {
            try {
                val response = NetworkClient.api.createRegion(
                    auth,
                    CreateRegionRequest(
                        name = regionName.trim(),
                        code = regionCode.trim()
                    )
                )
                if (response.isSuccessful) {
                    success = "Region created. It is now available for regional managers and branches."
                    regionName = ""
                    regionCode = ""
                    loadReferences()
                } else {
                    error = apiErrorMessage("Could not create region", response)
                }
            } catch (e: Exception) {
                error = "Could not create region: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun submitBranch() {
        val validation = validateBranch()
        if (validation != null) {
            error = validation
            return
        }
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Please sign in again."
            return
        }
        loading = true
        error = null
        success = null
        scope.launch {
            try {
                val response = NetworkClient.api.createBranch(
                    auth,
                    CreateBranchRequest(
                        regionId = branchRegion!!.id,
                        name = branchName.trim(),
                        code = branchCode.trim()
                    )
                )
                if (response.isSuccessful) {
                    success = "Branch created. It is now available when creating Field Officer and Branch Manager accounts."
                    branchName = ""
                    branchCode = ""
                    loadReferences()
                } else {
                    error = apiErrorMessage("Could not create branch", response)
                }
            } catch (e: Exception) {
                error = "Could not create branch: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    val tabs = SupportCreateTab.values().toList()
    val submitLabel = when (selectedTab) {
        SupportCreateTab.User -> "Create user"
        SupportCreateTab.Region -> "Create region"
        SupportCreateTab.Branch -> "Create branch"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.08f))
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 14.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    tonalElevation = 1.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Create",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close create panel")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp)
                        .imePadding()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TabRow(
                        selectedTabIndex = tabs.indexOf(selectedTab),
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        tabs.forEach { tab ->
                            Tab(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                text = { Text(tab.label, fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    error?.let {
                        SupportStatusCard(Icons.Default.ErrorOutline, it, "Check the highlighted details, then try again.", SupportTone.Error, null)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    success?.let {
                        SupportStatusCard(Icons.Default.CheckCircle, it, "Branch and region selectors refresh automatically.", SupportTone.Success, null)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (selectedTab != SupportCreateTab.Region) {
                        referenceError?.let {
                            SupportStatusCard(Icons.Default.ErrorOutline, it, "Create Region can still be used. Branch and user branch selectors need the list to load.", SupportTone.Warning, null)
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    when (selectedTab) {
                        SupportCreateTab.User -> {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Full name") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it.filter(Char::isDigit).take(10) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Phone number") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Role", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                supportRoleOptions().forEach { (value, label) ->
                                    SupportFilterChip(label = label, selected = role == value) { role = value }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            when (role) {
                                "fo", "bm" -> SupportReferenceDropdown(
                                    label = "Branch",
                                    selected = selectedBranch,
                                    options = branches,
                                    loading = referencesLoading,
                                    emptyLabel = "No branches found",
                                    onSelected = { selectedBranch = it }
                                )
                                "rm" -> SupportReferenceDropdown(
                                    label = "Region",
                                    selected = selectedRegion,
                                    options = regions,
                                    loading = referencesLoading,
                                    emptyLabel = "No regions found",
                                    onSelected = { selectedRegion = it }
                                )
                                else -> SupportScopeInfo("This role is not tied to a single branch or region.")
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = temporaryPin,
                                onValueChange = { temporaryPin = it.filter(Char::isDigit).take(6) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Temporary PIN") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = supportReason,
                                onValueChange = { supportReason = it },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                                label = { Text("Support reason") },
                                minLines = 3,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitUser() }),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        SupportCreateTab.Region -> {
                            SupportScopeInfo("Create a region before assigning Regional Managers or adding branches under that area.")
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regionName,
                                onValueChange = { regionName = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Region name") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regionCode,
                                onValueChange = { regionCode = it.uppercase(Locale.ROOT).take(30) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Region code") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitRegion() }),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        SupportCreateTab.Branch -> {
                            SupportScopeInfo("Create a branch under an active region before assigning Field Officers or Branch Managers.")
                            Spacer(modifier = Modifier.height(10.dp))
                            SupportReferenceDropdown(
                                label = "Region",
                                selected = branchRegion,
                                options = regions,
                                loading = referencesLoading,
                                emptyLabel = "No regions found",
                                onSelected = { branchRegion = it }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = branchName,
                                onValueChange = { branchName = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Branch name") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = branchCode,
                                onValueChange = { branchCode = it.uppercase(Locale.ROOT).take(30) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Branch code") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitBranch() }),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(120.dp))
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !loading) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                when (selectedTab) {
                                    SupportCreateTab.User -> submitUser()
                                    SupportCreateTab.Region -> submitRegion()
                                    SupportCreateTab.Branch -> submitBranch()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !loading
                        ) {
                            Text(if (loading) "Creating..." else submitLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SysAdminDeviceRow(
    device: SysAdminDeviceUi,
    enabled: Boolean,
    onAction: (SupportDeviceActionType) -> Unit
) {
    val tone = if (device.isDisabled) SupportTone.Error else SupportTone.Success
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(supportToneColor(tone).copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (device.isDisabled) Icons.Default.Block else Icons.Default.Devices,
                        contentDescription = null,
                        tint = supportToneColor(tone),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.deviceName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = device.ownerLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AssistChip(
                    onClick = {},
                    label = { Text(device.status) },
                    leadingIcon = { Icon(if (device.isDisabled) Icons.Default.Block else Icons.Default.CheckCircle, null, modifier = Modifier.size(14.dp)) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = device.deviceSubtitle(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Last seen: ${supportDateLabel(device.lastSeenAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (device.isDisabled) {
                    OutlinedButton(onClick = { onAction(SupportDeviceActionType.Reactivate) }, enabled = enabled) {
                        Text("Reactivate")
                    }
                } else {
                    OutlinedButton(onClick = { onAction(SupportDeviceActionType.Disable) }, enabled = enabled) {
                        Text("Disable")
                    }
                }
                OutlinedButton(onClick = { onAction(SupportDeviceActionType.RemoteWipe) }, enabled = enabled) {
                    Icon(Icons.Default.Logout, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remote wipe", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { onAction(SupportDeviceActionType.Remove) }, enabled = enabled) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SysAdminAuditRow(audit: SysAdminAuditUi) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(supportAuditToneColor(audit.event).copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FactCheck,
                        contentDescription = null,
                        tint = supportAuditToneColor(audit.event),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audit.eventLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = audit.actorLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = supportDateLabel(audit.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = audit.targetLabel(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = audit.scopeLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.54f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            audit.supportReason?.takeIf { it.isNotBlank() }?.let { reason ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = reason,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            audit.details?.takeIf { it.isNotBlank() }?.let { details ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.50f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


@Composable
private fun DeviceSupportReasonDialog(
    action: SupportDeviceActionRequestUi,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var validation by remember { mutableStateOf<String?>(null) }
    val actionLabel = when (action.type) {
        SupportDeviceActionType.Disable -> "Disable device"
        SupportDeviceActionType.Reactivate -> "Reactivate device"
        SupportDeviceActionType.RemoteWipe -> "Queue remote wipe"
        SupportDeviceActionType.Remove -> "Remove device"
    }
    val helpText = when (action.type) {
        SupportDeviceActionType.Disable -> "The selected phone will be blocked from login and token refresh."
        SupportDeviceActionType.Reactivate -> "The selected phone will be allowed to sign in again after verification."
        SupportDeviceActionType.RemoteWipe -> "The server will queue a command for the app to clear local data and log out."
        SupportDeviceActionType.Remove -> "The device record will be deleted and linked refresh tokens revoked."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(actionLabel) },
        text = {
            Column {
                Text(action.device.deviceName, fontWeight = FontWeight.Bold)
                Text(action.device.ownerLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Text(helpText, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Support reason") },
                    minLines = 3,
                    shape = RoundedCornerShape(16.dp)
                )
                validation?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                validation = if (reason.trim().length < 10) "Support reason must be at least 10 characters." else null
                if (validation == null) onSubmit(reason.trim())
            }) {
                Text(actionLabel, color = if (action.type == SupportDeviceActionType.Reactivate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


@Composable
private fun SupportReferenceDropdown(
    label: String,
    selected: SupportReferenceOption?,
    options: List<SupportReferenceOption>,
    loading: Boolean,
    emptyLabel: String,
    onSelected: (SupportReferenceOption) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = !loading
        ) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    selected?.name ?: if (loading) "Loading..." else "Select $label",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("⌄", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        ) {
            if (options.isEmpty()) {
                DropdownMenuItem(text = { Text(emptyLabel) }, onClick = { expanded = false })
            } else {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(option.name, fontWeight = FontWeight.Medium)
                                option.subtitle?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        onClick = {
                            onSelected(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportScopeInfo(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SupportFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
        leadingIcon = if (selected) { { Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp)) } } else null,
        shape = RoundedCornerShape(50),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconColor = MaterialTheme.colorScheme.primary,
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun SysAdminUserRow(user: SysAdminUserUi, onClick: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(
                        supportToneColor(if (user.isDisabled) SupportTone.Error else SupportTone.Primary).copy(alpha = 0.13f),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (user.isDisabled) Icons.Default.Block else Icons.Default.Group,
                    null,
                    tint = supportToneColor(if (user.isDisabled) SupportTone.Error else SupportTone.Primary),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(user.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${user.roleLabel()} · ${user.scopeLabel()} · ${user.status}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (user.mustChangePin) {
                AssistChip(onClick = {}, label = { Text("PIN") }, leadingIcon = { Icon(Icons.Default.LockReset, null, modifier = Modifier.size(14.dp)) })
            } else if (user.isDisabled) {
                AssistChip(onClick = {}, label = { Text("Disabled") }, leadingIcon = { Icon(Icons.Default.Block, null, modifier = Modifier.size(14.dp)) })
            }
        }
    }
}

@Composable
private fun SysAdminUserFactRow(label: String, value: String, tone: SupportTone) {
    SupportStatusCard(
        icon = when (tone) {
            SupportTone.Success -> Icons.Default.CheckCircle
            SupportTone.Warning -> Icons.Default.LockReset
            SupportTone.Error -> Icons.Default.Block
            SupportTone.Tertiary -> Icons.Default.Devices
            SupportTone.Primary -> Icons.Default.AdminPanelSettings
        },
        title = label,
        subtitle = value,
        tone = tone,
        trailing = null
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun SupportEmptyState(icon: ImageVector, title: String, subtitle: String) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.70f))
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
        }
    }
}

@Composable
private fun ResetPinDialog(user: SysAdminUserUi, onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Reset PIN") },
        text = {
            Column {
                Text("${user.name} will be required to change this PIN on next login.", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(6) },
                    label = { Text("6-digit temporary PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Support reason") }, minLines = 2)
                validation?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                validation = when {
                    pin.length != 6 -> "Temporary PIN must be 6 digits."
                    reason.trim().length < 10 -> "Support reason is required."
                    else -> null
                }
                if (validation == null) onSubmit(pin, reason.trim())
            }) { Text("Reset PIN") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ForceLogoutDialog(user: SysAdminUserUi, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Force logout ${user.name}?") },
        text = {
            Column {
                Text("This revokes refresh tokens and deletes access tokens for this user.", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Support reason") }, minLines = 3)
                validation?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                validation = if (reason.trim().length < 10) "Support reason is required." else null
                if (validation == null) onSubmit(reason.trim())
            }) { Text("Force logout", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun supportReferenceOptionsFromPayload(payload: JsonElement?): List<SupportReferenceOption> {
    return dataItems(payload).mapNotNull { item ->
        val id = firstIntValue(item, "id", "branch_id", "region_id") ?: return@mapNotNull null
        val name = firstStringValue(item, "name", "branch_name", "region_name", "title") ?: "Option #$id"
        val subtitle = firstStringValue(item, "code", "description")
        SupportReferenceOption(id = id, name = name, subtitle = subtitle)
    }
}

private fun supportDevicesFromPayload(payload: JsonElement?): List<SysAdminDeviceUi> {
    return dataItems(payload).mapNotNull { item ->
        val id = firstIntValue(item, "id", "user_device_id") ?: return@mapNotNull null
        val user = item.asObjectOrNull()?.get("user")
        SysAdminDeviceUi(
            id = id,
            userId = firstIntValue(item, "user_id") ?: firstIntValue(user, "id"),
            userName = nestedString(item, "user", "name") ?: firstStringValue(item, "user_name", "owner_name") ?: "Unknown user",
            userPhone = nestedString(item, "user", "phone") ?: firstStringValue(item, "user_phone", "phone"),
            userRole = nestedString(item, "user", "role") ?: firstStringValue(item, "user_role", "role"),
            deviceId = firstStringValue(item, "device_id", "uuid") ?: "",
            deviceName = firstStringValue(item, "device_name", "name") ?: "Device #$id",
            platform = firstStringValue(item, "platform") ?: "android",
            appVersion = firstStringValue(item, "app_version"),
            osVersion = firstStringValue(item, "os_version"),
            status = firstStringValue(item, "status", "device_status") ?: "active",
            lastSeenAt = firstStringValue(item, "last_seen_at", "lastSeenAt", "updated_at")
        )
    }
}

private fun supportAuditsFromPayload(payload: JsonElement?): List<SysAdminAuditUi> {
    return dataItems(payload).mapNotNull { item ->
        val id = firstIntValue(item, "id", "audit_log_id") ?: return@mapNotNull null
        val actor = item.asObjectOrNull()?.get("actor")
        val branch = item.asObjectOrNull()?.get("branch")
        val region = item.asObjectOrNull()?.get("region")
        val event = firstStringValue(item, "event", "action", "activity") ?: "audit.event"
        SysAdminAuditUi(
            id = id,
            event = event,
            actorName = nestedString(item, "actor", "name") ?: firstStringValue(item, "actor_name", "actor") ?: "System",
            actorPhone = nestedString(item, "actor", "phone") ?: firstStringValue(item, "actor_phone"),
            actorRole = nestedString(item, "actor", "role") ?: firstStringValue(actor, "role") ?: firstStringValue(item, "actor_role"),
            branchName = nestedString(item, "branch", "name") ?: firstStringValue(branch, "name") ?: firstStringValue(item, "branch_name"),
            regionName = nestedString(item, "region", "name") ?: firstStringValue(region, "name") ?: firstStringValue(item, "region_name"),
            auditableType = firstStringValue(item, "auditable_type", "subject_type", "target_type"),
            auditableId = firstIntValue(item, "auditable_id", "subject_id", "target_id"),
            supportReason = firstStringValue(item, "support_reason", "reason", "supportReason"),
            createdAt = firstStringValue(item, "created_at", "createdAt", "timestamp", "issued_at"),
            details = supportAuditDetails(item)
        )
    }
}

private fun supportAuditDetails(item: JsonElement): String? {
    val ip = firstStringValue(item, "ip", "ip_address", "request_ip")?.let { "IP $it" }
    val userAgent = firstStringValue(item, "user_agent")?.take(72)
    val status = firstStringValue(item, "status", "result")?.let { "Status $it" }
    val phone = firstStringValue(item, "phone", "user_phone")?.let { "Phone $it" }
    return listOfNotNull(ip, status, phone, userAgent)
        .distinct()
        .joinToString(" · ")
        .takeIf { it.isNotBlank() }
}

private fun supportEventLabel(event: String): String {
    return event
        .replace('.', ' ')
        .replace('_', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            when (word.lowercase(Locale.ROOT)) {
                "pin" -> "PIN"
                "auth" -> "Auth"
                "sys" -> "Sys"
                else -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
        }
        .ifBlank { "Audit Event" }
}

private fun supportTargetTypeLabel(value: String): String {
    return value
        .substringAfterLast("\\")
        .substringAfterLast(".")
        .replace('_', ' ')
        .ifBlank { "Record" }
}

@Composable
private fun supportAuditToneColor(event: String): Color {
    val normalized = event.lowercase(Locale.ROOT)
    return when {
        normalized.contains("reject") || normalized.contains("disable") || normalized.contains("remove") -> supportToneColor(SupportTone.Error)
        normalized.contains("reset") || normalized.contains("remote_wipe") || normalized.contains("force") -> supportToneColor(SupportTone.Warning)
        normalized.contains("create") || normalized.contains("approve") || normalized.contains("reactivate") -> supportToneColor(SupportTone.Success)
        else -> supportToneColor(SupportTone.Primary)
    }
}

private fun supportDateLabel(value: String?): String {
    if (value.isNullOrBlank()) return "Never"
    return value.replace("T", " ").replace("Z", "").take(19)
}


private fun supportUsersFromPayload(payload: JsonElement?): List<SysAdminUserUi> {
    return dataItems(payload).mapNotNull { it.toSysAdminUserUiOrNull() }
}

private fun JsonElement.toSysAdminUserUiOrNull(): SysAdminUserUi? {
    val id = firstIntValue(this, "id", "user_id") ?: return null
    val name = firstStringValue(this, "name", "full_name") ?: "User #$id"
    val phone = firstStringValue(this, "phone", "phone_number") ?: "Phone not captured"
    val role = firstStringValue(this, "role") ?: "unknown"
    val status = firstStringValue(this, "status", "account_status") ?: "active"
    return SysAdminUserUi(
        id = id,
        name = name,
        phone = phone,
        role = role,
        status = status,
        branchId = firstIntValue(this, "branch_id"),
        regionId = firstIntValue(this, "region_id"),
        branchName = nestedString(this, "branch", "name") ?: firstStringValue(this, "branch_name"),
        regionName = nestedString(this, "region", "name") ?: firstStringValue(this, "region_name"),
        mustChangePin = firstBooleanValue(this, "must_change_pin", "mustChangePin") ?: false,
        activeDevices = firstIntValue(this, "active_devices", "active_device_count", "devices_count")
    )
}

private fun User.toSysAdminUserUi(): SysAdminUserUi {
    return SysAdminUserUi(
        id = id,
        name = name,
        phone = phone,
        role = role,
        status = status,
        branchId = branchId,
        regionId = regionId,
        mustChangePin = mustChangePin
    )
}

private fun firstBooleanValue(payload: JsonElement?, vararg keys: String): Boolean? {
    return valuesByKey(payload, keys.toSet()).firstNotNullOfOrNull { element ->
        runCatching {
            when {
                element.isJsonPrimitive && element.asJsonPrimitive.isBoolean -> element.asBoolean
                element.isJsonPrimitive && element.asJsonPrimitive.isString -> element.asString.toBooleanStrictOrNull()
                else -> null
            }
        }.getOrNull()
    }
}

private fun nestedString(payload: JsonElement?, objectKey: String, childKey: String): String? {
    val obj = payload?.asObjectOrNull() ?: return null
    val nested = obj.get(objectKey)?.asObjectOrNull() ?: return null
    return runCatching { nested.get(childKey)?.asString?.takeIf { it.isNotBlank() } }.getOrNull()
}

private fun <T> apiErrorMessage(prefix: String, response: Response<T>): String {
    val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
    if (raw.isBlank()) return "$prefix. HTTP ${response.code()}."
    val details = runCatching {
        val root = JsonParser.parseString(raw).asJsonObject
        val message = root.get("message")?.asString
        val errors = root.get("errors")?.asJsonObject?.entrySet()?.joinToString("; ") { (key, value) ->
            val text = if (value.isJsonArray) value.asJsonArray.joinToString { it.asString } else value.toString()
            "$key: $text"
        }
        listOfNotNull(message, errors).joinToString(" — ").takeIf { it.isNotBlank() }
    }.getOrNull()
    return "$prefix. HTTP ${response.code()}${details?.let { ": $it" } ?: ": $raw"}"
}

@Composable
private fun RoleChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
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
private fun PinResetTicketWorkDialog(
    ticket: SupportTicketUi,
    loading: Boolean,
    onDismiss: () -> Unit,
    onResolve: (String?, String) -> Unit,
    onReject: (String) -> Unit
) {
    var temporaryPin by remember(ticket.id) { mutableStateOf("") }
    var reason by remember(ticket.id) { mutableStateOf("") }
    var validation by remember(ticket.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Work pending ticket") },
        text = {
            Column {
                Text(ticket.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    ticket.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = temporaryPin,
                    onValueChange = { value -> temporaryPin = value.filter(Char::isDigit).take(8) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Temporary PIN (optional)") },
                    placeholder = { Text("Leave blank to auto-generate") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        validation = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Support reason") },
                    placeholder = { Text("Explain verification and action taken") },
                    minLines = 3
                )
                validation?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading,
                onClick = {
                    val cleanReason = reason.trim()
                    val cleanPin = temporaryPin.trim().takeIf { it.isNotBlank() }
                    validation = when {
                        cleanReason.length < 10 -> "Support reason must be at least 10 characters."
                        cleanPin != null && cleanPin.length !in 4..8 -> "Temporary PIN must be 4 to 8 digits."
                        else -> null
                    }
                    if (validation == null) onResolve(cleanPin, cleanReason)
                }
            ) {
                Text(if (loading) "Working..." else "Resolve")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !loading,
                    onClick = {
                        val cleanReason = reason.trim()
                        validation = if (cleanReason.length < 10) {
                            "Support reason must be at least 10 characters."
                        } else {
                            null
                        }
                        if (validation == null) onReject(cleanReason)
                    }
                ) {
                    Text("Reject")
                }
                TextButton(enabled = !loading, onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun SupportDashboardSkeleton() {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            SkeletonBox(modifier = Modifier.size(36.dp), shape = RoundedCornerShape(10.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SkeletonBox(modifier = Modifier.fillMaxWidth(0.65f).height(14.dp), shape = RoundedCornerShape(7.dp))
                Spacer(modifier = Modifier.height(8.dp))
                SkeletonBox(modifier = Modifier.fillMaxWidth(0.90f).height(12.dp), shape = RoundedCornerShape(6.dp))
            }
        }
    }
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
private fun SupportUsersSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(7) {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SkeletonBox(modifier = Modifier.size(42.dp), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SkeletonBox(modifier = Modifier.fillMaxWidth(0.52f).height(14.dp), shape = RoundedCornerShape(7.dp))
                        Spacer(modifier = Modifier.height(7.dp))
                        SkeletonBox(modifier = Modifier.fillMaxWidth(0.78f).height(12.dp), shape = RoundedCornerShape(6.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    SkeletonBox(modifier = Modifier.width(54.dp).height(28.dp), shape = RoundedCornerShape(14.dp))
                }
            }
        }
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
                text = "No pending support tickets found.",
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
        SupportTone.Success -> MaterialTheme.colorScheme.primary
        SupportTone.Warning -> MaterialTheme.colorScheme.secondary
        SupportTone.Error -> MaterialTheme.colorScheme.error
        SupportTone.Tertiary -> MaterialTheme.colorScheme.tertiary
    }
}

@Composable
private fun supportTypeColor(type: SupportTicketType): Color {
    return when (type) {
        SupportTicketType.ResetPin -> MaterialTheme.colorScheme.tertiary
        SupportTicketType.DisableDevice -> MaterialTheme.colorScheme.secondary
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


private fun supportTicketsFromPinResetPayload(payload: JsonElement?): List<SupportTicketUi> {
    return dataItems(payload).mapNotNull { item ->
        val id = firstIntValue(item, "id", "pin_reset_request_id") ?: return@mapNotNull null
        val userName = nestedString(item, "user", "name") ?: firstStringValue(item, "user_name", "name")
        val phone = firstStringValue(item, "phone") ?: nestedString(item, "user", "phone")
        val deviceName = firstStringValue(item, "device_name")
            ?: nestedString(item, "user_device", "device_name")
            ?: nestedString(item, "userDevice", "device_name")
        val matchStatus = firstStringValue(item, "device_match_status")?.replace('_', ' ')
        val createdAt = firstStringValue(item, "created_at", "createdAt")

        val subject = userName ?: phone ?: "Ticket #$id"
        val detail = listOfNotNull(
            phone?.let { "Phone $it" },
            deviceName,
            matchStatus,
            createdAt?.let { supportDateLabel(it) }
        ).joinToString(" · ").ifBlank { "PIN recovery requires support review." }

        SupportTicketUi(
            id = id,
            title = "Reset PIN — $subject",
            subtitle = detail,
            type = SupportTicketType.ResetPin
        )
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
