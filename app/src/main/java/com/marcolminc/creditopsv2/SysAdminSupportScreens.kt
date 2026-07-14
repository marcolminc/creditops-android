package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    var regionStatus by remember { mutableStateOf("active") }

    var branchName by remember { mutableStateOf("") }
    var branchCode by remember { mutableStateOf("") }
    var branchRegion by remember { mutableStateOf<SupportReferenceOption?>(null) }
    var branchPhone by remember { mutableStateOf("") }
    var branchAddress by remember { mutableStateOf("") }
    var branchLatitude by remember { mutableStateOf("") }
    var branchLongitude by remember { mutableStateOf("") }
    var branchStatus by remember { mutableStateOf("active") }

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
            regionStatus !in listOf("active", "inactive") -> "Select a valid region status."
            else -> null
        }
    }

    fun validateBranch(): String? {
        val lat = branchLatitude.trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
        val lng = branchLongitude.trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
        return when {
            branchRegion == null -> "Select the region this branch belongs to."
            branchName.trim().length < 3 -> "Enter a clear branch name."
            branchCode.trim().length < 2 -> "Enter a short branch code."
            branchLatitude.trim().isNotBlank() && lat == null -> "Latitude must be a valid number."
            branchLongitude.trim().isNotBlank() && lng == null -> "Longitude must be a valid number."
            lat != null && (lat < -90.0 || lat > 90.0) -> "Latitude must be between -90 and 90."
            lng != null && (lng < -180.0 || lng > 180.0) -> "Longitude must be between -180 and 180."
            branchStatus !in listOf("active", "inactive") -> "Select a valid branch status."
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
                        code = regionCode.trim(),
                        status = regionStatus
                    )
                )
                if (response.isSuccessful) {
                    success = "Region created. It is now available for regional managers and branches."
                    regionName = ""
                    regionCode = ""
                    regionStatus = "active"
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
        val lat = branchLatitude.trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
        val lng = branchLongitude.trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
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
                        code = branchCode.trim(),
                        phone = branchPhone.trim().takeIf { it.isNotBlank() },
                        address = branchAddress.trim().takeIf { it.isNotBlank() },
                        latitude = lat,
                        longitude = lng,
                        status = branchStatus
                    )
                )
                if (response.isSuccessful) {
                    success = "Branch created. It is now available when creating Field Officer and Branch Manager accounts."
                    branchName = ""
                    branchCode = ""
                    branchPhone = ""
                    branchAddress = ""
                    branchLatitude = ""
                    branchLongitude = ""
                    branchStatus = "active"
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
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
            tonalElevation = 3.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.99f),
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
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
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
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SupportFilterChip(label = "Active", selected = regionStatus == "active") { regionStatus = "active" }
                                SupportFilterChip(label = "Inactive", selected = regionStatus == "inactive") { regionStatus = "inactive" }
                            }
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
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = branchPhone,
                                onValueChange = { branchPhone = it.filter(Char::isDigit).take(13) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Branch phone, optional") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = branchAddress,
                                onValueChange = { branchAddress = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Address, optional") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = branchLatitude,
                                    onValueChange = { branchLatitude = it.take(16) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Latitude") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Right) }),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                OutlinedTextField(
                                    value = branchLongitude,
                                    onValueChange = { branchLongitude = it.take(16) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Longitude") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); submitBranch() }),
                                    shape = RoundedCornerShape(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SupportFilterChip(label = "Active", selected = branchStatus == "active") { branchStatus = "active" }
                                SupportFilterChip(label = "Inactive", selected = branchStatus == "inactive") { branchStatus = "inactive" }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(120.dp))
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.99f),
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
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
