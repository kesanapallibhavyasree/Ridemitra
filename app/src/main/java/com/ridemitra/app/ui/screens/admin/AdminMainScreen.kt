package com.ridemitra.app.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.domain.model.*
import com.ridemitra.app.ui.theme.BackgroundLight
import com.ridemitra.app.ui.theme.PrimaryNavy
import com.ridemitra.app.ui.theme.RoyalBlue
import com.ridemitra.app.ui.viewmodel.AdminViewModel
import com.ridemitra.app.ui.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

enum class AdminSection {
    DASHBOARD,
    DRIVER_APPLICATIONS,
    DRIVER_MANAGEMENT,
    PASSENGER_MANAGEMENT,
    BOOKINGS,
    PAYMENTS,
    COMPLAINTS,
    ANALYTICS,
    NOTIFICATIONS,
    SETTINGS,
    DRIVER_APP_DETAIL
}

/**
 * AdminMainScreen - Phase 4 Complete Admin Dashboard
 * Replaces AdminPlaceholderScreen. Requires admin login before showing dashboard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMainScreen(
    onNavigateBackToRole: () -> Unit,
    adminViewModel: AdminViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel()
) {
    val session by NetworkModule.sessionManager.sessionFlow.collectAsState()
    val adminState by adminViewModel.uiState.collectAsState()
    val isLoggedIn = session?.isAdmin == true

    var currentSection by remember { mutableStateOf(AdminSection.DASHBOARD) }
    var selectedDriverAppId by remember { mutableStateOf<String?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            adminViewModel.loadAllAdminData()
        }
    }

    LaunchedEffect(adminState.errorMessage, adminState.infoMessage) {
        val msg = adminState.errorMessage ?: adminState.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            adminViewModel.clearMessages()
        }
    }

    // Real backend-mapped admin state (complaints/analytics remain local placeholders as backend has no endpoints for them)
    val dashboardStats = adminState.toDomainStats()
    val driverApplications = adminState.toDomainDriverSummaries()
    val passengers = adminState.toDomainPassengers()
    val bookings = adminState.toDomainBookings()
    val payments = adminState.toDomainPayments()
    var complaints by remember { mutableStateOf(sampleAdminComplaints) }
    val notifications = adminState.toDomainActivityNotifications()
    val analytics by remember { mutableStateOf(AdminAnalyticsSummary()) }
    val adminUser = adminState.toDomainAdminUser()

    val unreadNotifications = adminState.refunds.count { it.status == "FAILED" }

    BackHandler(enabled = isLoggedIn && currentSection != AdminSection.DASHBOARD) {
        currentSection = AdminSection.DASHBOARD
    }

    if (!isLoggedIn) {
        AdminLoginScreen(
            onLoginSuccess = { adminViewModel.loadAllAdminData() },
            onBack = onNavigateBackToRole
        )
        return
    }

    // Admin navigation drawer
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AdminNavigationDrawer(
                currentSection = currentSection,
                adminUser = adminUser,
                unreadNotifications = unreadNotifications,
                onSectionSelected = { section ->
                    currentSection = section
                    scope.launch { drawerState.close() }
                },
                onLogout = {
                    scope.launch { drawerState.close() }
                    authViewModel.logout()
                }
            )
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AdminTopBar(
                    section = currentSection,
                    unreadNotifications = unreadNotifications,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onNotificationsClick = { currentSection = AdminSection.NOTIFICATIONS }
                )
            },
            bottomBar = {
                AdminBottomNavigation(
                    currentSection = currentSection,
                    unreadNotifications = unreadNotifications,
                    onSectionSelected = { currentSection = it }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BackgroundLight)
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = currentSection,
                    transitionSpec = {
                        fadeIn(tween(250)) togetherWith fadeOut(tween(200))
                    },
                    label = "adminSectionAnim"
                ) { section ->
                    when (section) {
                        AdminSection.DASHBOARD -> AdminDashboardScreen(
                            stats = dashboardStats,
                            notifications = notifications,
                            recentBookings = bookings,
                            pendingApplications = driverApplications.filter {
                                it.status == AdminDriverStatus.PENDING_VERIFICATION ||
                                        it.status == AdminDriverStatus.UNDER_REVIEW
                            },
                            recentComplaints = complaints,
                            onNavigateToDriverApps = { currentSection = AdminSection.DRIVER_APPLICATIONS },
                            onNavigateToPassengers = { currentSection = AdminSection.PASSENGER_MANAGEMENT },
                            onNavigateToBookings = { currentSection = AdminSection.BOOKINGS },
                            onNavigateToComplaints = { currentSection = AdminSection.COMPLAINTS },
                            onNavigateToAnalytics = { currentSection = AdminSection.ANALYTICS }
                        )

                        AdminSection.DRIVER_APPLICATIONS -> AdminDriverApplicationsScreen(
                            applications = driverApplications,
                            onViewApplication = { appId ->
                                selectedDriverAppId = appId
                                currentSection = AdminSection.DRIVER_APP_DETAIL
                            },
                            onApprove = { appId ->
                                appId.toLongOrNull()?.let { adminViewModel.approveDriver(it) }
                            },
                            onReject = { appId ->
                                appId.toLongOrNull()?.let {
                                    adminViewModel.rejectDriver(it, "Rejected by admin during compliance verification.")
                                }
                            }
                        )

                        AdminSection.DRIVER_APP_DETAIL -> {
                            val appId = selectedDriverAppId
                            val app = driverApplications.firstOrNull { it.applicationId == appId }
                            val profileId = appId?.toLongOrNull()
                            if (app != null && profileId != null) {
                                AdminDriverAppDetailScreen(
                                    application = app,
                                    onApprove = {
                                        adminViewModel.approveDriver(profileId)
                                        currentSection = AdminSection.DRIVER_APPLICATIONS
                                    },
                                    onReject = { reason ->
                                        adminViewModel.rejectDriver(profileId, reason)
                                        currentSection = AdminSection.DRIVER_APPLICATIONS
                                    },
                                    onRequestDocuments = { docs ->
                                        scope.launch { snackbarHostState.showSnackbar("Document request noted: $docs") }
                                    },
                                    onSuspend = {
                                        adminViewModel.suspendDriver(profileId)
                                        currentSection = AdminSection.DRIVER_APPLICATIONS
                                    },
                                    onBack = { currentSection = AdminSection.DRIVER_APPLICATIONS }
                                )
                            }
                        }

                        AdminSection.DRIVER_MANAGEMENT -> AdminDriverManagementScreen(
                            drivers = driverApplications,
                            onSuspend = { id ->
                                id.toLongOrNull()?.let { adminViewModel.suspendDriver(it) }
                            },
                            onReactivate = { id ->
                                id.toLongOrNull()?.let { adminViewModel.approveDriver(it, "Reactivated by admin.") }
                            }
                        )

                        AdminSection.PASSENGER_MANAGEMENT -> AdminPassengerManagementScreen(
                            passengers = passengers,
                            onSuspend = { id ->
                                id.toLongOrNull()?.let { adminViewModel.blockUser(it) }
                            },
                            onRestore = { id ->
                                id.toLongOrNull()?.let { adminViewModel.activateUser(it) }
                            }
                        )

                        AdminSection.BOOKINGS -> AdminBookingManagementScreen(
                            bookings = bookings
                        )

                        AdminSection.PAYMENTS -> AdminPaymentManagementScreen(
                            payments = payments
                        )

                        AdminSection.COMPLAINTS -> AdminComplaintManagementScreen(
                            complaints = complaints,
                            onUpdateStatus = { id, status ->
                                complaints = complaints.map {
                                    if (it.complaintId == id) it.copy(status = status) else it
                                }
                                scope.launch { snackbarHostState.showSnackbar("Complaint $id updated to ${status.label}.") }
                            }
                        )

                        AdminSection.ANALYTICS -> AdminAnalyticsScreen(analytics = analytics)

                        AdminSection.NOTIFICATIONS -> AdminNotificationsScreen(
                            notifications = notifications,
                            onMarkRead = {},
                            onMarkAllRead = {
                                adminState.refunds.firstOrNull { it.status == "FAILED" }?.let { failed ->
                                    adminViewModel.retryRefund(failed.refundId)
                                }
                            }
                        )

                        AdminSection.SETTINGS -> AdminSettingsScreen(
                            adminUser = adminUser,
                            onLogout = {
                                authViewModel.logout(onNavigateBackToRole)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminTopBar(
    section: AdminSection,
    unreadNotifications: Int,
    onMenuClick: () -> Unit,
    onNotificationsClick: () -> Unit
) {
    val title = when (section) {
        AdminSection.DASHBOARD -> "Admin Dashboard"
        AdminSection.DRIVER_APPLICATIONS -> "Driver Applications"
        AdminSection.DRIVER_APP_DETAIL -> "Application Review"
        AdminSection.DRIVER_MANAGEMENT -> "Driver Management"
        AdminSection.PASSENGER_MANAGEMENT -> "Passenger Management"
        AdminSection.BOOKINGS -> "Booking Management"
        AdminSection.PAYMENTS -> "Payment Management"
        AdminSection.COMPLAINTS -> "Complaint Management"
        AdminSection.ANALYTICS -> "Analytics & Reports"
        AdminSection.NOTIFICATIONS -> "Notifications"
        AdminSection.SETTINGS -> "Settings"
    }

    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
                Text(
                    text = "RideMitra Operations",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp
                    )
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.Menu, "Menu", tint = Color.White)
            }
        },
        actions = {
            BadgedBox(
                badge = {
                    if (unreadNotifications > 0) {
                        Badge(containerColor = Color(0xFFEF4444)) {
                            Text(
                                unreadNotifications.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White, fontSize = 9.sp
                                )
                            )
                        }
                    }
                }
            ) {
                IconButton(onClick = onNotificationsClick) {
                    Icon(Icons.Default.Notifications, "Notifications", tint = Color.White)
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryNavy)
    )
}

@Composable
private fun AdminBottomNavigation(
    currentSection: AdminSection,
    unreadNotifications: Int,
    onSectionSelected: (AdminSection) -> Unit
) {
    NavigationBar(containerColor = Color.White) {
        NavigationBarItem(
            selected = currentSection == AdminSection.DASHBOARD,
            onClick = { onSectionSelected(AdminSection.DASHBOARD) },
            icon = { Icon(Icons.Default.Dashboard, null) },
            label = { Text("Dashboard", fontSize = 10.sp) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryNavy,
                selectedTextColor = PrimaryNavy,
                indicatorColor = Color(0xFFEBF2FE)
            )
        )
        NavigationBarItem(
            selected = currentSection == AdminSection.DRIVER_APPLICATIONS,
            onClick = { onSectionSelected(AdminSection.DRIVER_APPLICATIONS) },
            icon = { Icon(Icons.Default.Assignment, null) },
            label = { Text("Drivers", fontSize = 10.sp) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryNavy,
                selectedTextColor = PrimaryNavy,
                indicatorColor = Color(0xFFEBF2FE)
            )
        )
        NavigationBarItem(
            selected = currentSection == AdminSection.PASSENGER_MANAGEMENT,
            onClick = { onSectionSelected(AdminSection.PASSENGER_MANAGEMENT) },
            icon = { Icon(Icons.Default.People, null) },
            label = { Text("Passengers", fontSize = 10.sp) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryNavy,
                selectedTextColor = PrimaryNavy,
                indicatorColor = Color(0xFFEBF2FE)
            )
        )
        NavigationBarItem(
            selected = currentSection == AdminSection.BOOKINGS,
            onClick = { onSectionSelected(AdminSection.BOOKINGS) },
            icon = { Icon(Icons.Default.DirectionsCar, null) },
            label = { Text("Bookings", fontSize = 10.sp) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryNavy,
                selectedTextColor = PrimaryNavy,
                indicatorColor = Color(0xFFEBF2FE)
            )
        )
        NavigationBarItem(
            selected = currentSection == AdminSection.NOTIFICATIONS,
            onClick = { onSectionSelected(AdminSection.NOTIFICATIONS) },
            icon = {
                BadgedBox(badge = {
                    if (unreadNotifications > 0) {
                        Badge { Text(unreadNotifications.toString(), fontSize = 8.sp) }
                    }
                }) {
                    Icon(Icons.Default.Notifications, null)
                }
            },
            label = { Text("Alerts", fontSize = 10.sp) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryNavy,
                selectedTextColor = PrimaryNavy,
                indicatorColor = Color(0xFFEBF2FE)
            )
        )
    }
}

@Composable
private fun AdminNavigationDrawer(
    currentSection: AdminSection,
    adminUser: AdminUser,
    unreadNotifications: Int,
    onSectionSelected: (AdminSection) -> Unit,
    onLogout: () -> Unit
) {
    ModalDrawerSheet(drawerContainerColor = Color.White) {
        // Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(PrimaryNavy)
                .padding(20.dp)
                .statusBarsPadding()
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.White.copy(alpha = 0.2f), shape = MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AdminPanelSettings, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    adminUser.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold, color = Color.White
                    )
                )
                Text(
                    adminUser.role.label,
                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.7f))
                )
                Text(
                    adminUser.email,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val navItems = listOf(
            Triple(AdminSection.DASHBOARD, Icons.Default.Dashboard, "Dashboard"),
            Triple(AdminSection.DRIVER_APPLICATIONS, Icons.Default.Assignment, "Driver Applications"),
            Triple(AdminSection.DRIVER_MANAGEMENT, Icons.Default.DirectionsCar, "Driver Management"),
            Triple(AdminSection.PASSENGER_MANAGEMENT, Icons.Default.People, "Passenger Management"),
            Triple(AdminSection.BOOKINGS, Icons.Default.BookOnline, "Bookings"),
            Triple(AdminSection.PAYMENTS, Icons.Default.AccountBalanceWallet, "Payments"),
            Triple(AdminSection.COMPLAINTS, Icons.Default.Report, "Complaints"),
            Triple(AdminSection.ANALYTICS, Icons.Default.BarChart, "Analytics"),
            Triple(AdminSection.NOTIFICATIONS, Icons.Default.Notifications, "Notifications"),
            Triple(AdminSection.SETTINGS, Icons.Default.Settings, "Settings")
        )

        navItems.forEach { (section, icon, label) ->
            NavigationDrawerItem(
                icon = {
                    BadgedBox(badge = {
                        if (section == AdminSection.NOTIFICATIONS && unreadNotifications > 0) {
                            Badge { Text(unreadNotifications.toString()) }
                        }
                    }) {
                        Icon(icon, null)
                    }
                },
                label = { Text(label) },
                selected = currentSection == section,
                onClick = { onSectionSelected(section) },
                modifier = Modifier.padding(horizontal = 8.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = Color(0xFFEBF2FE),
                    selectedIconColor = PrimaryNavy,
                    selectedTextColor = PrimaryNavy
                )
            )
        }

        Spacer(modifier = Modifier.weight(1f))
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(8.dp))

        NavigationDrawerItem(
            icon = { Icon(Icons.Default.Logout, null, tint = Color(0xFFEF4444)) },
            label = {
                Text(
                    "Logout",
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFEF4444))
                )
            },
            selected = false,
            onClick = onLogout,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

