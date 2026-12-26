package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RailGrabApp
import com.example.data.model.BookingProgress
import com.example.data.model.LoginSession
import com.example.data.model.MonitorTask
import com.example.data.model.Passenger
import com.example.data.model.PendingOrder
import com.example.data.model.QrLoginState
import com.example.data.model.SeatType
import com.example.data.model.Station
import com.example.data.model.TrainFilterType
import com.example.data.model.TrainInfo
import com.example.data.model.TrainStop
import com.example.data.remote.Rail12306Api
import com.example.service.TicketMonitorService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class AppTab(val label: String) {
    TICKETS("车票"),
    MONITOR("抢票"),
    ORDERS("订单"),
    ACCOUNT("我的"),
}

enum class TrainSortOrder(val label: String) {
    DEPART_TIME("出发最早"),
    DURATION("历时最短"),
    ARRIVE_TIME("到达最早"),
}

data class TicketQueryUiState(
    val fromStation: Station = Station("北京南", "VNP", "beijingnan", "bjn", "北京", "12:30", true),
    val toStation: Station = Station("上海虹桥", "AOH", "shanghaihongqiao", "shhq", "上海", "13:30", true),
    val selectedDate: String = todayPlusDays(1),
    val filterType: TrainFilterType = TrainFilterType.ALL,
    val onlyAvailable: Boolean = false,
    val sortOrder: TrainSortOrder = TrainSortOrder.DEPART_TIME,
    val isLoading: Boolean = false,
    val trains: List<TrainInfo> = emptyList(),
    val lastLatencyMs: Long = 0L,
    val lastQueryTime: Long = 0L,
    val errorMessage: String? = null,
    val needsWebFallback: Boolean = false,
    val hasQueriedOnce: Boolean = false,
)

data class TrainDetailSheetState(
    val train: TrainInfo,
    val isLoadingStops: Boolean = false,
    val stops: List<TrainStop> = emptyList(),
    val isLoadingPrices: Boolean = false,
    val prices: Map<SeatType, String> = emptyMap(),
    val errorMessage: String? = null,
)

data class WebViewOverlayState(
    val url: String,
    val title: String,
    val isLoginFlow: Boolean = false,
)

fun todayPlusDays(days: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, days)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

fun buildDateOptions(): List<Pair<String, String>> {
    val apiFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("MM-dd", Locale.US)
    val weekFmt = SimpleDateFormat("EEE", Locale.CHINA)
    return (0..14).map { offset ->
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
        val apiDate = apiFmt.format(cal.time)
        val label = when (offset) {
            0 -> "今天"
            1 -> "明天"
            2 -> "后天"
            else -> weekFmt.format(cal.time)
        }
        apiDate to "${shortFmt.format(cal.time)}\n$label"
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RailGrabApp
    private val repo = app.container.repository

    private val _currentTab = MutableStateFlow(AppTab.TICKETS)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _queryState = MutableStateFlow(TicketQueryUiState())
    val queryState: StateFlow<TicketQueryUiState> = _queryState.asStateFlow()

    val stations = repo.stations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val passengers = repo.passengers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val monitorTasks = repo.monitorTasks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val monitorLogs = repo.monitorLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val bookingStepLogs = repo.bookingStepLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val searchHistory = repo.searchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val prefs = repo.prefs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.data.preferences.UserPrefs())
    val session: StateFlow<LoginSession> = repo.session

    val filteredTrains: StateFlow<List<TrainInfo>> = _queryState.combine(MutableStateFlow(Unit)) { qs, _ ->
        qs.trains
            .filter { train ->
                val typeOk = qs.filterType == TrainFilterType.ALL ||
                    qs.filterType.prefixes.any { train.trainCode.startsWith(it, ignoreCase = true) }
                val availOk = !qs.onlyAvailable || train.hasAnyTicket
                typeOk && availOk
            }
            .let { list ->
                when (qs.sortOrder) {
                    TrainSortOrder.DEPART_TIME -> list.sortedBy { it.startTime }
                    TrainSortOrder.DURATION -> list.sortedBy { it.duration }
                    TrainSortOrder.ARRIVE_TIME -> list.sortedBy { it.arriveTime }
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _trainDetail = MutableStateFlow<TrainDetailSheetState?>(null)
    val trainDetail: StateFlow<TrainDetailSheetState?> = _trainDetail.asStateFlow()

    private val _showLoginSheet = MutableStateFlow(false)
    val showLoginSheet: StateFlow<Boolean> = _showLoginSheet.asStateFlow()

    private val _qrState = MutableStateFlow(QrLoginState())
    val qrState: StateFlow<QrLoginState> = _qrState.asStateFlow()

    private val _isSyncingPassengers = MutableStateFlow(false)
    val isSyncingPassengers: StateFlow<Boolean> = _isSyncingPassengers.asStateFlow()

    private val _isSyncingStations = MutableStateFlow(false)
    val isSyncingStations: StateFlow<Boolean> = _isSyncingStations.asStateFlow()

    private val _stationSyncError = MutableStateFlow<String?>(null)
    val stationSyncError: StateFlow<String?> = _stationSyncError.asStateFlow()

    private val _bookingTargetTrain = MutableStateFlow<TrainInfo?>(null)
    val bookingTargetTrain: StateFlow<TrainInfo?> = _bookingTargetTrain.asStateFlow()

    private val _bookingProgress = MutableStateFlow<BookingProgress?>(null)
    val bookingProgress: StateFlow<BookingProgress?> = _bookingProgress.asStateFlow()

    private val _pendingOrders = MutableStateFlow<List<PendingOrder>>(emptyList())
    val pendingOrders: StateFlow<List<PendingOrder>> = _pendingOrders.asStateFlow()

    private val _ordersLoading = MutableStateFlow(false)
    val ordersLoading: StateFlow<Boolean> = _ordersLoading.asStateFlow()

    private val _ordersError = MutableStateFlow<String?>(null)
    val ordersError: StateFlow<String?> = _ordersError.asStateFlow()

    private val _webViewOverlay = MutableStateFlow<WebViewOverlayState?>(null)
    val webViewOverlay: StateFlow<WebViewOverlayState?> = _webViewOverlay.asStateFlow()

    private val _showCreateTaskForTrain = MutableStateFlow<TrainInfo?>(null)
    val showCreateTaskForTrain: StateFlow<TrainInfo?> = _showCreateTaskForTrain.asStateFlow()

    private val _showBlankCreateTaskDialog = MutableStateFlow(false)
    val showBlankCreateTaskDialog: StateFlow<Boolean> = _showBlankCreateTaskDialog.asStateFlow()

    private var qrPollJob: Job? = null

    init {
        viewModelScope.launch {
            repo.ensureSeedStations()
            if (repo.stationCount() < 500) {
                syncStationsInternal(silentSuccess = true)
            }
            repo.verifyExistingSession()
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
        if (tab == AppTab.ORDERS && session.value.isLoggedIn) {
            refreshPendingOrders()
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun postToast(msg: String) {
        _toastMessage.value = msg
    }

    // --- Station & Query Controls ---

    fun setFromStation(station: Station) {
        _queryState.update { it.copy(fromStation = station) }
    }

    fun setToStation(station: Station) {
        _queryState.update { it.copy(toStation = station) }
    }

    fun swapStations() {
        _queryState.update { it.copy(fromStation = it.toStation, toStation = it.fromStation) }
    }

    fun applyHistoryRoute(fromName: String, fromCode: String, toName: String, toCode: String) {
        val list = stations.value
        val from = list.firstOrNull { it.telecode == fromCode } ?: Station(fromName, fromCode, "", "", fromName)
        val to = list.firstOrNull { it.telecode == toCode } ?: Station(toName, toCode, "", "", toName)
        _queryState.update { it.copy(fromStation = from, toStation = to) }
        searchTickets()
    }

    fun setDate(date: String) {
        _queryState.update { it.copy(selectedDate = date) }
    }

    fun setFilterType(type: TrainFilterType) {
        _queryState.update { it.copy(filterType = type) }
    }

    fun toggleOnlyAvailable() {
        _queryState.update { it.copy(onlyAvailable = !it.onlyAvailable) }
    }

    fun setSortOrder(order: TrainSortOrder) {
        _queryState.update { it.copy(sortOrder = order) }
    }

    fun searchTickets() {
        val qs = _queryState.value
        viewModelScope.launch {
            _queryState.update { it.copy(isLoading = true, errorMessage = null, needsWebFallback = false, hasQueriedOnce = true) }
            val result = repo.queryTrains(
                fromName = qs.fromStation.name,
                fromCode = qs.fromStation.telecode,
                toName = qs.toStation.name,
                toCode = qs.toStation.telecode,
                trainDate = qs.selectedDate,
            )
            result.onSuccess { (trains, latency) ->
                _queryState.update {
                    it.copy(
                        isLoading = false,
                        trains = trains,
                        lastLatencyMs = latency,
                        lastQueryTime = System.currentTimeMillis(),
                        errorMessage = if (trains.isEmpty()) "该日期区间暂无直达车次，可尝试切换邻近日期或查看中转" else null,
                    )
                }
            }.onFailure { err ->
                val needsFallback = (err as? com.example.data.remote.Rail12306Exception)?.needsWebFallback ?: true
                _queryState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "无法连接 12306 查询接口",
                        needsWebFallback = needsFallback,
                    )
                }
            }
        }
    }

    fun openTrainDetail(train: TrainInfo) {
        _trainDetail.value = TrainDetailSheetState(
            train = train,
            isLoadingStops = true,
            isLoadingPrices = true,
        )
        viewModelScope.launch {
            val stopsRes = repo.fetchTrainStops(train)
            _trainDetail.update { cur ->
                if (cur?.train?.trainNo != train.trainNo) cur
                else cur.copy(
                    isLoadingStops = false,
                    stops = stopsRes.getOrElse { emptyList() },
                    errorMessage = stopsRes.exceptionOrNull()?.message,
                )
            }
        }
        viewModelScope.launch {
            val priceRes = repo.fetchTicketPrices(train)
            _trainDetail.update { cur ->
                if (cur?.train?.trainNo != train.trainNo) cur
                else cur.copy(
                    isLoadingPrices = false,
                    prices = priceRes.getOrElse { emptyMap() },
                )
            }
        }
    }

    fun dismissTrainDetail() {
        _trainDetail.value = null
    }

    // --- Station Sync ---

    fun syncStations() {
        viewModelScope.launch {
            syncStationsInternal(silentSuccess = false)
        }
    }

    private suspend fun syncStationsInternal(silentSuccess: Boolean) {
        if (_isSyncingStations.value) return
        _isSyncingStations.value = true
        _stationSyncError.value = null
        repo.syncStationsFrom12306()
            .onSuccess { count ->
                if (!silentSuccess) {
                    postToast("已从 12306 同步 $count 个全国车站")
                }
            }
            .onFailure { err ->
                val msg = err.message ?: "网络异常，暂未同步到全国车站"
                _stationSyncError.value = msg
                if (!silentSuccess) {
                    postToast("车站同步失败：$msg")
                }
            }
        _isSyncingStations.value = false
    }

    // --- 12306 Login & Auto Passenger Sync ---

    fun openLoginSheet() {
        _showLoginSheet.value = true
    }

    fun dismissLoginSheet() {
        qrPollJob?.cancel()
        qrPollJob = null
        _showLoginSheet.value = false
        _qrState.update { it.copy(isPolling = false) }
    }

    fun startQrCodeLogin() {
        qrPollJob?.cancel()
        viewModelScope.launch {
            _qrState.value = QrLoginState(isLoading = true, statusMessage = "正在请求 12306 登录二维码...")
            repo.requestQrCode()
                .onSuccess { (uuid, imageBase64) ->
                    _qrState.value = QrLoginState(
                        uuid = uuid,
                        imageBase64 = imageBase64,
                        statusCode = 0,
                        statusMessage = "请使用「铁路12306」App 扫码登录",
                        isLoading = false,
                        isPolling = true,
                    )
                    beginQrPolling(uuid)
                }
                .onFailure { err ->
                    _qrState.value = QrLoginState(
                        isLoading = false,
                        isPolling = false,
                        statusMessage = err.message ?: "获取二维码失败，请使用「官方网页登录」",
                    )
                }
        }
    }

    private fun beginQrPolling(uuid: String) {
        qrPollJob = viewModelScope.launch {
            while (isActive) {
                delay(2000)
                val res = repo.checkQrStatus(uuid)
                res.onSuccess { (code, msg) ->
                    when (code) {
                        0 -> _qrState.update { it.copy(statusCode = 0, statusMessage = "等待手机 12306 扫码...") }
                        1 -> _qrState.update { it.copy(statusCode = 1, statusMessage = "已扫码，请在手机上点击「确认登录」") }
                        2 -> {
                            _qrState.update { it.copy(statusCode = 2, statusMessage = "登录成功，正在同步乘车人...", isPolling = false) }
                            val loginRes = repo.completeLoginAndSyncPassengers("12306扫码登录")
                            loginRes.onSuccess { sess ->
                                postToast("欢迎 ${sess.username}，已同步 ${sess.passengerCount} 位乘车人")
                                dismissLoginSheet()
                            }.onFailure { err ->
                                _qrState.update { it.copy(statusMessage = "鉴权失败：${err.message}") }
                            }
                            return@launch
                        }
                        3 -> {
                            _qrState.update { it.copy(statusCode = 3, isPolling = false, statusMessage = "二维码已过期，请点击刷新") }
                            return@launch
                        }
                        else -> _qrState.update { it.copy(statusMessage = msg) }
                    }
                }.onFailure { err ->
                    _qrState.update { it.copy(statusMessage = err.message ?: "状态轮询异常") }
                }
            }
        }
    }

    fun onWebLoginCompleted() {
        _webViewOverlay.value = null
        viewModelScope.launch {
            _isSyncingPassengers.value = true
            val res = repo.completeLoginAndSyncPassengers("官方网页登录")
            res.onSuccess { sess ->
                postToast("登录成功：${sess.username}，已自动获取 ${sess.passengerCount} 位乘车人")
                dismissLoginSheet()
            }.onFailure { err ->
                postToast("暂未检测到有效登录态：${err.message}")
            }
            _isSyncingPassengers.value = false
        }
    }

    fun syncPassengersNow() {
        viewModelScope.launch {
            _isSyncingPassengers.value = true
            repo.syncPassengersFrom12306()
                .onSuccess { list -> postToast("已同步 ${list.size} 位 12306 乘车人") }
                .onFailure { err -> postToast(err.message ?: "同步乘车人失败") }
            _isSyncingPassengers.value = false
        }
    }

    fun logoutAccount() {
        viewModelScope.launch {
            repo.logout()
            _pendingOrders.value = emptyList()
            postToast("已安全退出 12306 登录并清除会话")
        }
    }

    fun togglePassengerSelected(id: String, selected: Boolean) {
        viewModelScope.launch {
            repo.togglePassengerSelected(id, selected)
        }
    }

    fun addLocalPassenger(name: String, idNo: String, mobile: String, typeName: String) {
        val typeCode = when (typeName) {
            "学生" -> "3"
            "儿童" -> "2"
            else -> "1"
        }
        viewModelScope.launch {
            repo.saveLocalPassenger(
                Passenger(
                    id = "local_${System.currentTimeMillis()}",
                    name = name.trim(),
                    idTypeCode = "1",
                    idTypeName = "中国居民身份证",
                    idNo = idNo.trim().uppercase(),
                    mobileNo = mobile.trim(),
                    passengerType = typeCode,
                    passengerTypeName = typeName,
                    allEncStr = "",
                    isDefaultSelected = true,
                    isFrom12306 = false,
                )
            )
            postToast("已保存本地乘车人（仅保存在本机）")
        }
    }

    fun deletePassenger(id: String) {
        viewModelScope.launch {
            repo.deletePassenger(id)
        }
    }

    // --- Direct Booking Flow ---

    fun openBookingForTrain(train: TrainInfo) {
        _trainDetail.value = null
        _bookingProgress.value = null
        _bookingTargetTrain.value = train
    }

    fun dismissBookingSheet() {
        _bookingTargetTrain.value = null
        _bookingProgress.value = null
    }

    fun submitBookingOrder(
        train: TrainInfo,
        seatType: SeatType,
        selectedPassengers: List<Passenger>,
        chooseSeats: String,
    ) {
        viewModelScope.launch {
            repo.executeBookingPipeline(
                train = train,
                seatType = seatType,
                selectedPassengers = selectedPassengers,
                chooseSeats = chooseSeats,
            ) { progress ->
                _bookingProgress.value = progress
            }
            if (_bookingProgress.value?.succeeded == true) {
                refreshPendingOrders()
            }
        }
    }

    // --- Pending Orders ---

    fun refreshPendingOrders() {
        viewModelScope.launch {
            _ordersLoading.value = true
            _ordersError.value = null
            repo.fetchPendingOrders()
                .onSuccess { list ->
                    _pendingOrders.value = list
                }
                .onFailure { err ->
                    _ordersError.value = err.message ?: "未完成订单查询失败"
                }
            _ordersLoading.value = false
        }
    }

    // --- Official WebView Overlay ---

    fun openOfficialWebView(url: String, title: String, isLoginFlow: Boolean = false) {
        _webViewOverlay.value = WebViewOverlayState(url = url, title = title, isLoginFlow = isLoginFlow)
    }

    fun closeOfficialWebView() {
        _webViewOverlay.value = null
    }

    fun openOfficialLoginWebView() {
        openOfficialWebView(Rail12306Api.OFFICIAL_LOGIN_URL, "12306 官方账号登录", isLoginFlow = true)
    }

    // --- Monitor Tasks ---

    fun openCreateTaskForTrain(train: TrainInfo) {
        _trainDetail.value = null
        _showCreateTaskForTrain.value = train
    }

    fun dismissCreateTaskForTrain() {
        _showCreateTaskForTrain.value = null
    }

    fun openBlankCreateTask() {
        _showBlankCreateTaskDialog.value = true
    }

    fun dismissBlankCreateTask() {
        _showBlankCreateTaskDialog.value = false
    }

    fun createMonitorTask(
        fromName: String,
        fromCode: String,
        toName: String,
        toCode: String,
        trainDate: String,
        trainCodes: List<String>,
        seatTypes: List<SeatType>,
        selectedPassengers: List<Passenger>,
        intervalSeconds: Int,
        autoSubmit: Boolean,
        releaseTimeMillis: Long = 0L,
    ) {
        viewModelScope.launch {
            val task = MonitorTask(
                fromStationName = fromName,
                fromStationCode = fromCode,
                toStationName = toName,
                toStationCode = toCode,
                trainDate = trainDate,
                targetTrainCodes = trainCodes,
                targetSeatTypes = seatTypes,
                passengerIds = selectedPassengers.map { it.id },
                passengerNames = selectedPassengers.map { it.name },
                intervalSeconds = intervalSeconds,
                autoSubmit = autoSubmit,
                releaseTimeMillis = releaseTimeMillis,
                isActive = true,
                status = "监控运行中",
            )
            repo.createMonitorTask(task)
            TicketMonitorService.start(app)
            _showCreateTaskForTrain.value = null
            _showBlankCreateTaskDialog.value = false
            _currentTab.value = AppTab.MONITOR
            postToast("已启动抢票监控任务，发现余票将立即震动提醒")
        }
    }

    fun toggleMonitorTask(task: MonitorTask) {
        viewModelScope.launch {
            val nextActive = !task.isActive
            repo.setMonitorTaskActive(task.id, nextActive, if (nextActive) "监控运行中" else "已暂停")
            if (nextActive) {
                TicketMonitorService.start(app)
            } else if (repo.getActiveTasksSnapshot().isEmpty()) {
                TicketMonitorService.stop(app)
            }
        }
    }

    fun deleteMonitorTask(task: MonitorTask) {
        viewModelScope.launch {
            repo.deleteMonitorTask(task.id)
            if (repo.getActiveTasksSnapshot().isEmpty()) {
                TicketMonitorService.stop(app)
            }
            postToast("已删除监控任务")
        }
    }

    fun clearMonitorLogs() {
        viewModelScope.launch { repo.clearMonitorLogs() }
    }

    fun clearBookingLogs() {
        viewModelScope.launch { repo.clearBookingLogs() }
    }

    fun updatePollingInterval(seconds: Int) {
        viewModelScope.launch { repo.savePollingInterval(seconds) }
    }

    fun updateAlertSettings(sound: Boolean, vibrate: Boolean) {
        viewModelScope.launch { repo.saveAlertSettings(sound, vibrate) }
    }
}
