package com.marcolminc.creditopsv2

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.marcolminc.creditopsv2.ui.theme.NeumorphTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat

enum class Screen {
    Splash, Login, ResetPassword, ForceChangePin,
    Dashboard, Customers, CustomerOnboarding, CustomerDetails, Loans, Collections, Reports, Profile, Notifications,
    BranchDashboard, BranchApprovals, BranchCash, BranchReports,
    SysAdminDashboard, SysAdminUsers, SysAdminUserDetail, SysAdminCreateUser, SysAdminDevices, SysAdminAudits,
    Feedback, Complaints, PrivacyPolicy, Contacts, Help, Landing
}

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationOpenRequest.accept(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationTray.createChannels(this)
        NotificationOpenRequest.accept(intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val sessionManager = remember { SessionManager(context) }
            val notificationRepository = remember { NotificationRepository.get(context) }
            val unreadNotificationCount by notificationRepository.unreadCount.collectAsState()
            val requestedNotificationId by NotificationOpenRequest.notificationId.collectAsState()

            var isDarkTheme by rememberSaveable { mutableStateOf(false) }
            var currentScreen by rememberSaveable { mutableStateOf(Screen.Splash) }
            var lastMainScreen by rememberSaveable { mutableStateOf(Screen.Dashboard) }
            var loggedInUser by remember { mutableStateOf(sessionManager.getUser()) }
            val notificationPermissionScope = rememberCoroutineScope()
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                val user = loggedInUser
                if (granted && user != null) {
                    notificationPermissionScope.launch {
                        notificationRepository.insert(
                            userId = user.id,
                            eventKey = "notifications_enabled_v1",
                            title = "Notifications enabled",
                            message = "CreditOps can now show loan decisions and collection reminders in the notification tray.",
                            category = "success",
                            destination = NOTIFICATION_DESTINATION_HOME,
                            source = "local",
                            showTray = true
                        )
                    }
                }
            }
            var selectedCustomer by remember { mutableStateOf<CustomerItemData?>(null) }
            var loanApplicationCustomer by remember { mutableStateOf<CustomerItemData?>(null) }
            var selectedDueCustomer by remember { mutableStateOf<DueCustomerDto?>(null) }
            var fieldOfficerCollectionsSearchVisible by remember { mutableStateOf(false) }
            var fieldOfficerLoans by remember { mutableStateOf<List<LoanDto>>(emptyList()) }
            var fieldOfficerLoansLoaded by remember { mutableStateOf(false) }
            var fieldOfficerLoansSearchVisible by remember { mutableStateOf(false) }
            var selectedOnboardingDraft by remember { mutableStateOf<CustomerOnboardingDto?>(null) }
            var selectedSysAdminUser by remember { mutableStateOf<SysAdminUserUi?>(null) }
            var sysAdminUsersRefreshKey by remember { mutableIntStateOf(0) }
            var sysAdminUsersSearchVisible by remember { mutableStateOf(false) }
            var sysAdminUsersSearchQuery by remember { mutableStateOf("") }
            var sysAdminDevicesSearchVisible by remember { mutableStateOf(false) }
            var sysAdminDevicesSearchQuery by remember { mutableStateOf("") }
            var sysAdminAuditsSearchVisible by remember { mutableStateOf(false) }
            var sysAdminAuditsSearchQuery by remember { mutableStateOf("") }
            val globalCustomers = remember { mutableStateListOf<CustomerItemData>() }
            var dashboardLoaded by remember { mutableStateOf(false) }
            var customersRefreshKey by remember { mutableIntStateOf(0) }
            var globalNetworkRetryKey by remember { mutableIntStateOf(0) }
            var showConnectionLostOverlay by remember { mutableStateOf(false) }
            var recoveryReminderDismissedThisSession by remember { mutableStateOf(false) }
            var notificationsMarkAllRequestKey by remember { mutableIntStateOf(0) }
            var showNotificationPermissionPrompt by remember { mutableStateOf(false) }

            LaunchedEffect(loggedInUser?.id) {
                recoveryReminderDismissedThisSession = false
            }
            LaunchedEffect(loggedInUser?.id) {
                val user = loggedInUser
                if (user == null) {
                    showNotificationPermissionPrompt = false
                    return@LaunchedEffect
                }
                notificationRepository.refresh(user.id)
                NotificationWorkScheduler.schedule(context)
                NotificationWorkScheduler.syncNow(context)
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED &&
                    !NotificationPromptPreferences.wasPrompted(context)
                ) {
                    delay(900)
                    showNotificationPermissionPrompt = true
                }
            }

            LaunchedEffect(loggedInUser?.id, requestedNotificationId, currentScreen) {
                val user = loggedInUser
                val notificationId = requestedNotificationId
                if (user != null && notificationId != null && currentScreen != Screen.Splash) {
                    notificationRepository.markRead(notificationId, user.id)
                    currentScreen = Screen.Notifications
                    NotificationOpenRequest.consume()
                }
            }
            var connectionRetryInProgress by remember { mutableStateOf(false) }
            val connectionRetryScope = rememberCoroutineScope()

            val isSubScreen = currentScreen in listOf(
                Screen.Feedback,
                Screen.Complaints,
                Screen.PrivacyPolicy,
                Screen.Contacts,
                Screen.Help,
                Screen.ResetPassword,
                Screen.CustomerDetails,
                Screen.CustomerOnboarding,
                Screen.SysAdminUserDetail,
                Screen.Notifications
            )

            val isMainScreen = currentScreen in listOf(
                Screen.Dashboard,
                Screen.Customers,
                Screen.Loans,
                Screen.Collections,
                Screen.Reports,
                Screen.Profile,
                Screen.BranchDashboard,
                Screen.BranchApprovals,
                Screen.BranchCash,
                Screen.BranchReports,
                Screen.SysAdminDashboard,
                Screen.SysAdminUsers,
                Screen.SysAdminDevices,
                Screen.SysAdminAudits
            )

            LaunchedEffect(currentScreen) {
                if (isMainScreen) {
                    lastMainScreen = currentScreen
                }
                if (currentScreen != Screen.Loans) {
                    fieldOfficerLoansSearchVisible = false
                }
                if (currentScreen != Screen.Collections) {
                    fieldOfficerCollectionsSearchVisible = false
                }
            }


            val refreshCurrentSurface: () -> Unit = {
                globalNetworkRetryKey++
                dashboardLoaded = false
                customersRefreshKey++
                sysAdminUsersRefreshKey++
            }

            val checkConnectionNow: () -> Unit = {
                if (!connectionRetryInProgress) {
                    connectionRetryInProgress = true
                    refreshCurrentSurface()
                    connectionRetryScope.launch {
                        if (NetworkClient.isServerReachable()) {
                            showConnectionLostOverlay = false
                        }
                        connectionRetryInProgress = false
                    }
                }
            }

            LaunchedEffect(Unit) {
                NetworkConnectionMonitor.connectionLostEvents.collect {
                    if (currentScreen != Screen.Splash) {
                        showConnectionLostOverlay = true
                    }
                }
            }

            LaunchedEffect(Unit) {
                NetworkConnectionMonitor.connectionRestoredEvents.collect {
                    showConnectionLostOverlay = false
                    connectionRetryInProgress = false
                    refreshCurrentSurface()
                }
            }

            LaunchedEffect(showConnectionLostOverlay) {
                while (showConnectionLostOverlay) {
                    delay(4000)
                    checkConnectionNow()
                }
            }

            LaunchedEffect(loggedInUser?.id) {
                if (loggedInUser == null) return@LaunchedEffect

                while (loggedInUser != null) {
                    val wiped = DeviceCommandHandler.checkPendingCommands(context)
                    if (wiped) {
                        loggedInUser = null
                        currentScreen = Screen.Login
                        showConnectionLostOverlay = false
                        Toast.makeText(
                            context,
                            "This device was remotely wiped. Sign in again to continue.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@LaunchedEffect
                    }
                    delay(60_000)
                }
            }
            val logoutAction = {
                fieldOfficerLoans = emptyList()
                fieldOfficerLoansLoaded = false
                fieldOfficerLoansSearchVisible = false
                fieldOfficerCollectionsSearchVisible = false
                selectedDueCustomer = null
                NotificationWorkScheduler.cancel(context)
                loggedInUser = null
                currentScreen = Screen.Login
            }

            val toggleThemeAction = { isDarkTheme = !isDarkTheme }

            DisposableEffect(currentScreen) {
                val softInputMode = if (currentScreen in listOf(
                        Screen.SysAdminUsers,
                        Screen.SysAdminDevices,
                        Screen.SysAdminAudits
                    )
                ) {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                } else {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                window.setSoftInputMode(softInputMode)
                onDispose { }
            }

            val homeScreenForUser: (User) -> Screen = { user ->
                when (user.role) {
                    "sys_admin" -> Screen.SysAdminDashboard
                    "bm" -> Screen.BranchDashboard
                    else -> Screen.Dashboard
                }
            }

            val navigateToAction: (Screen) -> Unit = { screen -> currentScreen = screen }

            NeumorphTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(
                                    when {
                                        showConnectionLostOverlay -> 8.dp
                                        BluetoothReceiptTransferLauncher.visible -> 4.dp
                                        else -> 0.dp
                                    }
                                )
                        ) {
                        if (currentScreen == Screen.Splash) {
                            SplashScreen(onFinish = {
                                currentScreen = if (loggedInUser != null) {
                                    homeScreenForUser(loggedInUser!!)
                                } else {
                                    Screen.Login
                                }
                            })
                        } else if (currentScreen == Screen.Login || (currentScreen == Screen.ResetPassword && loggedInUser == null)) {
                            if (currentScreen == Screen.Login) {
                                LoginScreen(
                                    onLoginSuccess = { auth ->
                                        val user = auth.user
                                        loggedInUser = user
                                        currentScreen = if (auth.requiresPinChange()) {
                                            Screen.ForceChangePin
                                        } else {
                                            homeScreenForUser(user)
                                        }
                                    },
                                    onForgotPassword = { currentScreen = Screen.ResetPassword }
                                )
                            } else {
                                ResetPasswordScreen(onBack = { currentScreen = Screen.Login })
                            }
                        } else if (currentScreen == Screen.ForceChangePin && loggedInUser != null) {
                            ForceChangePinScreen(
                                user = loggedInUser!!,
                                onPinChanged = { updatedUser ->
                                    loggedInUser = updatedUser
                                    currentScreen = homeScreenForUser(updatedUser)
                                },
                                onLogout = logoutAction
                            )
                        } else {
                            // Global Scaffold for logged-in users
                            Scaffold(
                                topBar = {
                                    val title = when (currentScreen) {
                                        Screen.Dashboard -> "CreditOps"
                                        Screen.BranchDashboard -> loggedInUser?.branchName?.takeIf { it.isNotBlank() }
                                            ?: loggedInUser?.branchCode?.takeIf { it.isNotBlank() }
                                            ?: "Branch"
                                        Screen.BranchApprovals -> "Approvals"
                                        Screen.BranchCash -> "Cash"
                                        Screen.BranchReports -> "Reports"
                                        Screen.SysAdminDashboard -> "Support Console"
                                        Screen.SysAdminUsers -> "Users"
                                        Screen.SysAdminUserDetail -> "User Details"
                                        Screen.SysAdminCreateUser -> "Create Support User"
                                        Screen.SysAdminDevices -> "Devices"
                                        Screen.SysAdminAudits -> "Audits"
                                        Screen.Customers -> "Customers"
                                        Screen.CustomerDetails -> selectedCustomer?.name
                                            ?: "Customer Details"

                                        Screen.CustomerOnboarding -> "New Customer Onboarding"
                                        Screen.Loans -> "Loan Portfolio"
                                        Screen.Collections -> "Installment Collections"
                                        Screen.Reports -> "Performance Reports"
                                        Screen.Profile -> "Staff Profile"
                                        Screen.Notifications -> "Notifications"
                                        Screen.Help -> "Help Center"
                                        Screen.Feedback -> "App Feedback"
                                        Screen.Complaints -> "Technical Support"
                                        Screen.PrivacyPolicy -> "Legal Compliance"
                                        Screen.Contacts -> "Contact Support"
                                        Screen.ResetPassword -> "Security Settings"
                                        else -> "CreditOps"
                                    }

                                    val backAction = if (isSubScreen) {
                                        { currentScreen = lastMainScreen }
                                    } else null

                                    EnterpriseTopBar(
                                        title = title,
                                        onBack = backAction,
                                        onLogout = logoutAction,
                                        onToggleTheme = toggleThemeAction,
                                        onNavigateTo = navigateToAction,
                                        notificationCount = unreadNotificationCount,
                                        onNotifications = { currentScreen = Screen.Notifications },
                                        showActions = currentScreen !in listOf(
                                            Screen.Loans,
                                            Screen.Collections,
                                            Screen.SysAdminUsers,
                                            Screen.SysAdminDevices,
                                            Screen.SysAdminAudits,
                                            Screen.Notifications
                                        ),
                                        customActions = {
                                            when (currentScreen) {
                                                Screen.Loans -> {
                                                    IconButton(onClick = {
                                                        fieldOfficerLoansSearchVisible = !fieldOfficerLoansSearchVisible
                                                    }) {
                                                        Icon(
                                                            imageVector = if (fieldOfficerLoansSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                            contentDescription = if (fieldOfficerLoansSearchVisible) "Close loan search" else "Search loans",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                Screen.Collections -> {
                                                    Row {
                                                        IconButton(onClick = {
                                                            BluetoothReceiptTransferLauncher.openReceive()
                                                        }) {
                                                            Icon(
                                                                imageVector = Icons.Default.Bluetooth,
                                                                contentDescription = "Receive receipt by Bluetooth",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                        IconButton(onClick = {
                                                            fieldOfficerCollectionsSearchVisible = !fieldOfficerCollectionsSearchVisible
                                                        }) {
                                                            Icon(
                                                                imageVector = if (fieldOfficerCollectionsSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                                contentDescription = if (fieldOfficerCollectionsSearchVisible) "Close collection search" else "Search collections",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }

                                                Screen.SysAdminUsers -> {
                                                    IconButton(onClick = {
                                                        sysAdminUsersSearchVisible =
                                                            !sysAdminUsersSearchVisible
                                                        if (!sysAdminUsersSearchVisible) sysAdminUsersSearchQuery =
                                                            ""
                                                    }) {
                                                        Icon(
                                                            imageVector = if (sysAdminUsersSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                            contentDescription = if (sysAdminUsersSearchVisible) "Close search" else "Search users",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                Screen.SysAdminDevices -> {
                                                    IconButton(onClick = {
                                                        sysAdminDevicesSearchVisible =
                                                            !sysAdminDevicesSearchVisible
                                                        if (!sysAdminDevicesSearchVisible) sysAdminDevicesSearchQuery =
                                                            ""
                                                    }) {
                                                        Icon(
                                                            imageVector = if (sysAdminDevicesSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                            contentDescription = if (sysAdminDevicesSearchVisible) "Close search" else "Search devices",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                Screen.SysAdminAudits -> {
                                                    IconButton(onClick = {
                                                        sysAdminAuditsSearchVisible =
                                                            !sysAdminAuditsSearchVisible
                                                        if (!sysAdminAuditsSearchVisible) sysAdminAuditsSearchQuery =
                                                            ""
                                                    }) {
                                                        Icon(
                                                            imageVector = if (sysAdminAuditsSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                            contentDescription = if (sysAdminAuditsSearchVisible) "Close search" else "Search audits",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                Screen.Notifications -> {
                                                    IconButton(onClick = { notificationsMarkAllRequestKey++ }) {
                                                        Icon(
                                                            imageVector = Icons.Default.DoneAll,
                                                            contentDescription = "Mark all notifications read",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                else -> Unit
                                            }
                                        }
                                    )
                                },
                                bottomBar = {
                                    GlobalBottomBar(
                                        currentScreen = currentScreen,
                                        userRole = loggedInUser?.role,
                                        onNavigate = navigateToAction
                                    )
                                },
                                containerColor = MaterialTheme.colorScheme.background
                            ) { padding ->
                                Box(modifier = Modifier.padding(padding)) {
                                    when (currentScreen) {
                                        Screen.Dashboard -> {
                                            FieldOfficerDashboard(
                                                user = loggedInUser!!,
                                                onLogout = logoutAction,
                                                onToggleTheme = toggleThemeAction,
                                                onNavigateTo = navigateToAction,
                                                isInitiallyLoaded = dashboardLoaded,
                                                onLoaded = { dashboardLoaded = true },
                                                externalRefreshKey = globalNetworkRetryKey,
                                                onCollectCustomer = { customer ->
                                                    selectedDueCustomer = customer
                                                    currentScreen = Screen.Collections
                                                }
                                            )
                                        }

                                        Screen.Landing -> LandingScreen(user = loggedInUser!!)
                                        Screen.BranchDashboard -> BranchManagerDashboard(user = loggedInUser!!, onNavigateTo = navigateToAction)
                                        Screen.BranchApprovals -> BranchManagerApprovalsPlaceholder()
                                        Screen.BranchCash -> BranchManagerCashPlaceholder()
                                        Screen.BranchReports -> BranchManagerReportsPlaceholder()
                                        Screen.SysAdminDashboard -> SysAdminSupportDashboard(
                                            user = loggedInUser!!,
                                            onNavigateTo = navigateToAction,
                                            refreshKey = globalNetworkRetryKey
                                        )

                                        Screen.SysAdminUsers -> SysAdminUsersScreen(
                                            refreshKey = sysAdminUsersRefreshKey,
                                            searchVisible = sysAdminUsersSearchVisible,
                                            searchQuery = sysAdminUsersSearchQuery,
                                            onSearchQueryChange = { sysAdminUsersSearchQuery = it },
                                            onUserCreated = { user ->
                                                selectedSysAdminUser = user
                                                sysAdminUsersRefreshKey++
                                            },
                                            onUserClick = { user ->
                                                selectedSysAdminUser = user
                                                currentScreen = Screen.SysAdminUserDetail
                                            }
                                        )

                                        Screen.SysAdminUserDetail -> SysAdminUserDetailScreen(
                                            initialUser = selectedSysAdminUser,
                                            onBack = { currentScreen = Screen.SysAdminUsers },
                                            onChanged = { sysAdminUsersRefreshKey++ }
                                        )

                                        Screen.SysAdminCreateUser -> SysAdminCreateUserScreen(
                                            onBack = { currentScreen = Screen.SysAdminUsers },
                                            onCreated = { user ->
                                                selectedSysAdminUser = user
                                                sysAdminUsersRefreshKey++
                                                currentScreen = Screen.SysAdminUserDetail
                                            }
                                        )

                                        Screen.SysAdminDevices -> SysAdminDevicesScreen(
                                            refreshKey = globalNetworkRetryKey,
                                            searchVisible = sysAdminDevicesSearchVisible,
                                            searchQuery = sysAdminDevicesSearchQuery,
                                            onSearchQueryChange = {
                                                sysAdminDevicesSearchQuery = it
                                            }
                                        )

                                        Screen.SysAdminAudits -> SysAdminAuditsScreen(
                                            refreshKey = globalNetworkRetryKey,
                                            searchVisible = sysAdminAuditsSearchVisible,
                                            searchQuery = sysAdminAuditsSearchQuery,
                                            onSearchQueryChange = { sysAdminAuditsSearchQuery = it }
                                        )

                                        Screen.Feedback -> FeedbackScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        Screen.Complaints -> ComplaintsScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        Screen.PrivacyPolicy -> PrivacyPolicyScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        Screen.Contacts -> CompanyContactsScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        Screen.Help -> HelpScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        Screen.Profile -> ProfileScreen(
                                            user = loggedInUser!!,
                                            onLogout = logoutAction,
                                            onNavigateTo = navigateToAction
                                        )

                                        Screen.Customers -> CustomersScreen(
                                            customers = globalCustomers,
                                            onCustomerClick = { customer ->
                                                selectedCustomer = customer
                                                currentScreen = Screen.CustomerDetails
                                            },
                                            highlightedCustomer = selectedCustomer,
                                            onClearHighlight = { selectedCustomer = null },
                                            onAddCustomer = {
                                                selectedOnboardingDraft = null
                                                currentScreen = Screen.CustomerOnboarding
                                            },
                                            onDraftClick = { draft ->
                                                selectedOnboardingDraft = draft
                                                currentScreen = Screen.CustomerOnboarding
                                            },
                                            refreshKey = customersRefreshKey + globalNetworkRetryKey
                                        )

                                        Screen.CustomerDetails -> {
                                            selectedCustomer?.let { customer ->
                                                CustomerDetailsScreen(
                                                    customer = customer,
                                                    onBack = { currentScreen = Screen.Customers },
                                                    onNewLoan = { selected ->
                                                        loanApplicationCustomer = selected
                                                        currentScreen = Screen.Loans
                                                    }
                                                )
                                            } ?: PlaceholderScreen("No customer selected")
                                        }

                                        Screen.CustomerOnboarding -> {
                                            CustomerOnboardingScreen(
                                                existingDraft = selectedOnboardingDraft,
                                                onCreated = {
                                                    customersRefreshKey++
                                                    dashboardLoaded = false
                                                    selectedOnboardingDraft = null
                                                    currentScreen = Screen.Customers
                                                },
                                                onCancel = { currentScreen = Screen.Customers }
                                            )
                                        }

                                        Screen.Loans -> FieldOfficerLoansScreen(
                                            initialCustomer = loanApplicationCustomer,
                                            onInitialCustomerHandled = { loanApplicationCustomer = null },
                                            externalRefreshKey = globalNetworkRetryKey,
                                            loans = fieldOfficerLoans,
                                            onLoansChanged = { fieldOfficerLoans = it },
                                            isInitiallyLoaded = fieldOfficerLoansLoaded,
                                            onLoaded = { fieldOfficerLoansLoaded = true },
                                            searchVisible = fieldOfficerLoansSearchVisible
                                        )
                                        Screen.Collections -> FieldOfficerCollectionsScreen(
                                            initialCustomer = selectedDueCustomer,
                                            onInitialCustomerHandled = { selectedDueCustomer = null },
                                            externalRefreshKey = globalNetworkRetryKey,
                                            searchVisible = fieldOfficerCollectionsSearchVisible,
                                            onCollectionRecorded = {
                                                dashboardLoaded = false
                                                fieldOfficerLoansLoaded = false
                                            }
                                        )
                                        Screen.Notifications -> NotificationsScreen(
                                            user = loggedInUser!!,
                                            markAllRequestKey = notificationsMarkAllRequestKey,
                                            onNavigateTo = navigateToAction
                                        )
                                        Screen.Reports -> PlaceholderScreen("Reports")
                                        Screen.ResetPassword -> ResetPasswordScreen(onBack = {
                                            currentScreen = lastMainScreen
                                        })

                                        else -> {}
                                    }
                                }
                            }

                            BackHandler(enabled = isSubScreen) {
                                currentScreen = lastMainScreen
                            }
                        }

                                            }
                    val recoveryReminderUser = loggedInUser
                    val showRecoveryReminder =
                        recoveryReminderUser != null &&
                        !showConnectionLostOverlay &&
                        !recoveryReminderDismissedThisSession &&
                        !recoveryReminderUser.mustChangePin &&
                        !recoveryReminderUser.securityQuestionsSet &&
                        currentScreen !in listOf(Screen.Splash, Screen.Login, Screen.ResetPassword, Screen.ForceChangePin) &&
                        !RecoverySetupState.isCompleted(context, recoveryReminderUser.id)
                    if (showRecoveryReminder && recoveryReminderUser != null) {
                        RecoverySetupReminderDialog(
                            user = recoveryReminderUser,
                            onDismiss = { recoveryReminderDismissedThisSession = true },
                            onCompleted = { updatedUser ->
                                loggedInUser = updatedUser
                                recoveryReminderDismissedThisSession = true
                            }
                        )
                    }

                    if (
                        showNotificationPermissionPrompt &&
                        !showRecoveryReminder &&
                        loggedInUser != null &&
                        currentScreen !in listOf(Screen.Splash, Screen.Login, Screen.ForceChangePin)
                    ) {
                        AlertDialog(
                            onDismissRequest = {
                                NotificationPromptPreferences.markPrompted(context)
                                showNotificationPermissionPrompt = false
                            },
                            icon = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                            title = { Text("Enable CreditOps notifications") },
                            text = {
                                Text(
                                    "Receive loan decisions, new approval work and collection reminders in the notification tray."
                                )
                            },
                            confirmButton = {
                                Button(onClick = {
                                    NotificationPromptPreferences.markPrompted(context)
                                    showNotificationPermissionPrompt = false
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }) { Text("Enable") }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    NotificationPromptPreferences.markPrompted(context)
                                    showNotificationPermissionPrompt = false
                                }) { Text("Not now") }
                            }
                        )
                    }

                    BluetoothReceiptTransferHost()

                    if (showConnectionLostOverlay) {
                        ConnectionLostOverlay(
                            onRetry = checkConnectionNow,
                            isChecking = connectionRetryInProgress,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    }
                }
            }
        }
    }

    @Composable
    fun GlobalBottomBar(currentScreen: Screen, userRole: String?, onNavigate: (Screen) -> Unit) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            val navItems = when (userRole) {
                "sys_admin" -> listOf(
                    Triple(Screen.SysAdminDashboard, Icons.Default.Dashboard, "Dashboard"),
                    Triple(Screen.SysAdminUsers, Icons.Default.Group, "Users"),
                    Triple(Screen.SysAdminDevices, Icons.Default.Devices, "Devices"),
                    Triple(Screen.SysAdminAudits, Icons.Default.FactCheck, "Audits"),
                    Triple(Screen.Profile, Icons.Default.Person, "Profile")
                )

                "bm" -> listOf(
                    Triple(Screen.BranchDashboard, Icons.Default.Dashboard, "Home"),
                    Triple(Screen.BranchApprovals, Icons.Default.FactCheck, "Approvals"),
                    Triple(Screen.BranchCash, Icons.Default.Payments, "Cash"),
                    Triple(Screen.BranchReports, Icons.Default.Analytics, "Reports"),
                    Triple(Screen.Profile, Icons.Default.Person, "Profile")
                )

                else -> listOf(
                    Triple(Screen.Dashboard, Icons.Default.Dashboard, "Home"),
                    Triple(Screen.Customers, Icons.Default.People, "Customers"),
                    Triple(Screen.Loans, Icons.Default.AccountBalance, "Loans"),
                    Triple(Screen.Collections, Icons.Default.Payments, "Collections"),
                    Triple(Screen.Profile, Icons.Default.Person, "Profile")
                )
            }

            navItems.forEach { (screen, icon, label) ->
                val isSelected = currentScreen == screen ||
                        (userRole == "sys_admin" && currentScreen == Screen.SysAdminUserDetail && screen == Screen.SysAdminUsers)
                NavigationBarItem(
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(
                                alpha = 0.6f
                            )
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(
                                alpha = 0.6f
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    selected = isSelected,
                    onClick = { onNavigate(screen) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        indicatorColor = Color.Transparent
                    )
                )
            }
        }
    }

    @Composable
    fun PlaceholderScreen(title: String) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "$title Screen",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    @Composable
    fun LandingScreen(user: User) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LogoSection()
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "Welcome, ${user.name}",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Role: ${when (user.role) {
                "fo" -> "Field Officer"
                "bm" -> "Branch Manager"
                "rm" -> "Regional Manager"
                "ceo" -> "Chief Executive Officer"
                "auditor" -> "Auditor"
                "sys_admin" -> "System Administrator"
                else -> user.role.replace("_", " ").replaceFirstChar { it.uppercase() }
            }}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

