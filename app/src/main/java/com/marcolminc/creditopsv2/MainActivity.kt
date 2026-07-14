package com.marcolminc.creditopsv2

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.marcolminc.creditopsv2.ui.theme.NeumorphTheme

enum class Screen {
    Splash, Login, ResetPassword, ForceChangePin,
    Dashboard, Customers, CustomerOnboarding, CustomerDetails, Loans, Reports, Profile,
    SysAdminDashboard, SysAdminUsers, SysAdminUserDetail, SysAdminCreateUser, SysAdminDevices, SysAdminAudits,
    Feedback, Complaints, PrivacyPolicy, Contacts, Help, Landing
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var isDarkTheme by remember { mutableStateOf(false) }
            var currentScreen by remember { mutableStateOf(Screen.Splash) }
            var lastMainScreen by remember { mutableStateOf(Screen.Dashboard) }
            var loggedInUser by remember { mutableStateOf<User?>(null) }
            var selectedCustomer by remember { mutableStateOf<CustomerItemData?>(null) }
            var selectedOnboardingDraft by remember { mutableStateOf<CustomerOnboardingDto?>(null) }
            var selectedSysAdminUser by remember { mutableStateOf<SysAdminUserUi?>(null) }
            var sysAdminUsersRefreshKey by remember { mutableStateOf(0) }
            var sysAdminUsersSearchVisible by remember { mutableStateOf(false) }
            var sysAdminUsersSearchQuery by remember { mutableStateOf("") }
            val globalCustomers = remember { mutableStateListOf<CustomerItemData>() }
            var dashboardLoaded by remember { mutableStateOf(false) }
            var customersRefreshKey by remember { mutableStateOf(0) }
            
            val isSubScreen = currentScreen in listOf(
                Screen.Feedback, Screen.Complaints, Screen.PrivacyPolicy, 
                Screen.Contacts, Screen.Help, Screen.ResetPassword, Screen.CustomerDetails, Screen.CustomerOnboarding,
                Screen.SysAdminUserDetail
            )
            
            val isMainScreen = currentScreen in listOf(
                Screen.Dashboard, Screen.Customers, Screen.Loans, Screen.Reports, Screen.Profile,
                Screen.SysAdminDashboard, Screen.SysAdminUsers, Screen.SysAdminDevices, Screen.SysAdminAudits
            )

            LaunchedEffect(currentScreen) {
                if (isMainScreen) {
                    lastMainScreen = currentScreen
                }
            }

            val logoutAction = { 
                loggedInUser = null
                currentScreen = Screen.Login 
            }

            val toggleThemeAction = { isDarkTheme = !isDarkTheme }

            DisposableEffect(currentScreen) {
                val softInputMode = if (currentScreen == Screen.SysAdminUsers) {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                } else {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                window.setSoftInputMode(softInputMode)
                onDispose { }
            }
            
            val homeScreenForUser: (User) -> Screen = { user ->
                when (user.role) {
                    "fo" -> Screen.Dashboard
                    "sys_admin" -> Screen.SysAdminDashboard
                    else -> Screen.Landing
                }
            }

            val navigateToAction: (Screen) -> Unit = { screen -> currentScreen = screen }

            NeumorphTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (currentScreen == Screen.Splash) {
                        SplashScreen(onFinish = { currentScreen = Screen.Login })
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
                                val title = when(currentScreen) {
                                    Screen.Dashboard -> "CreditOps"
                                    Screen.SysAdminDashboard -> "Support Console"
                                    Screen.SysAdminUsers -> "Users"
                                    Screen.SysAdminUserDetail -> "User Details"
                                    Screen.SysAdminCreateUser -> "Create Support User"
                                    Screen.SysAdminDevices -> "Devices"
                                    Screen.SysAdminAudits -> "Audits"
                                    Screen.Customers -> "Customers"
                                    Screen.CustomerDetails -> selectedCustomer?.name ?: "Customer Details"
                                    Screen.CustomerOnboarding -> "New Customer Onboarding"
                                    Screen.Loans -> "Loan Portfolio"
                                    Screen.Reports -> "Performance Reports"
                                    Screen.Profile -> "Staff Profile"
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
                                    showActions = currentScreen != Screen.SysAdminUsers,
                                    customActions = {
                                        if (currentScreen == Screen.SysAdminUsers) {
                                            IconButton(onClick = {
                                                sysAdminUsersSearchVisible = !sysAdminUsersSearchVisible
                                                if (!sysAdminUsersSearchVisible) sysAdminUsersSearchQuery = ""
                                            }) {
                                                Icon(
                                                    imageVector = if (sysAdminUsersSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                                    contentDescription = if (sysAdminUsersSearchVisible) "Close search" else "Search users",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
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
                                            onLoaded = { dashboardLoaded = true }
                                        )
                                    }
                                    Screen.Landing -> LandingScreen(user = loggedInUser!!)
                                    Screen.SysAdminDashboard -> SysAdminSupportDashboard(
                                        user = loggedInUser!!,
                                        onNavigateTo = navigateToAction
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
                                    Screen.SysAdminDevices -> SysAdminComingSoonScreen(
                                        title = "Devices",
                                        subtitle = "Review registered devices, stale devices, and disable lost or compromised phones.",
                                        icon = Icons.Default.Devices
                                    )
                                    Screen.SysAdminAudits -> SysAdminComingSoonScreen(
                                        title = "Audits",
                                        subtitle = "Review sys_admin support events and support_reason evidence.",
                                        icon = Icons.Default.FactCheck
                                    )
                                    Screen.Feedback -> FeedbackScreen(onBack = { currentScreen = lastMainScreen })
                                    Screen.Complaints -> ComplaintsScreen(onBack = { currentScreen = lastMainScreen })
                                    Screen.PrivacyPolicy -> PrivacyPolicyScreen(onBack = { currentScreen = lastMainScreen })
                                    Screen.Contacts -> CompanyContactsScreen(onBack = { currentScreen = lastMainScreen })
                                    Screen.Help -> HelpScreen(onBack = { currentScreen = lastMainScreen })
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
                                        refreshKey = customersRefreshKey
                                    )
                                    Screen.CustomerDetails -> {
                                        selectedCustomer?.let { customer ->
                                            CustomerDetailsScreen(
                                                customer = customer,
                                                onBack = { currentScreen = Screen.Customers }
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
                                    Screen.Loans -> PlaceholderScreen("Loans")
                                    Screen.Reports -> PlaceholderScreen("Reports")
                                    Screen.ResetPassword -> ResetPasswordScreen(onBack = { currentScreen = lastMainScreen })
                                    else -> {}
                                }
                            }
                        }

                        BackHandler(enabled = isSubScreen) {
                            currentScreen = lastMainScreen
                        }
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
        val navItems = if (userRole == "sys_admin") {
            listOf(
                Triple(Screen.SysAdminDashboard, Icons.Default.Dashboard, "Dashboard"),
                Triple(Screen.SysAdminUsers, Icons.Default.Group, "Users"),
                Triple(Screen.SysAdminDevices, Icons.Default.Devices, "Devices"),
                Triple(Screen.SysAdminAudits, Icons.Default.FactCheck, "Audits"),
                Triple(Screen.Profile, Icons.Default.Person, "Profile")
            )
        } else {
            listOf(
                Triple(Screen.Dashboard, Icons.Default.Dashboard, "Portfolio"),
                Triple(Screen.Customers, Icons.Default.People, "Customers"),
                Triple(Screen.Loans, Icons.Default.AccountBalance, "Loans"),
                Triple(Screen.Reports, Icons.Default.Assessment, "Reports"),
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
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    ) 
                },
                label = { 
                    Text(
                        text = label,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
        Text(text = "$title Screen", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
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
            text = "Role: ${if (user.role == "fo") "Field Officer" else "System Admin"}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
