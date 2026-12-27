package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.Rail12306Api
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.BookingBottomSheet
import com.example.ui.screens.CreateMonitorTaskDialog
import com.example.ui.screens.LoginModalSheet
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.OfficialWebViewOverlay
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.TicketSearchScreen
import com.example.ui.theme.RailGrabTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentTab(intent)
        setContent {
            RailGrabTheme {
                RailGrabRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentTab(intent)
    }

    private fun handleIntentTab(intent: Intent?) {
        when (intent?.getStringExtra("open_tab")) {
            "monitor" -> viewModel.selectTab(AppTab.MONITOR)
            "orders" -> {
                viewModel.selectTab(AppTab.ORDERS)
                viewModel.refreshPendingOrders()
            }
        }
        if (intent?.getBooleanExtra("open_payment_web", false) == true) {
            viewModel.openOfficialWebView(Rail12306Api.OFFICIAL_ORDERS_URL, "12306 待支付订单")
            intent.removeExtra("open_payment_web")
        }
        if (intent?.getBooleanExtra("from_drill_call", false) == true) {
            viewModel.postToast("演练完成：真实抢票成功后将直接打开官方12306待支付订单页")
            intent.removeExtra("from_drill_call")
        }
    }
}

@Composable
private fun RailGrabRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val queryState by viewModel.queryState.collectAsStateWithLifecycle()
    val filteredTrains by viewModel.filteredTrains.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val passengers by viewModel.passengers.collectAsStateWithLifecycle()
    val monitorTasks by viewModel.monitorTasks.collectAsStateWithLifecycle()
    val monitorLogs by viewModel.monitorLogs.collectAsStateWithLifecycle()
    val bookingStepLogs by viewModel.bookingStepLogs.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val trainDetail by viewModel.trainDetail.collectAsStateWithLifecycle()
    val showLoginSheet by viewModel.showLoginSheet.collectAsStateWithLifecycle()
    val qrState by viewModel.qrState.collectAsStateWithLifecycle()
    val isSyncingPassengers by viewModel.isSyncingPassengers.collectAsStateWithLifecycle()
    val isSyncingStations by viewModel.isSyncingStations.collectAsStateWithLifecycle()
    val stationSyncError by viewModel.stationSyncError.collectAsStateWithLifecycle()
    val bookingTargetTrain by viewModel.bookingTargetTrain.collectAsStateWithLifecycle()
    val bookingProgress by viewModel.bookingProgress.collectAsStateWithLifecycle()
    val pendingOrders by viewModel.pendingOrders.collectAsStateWithLifecycle()
    val ordersLoading by viewModel.ordersLoading.collectAsStateWithLifecycle()
    val ordersError by viewModel.ordersError.collectAsStateWithLifecycle()
    val webViewOverlay by viewModel.webViewOverlay.collectAsStateWithLifecycle()
    val showCreateTaskForTrain by viewModel.showCreateTaskForTrain.collectAsStateWithLifecycle()
    val showBlankCreateTaskDialog by viewModel.showBlankCreateTaskDialog.collectAsStateWithLifecycle()
    val selfTestState by viewModel.selfTestState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    val activeMonitorCount = monitorTasks.count { it.isActive }

    if (webViewOverlay != null) {
        OfficialWebViewOverlay(
            state = webViewOverlay!!,
            onClose = viewModel::closeOfficialWebView,
            onConfirmLoginComplete = viewModel::onWebLoginCompleted,
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab, selected, activeMonitorCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab, selected, activeMonitorCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                    ) {
                        when (currentTab) {
                            AppTab.TICKETS -> TicketSearchScreen(
                                queryState = queryState,
                                filteredTrains = filteredTrains,
                                stations = stations,
                                searchHistory = searchHistory,
                                session = session,
                                trainDetail = trainDetail,
                                onSelectFrom = viewModel::setFromStation,
                                onSelectTo = viewModel::setToStation,
                                onSwapStations = viewModel::swapStations,
                                onApplyHistory = { item ->
                                    viewModel.applyHistoryRoute(item.fromName, item.fromCode, item.toName, item.toCode)
                                },
                                onSelectDate = viewModel::setDate,
                                onSelectFilter = viewModel::setFilterType,
                                onToggleOnlyAvailable = viewModel::toggleOnlyAvailable,
                                onSelectSort = viewModel::setSortOrder,
                                onSearch = viewModel::searchTickets,
                                onTrainClick = viewModel::openTrainDetail,
                                onDismissTrainDetail = viewModel::dismissTrainDetail,
                                onBookTrain = viewModel::openBookingForTrain,
                                onCreateMonitor = { train ->
                                    ensureNotificationPermission()
                                    viewModel.openCreateTaskForTrain(train)
                                },
                                onOpenLogin = viewModel::openLoginSheet,
                                onOpenOfficialWeb = { url, title -> viewModel.openOfficialWebView(url, title) },
                                isSyncingStations = isSyncingStations,
                                stationSyncError = stationSyncError,
                                onSyncStations = viewModel::syncStations,
                            )

                            AppTab.MONITOR -> MonitorScreen(
                                tasks = monitorTasks,
                                logs = monitorLogs,
                                passengers = passengers,
                                session = session,
                                defaultIntervalSeconds = prefs.defaultIntervalSeconds,
                                selfTestState = selfTestState,
                                onRunSelfTest = {
                                    ensureNotificationPermission()
                                    viewModel.runGrabSelfTestAndDrill()
                                },
                                onTestCallAlert = {
                                    ensureNotificationPermission()
                                    viewModel.triggerTestCallAlert()
                                },
                                onToggleTask = { task ->
                                    ensureNotificationPermission()
                                    viewModel.toggleMonitorTask(task)
                                },
                                onDeleteTask = viewModel::deleteMonitorTask,
                                onClearLogs = viewModel::clearMonitorLogs,
                                onOpenNewTaskDialog = {
                                    ensureNotificationPermission()
                                    viewModel.openBlankCreateTask()
                                },
                                onOpenLogin = viewModel::openLoginSheet,
                            )

                            AppTab.ORDERS -> OrdersScreen(
                                session = session,
                                pendingOrders = pendingOrders,
                                isLoading = ordersLoading,
                                errorMessage = ordersError,
                                stepLogs = bookingStepLogs,
                                onRefresh = viewModel::refreshPendingOrders,
                                onClearStepLogs = viewModel::clearBookingLogs,
                                onOpenLogin = viewModel::openLoginSheet,
                                onOpenOfficialOrdersWeb = {
                                    viewModel.openOfficialWebView(Rail12306Api.OFFICIAL_ORDERS_URL, "12306 官方订单中心")
                                },
                            )

                            AppTab.ACCOUNT -> AccountScreen(
                                session = session,
                                passengers = passengers,
                                stationCount = stations.size,
                                prefs = prefs,
                                isSyncingPassengers = isSyncingPassengers,
                                isSyncingStations = isSyncingStations,
                                onOpenLogin = viewModel::openLoginSheet,
                                onSyncPassengers = viewModel::syncPassengersNow,
                                onLogout = viewModel::logoutAccount,
                                onTogglePassengerSelected = viewModel::togglePassengerSelected,
                                onAddLocalPassenger = viewModel::addLocalPassenger,
                                onDeletePassenger = viewModel::deletePassenger,
                                onSyncStations = viewModel::syncStations,
                                onUpdateInterval = viewModel::updatePollingInterval,
                                onUpdateAlerts = viewModel::updateAlertSettings,
                                onUpdateCallAlert = viewModel::updateCallAlertSetting,
                                onTestCallAlert = {
                                    ensureNotificationPermission()
                                    viewModel.triggerTestCallAlert()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLoginSheet) {
        LoginModalSheet(
            qrState = qrState,
            onStartQrLogin = viewModel::startQrCodeLogin,
            onOpenOfficialWebLogin = {
                viewModel.dismissLoginSheet()
                viewModel.openOfficialLoginWebView()
            },
            onDismiss = viewModel::dismissLoginSheet,
        )
    }

    if (bookingTargetTrain != null) {
        BookingBottomSheet(
            train = bookingTargetTrain!!,
            session = session,
            passengers = passengers,
            progress = bookingProgress,
            onOpenLogin = {
                viewModel.openLoginSheet()
            },
            onSyncPassengers = viewModel::syncPassengersNow,
            onSubmitBooking = { seatType, chosenPassengers, seatPref ->
                viewModel.submitBookingOrder(bookingTargetTrain!!, seatType, chosenPassengers, seatPref)
            },
            onOpenOfficialWeb = { url, title ->
                viewModel.dismissBookingSheet()
                viewModel.openOfficialWebView(url, title)
            },
            onDismiss = viewModel::dismissBookingSheet,
        )
    }

    if (showCreateTaskForTrain != null || showBlankCreateTaskDialog) {
        CreateMonitorTaskDialog(
            initialTrain = showCreateTaskForTrain,
            defaultFrom = queryState.fromStation,
            defaultTo = queryState.toStation,
            defaultDate = queryState.selectedDate,
            defaultInterval = prefs.defaultIntervalSeconds,
            passengers = passengers,
            isLoggedIn = session.isLoggedIn,
            onDismiss = {
                viewModel.dismissCreateTaskForTrain()
                viewModel.dismissBlankCreateTask()
            },
            onConfirm = { fromName, fromCode, toName, toCode, date, codes, seats, chosenPassengers, interval, autoSubmit, releaseTimeMillis ->
                ensureNotificationPermission()
                viewModel.createMonitorTask(
                    fromName = fromName,
                    fromCode = fromCode,
                    toName = toName,
                    toCode = toCode,
                    trainDate = date,
                    trainCodes = codes,
                    seatTypes = seats,
                    selectedPassengers = chosenPassengers,
                    intervalSeconds = interval,
                    autoSubmit = autoSubmit,
                    releaseTimeMillis = releaseTimeMillis,
                )
            },
        )
    }
}

@Composable
private fun TabIcon(tab: AppTab, selected: Boolean, activeMonitorCount: Int) {
    val icon = when (tab) {
        AppTab.TICKETS -> if (selected) Icons.Rounded.Train else Icons.Outlined.Train
        AppTab.MONITOR -> if (selected) Icons.Rounded.NotificationsActive else Icons.Outlined.NotificationsActive
        AppTab.ORDERS -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
        AppTab.ACCOUNT -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
    }
    if (tab == AppTab.MONITOR && activeMonitorCount > 0) {
        BadgedBox(badge = { Badge { Text(activeMonitorCount.toString()) } }) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
