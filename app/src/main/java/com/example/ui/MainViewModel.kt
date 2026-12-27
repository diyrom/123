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
import com.example.service.NotificationHelper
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

data class SelfTestStep(
    val label: String,
    val status: String, // "PENDING", "RUNNING", "OK", "WARN", "FAIL"
    val detail: String,
    val isSimulated: Boolean = false,
)

data class SelfTestState(
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val allLiveChecksPassed: Boolean = false,
    val steps: List<SelfTestStep> = emptyList(),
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

    private val _selfTestState = MutableStateFlow(SelfTestState())
    val selfTestState: StateFlow<SelfTestState> = _selfTestState.asStateFlow()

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
            val finalProgress = _bookingProgress.value
            if (finalProgress?.succeeded == true && !finalProgress.orderId.isNullOrBlank()) {
                if (prefs.value.enableCallAlert) {
                    NotificationHelper.triggerIncomingCallAlert(
                        context = app,
                        orderId = finalProgress.orderId,
                        trainCode = train.trainCode,
                        routeSummary = "${train.fromStationName} 到 ${train.toStationName}",
                        seatLabel = seatType.label,
                        passengerSummary = selectedPassengers.joinToString("、") { it.name },
                        isDrill = false,
                        launchImmediately = true,
                    )
                }
                refreshPendingOrders()
            }
        }
    }

    // --- Live Self-Test & Full-Flow Simulation Drill ---

    fun runGrabSelfTestAndDrill() {
        if (_selfTestState.value.isRunning) return
        viewModelScope.launch {
            val steps = mutableListOf<SelfTestStep>()
            fun push(step: SelfTestStep, running: Boolean = true, done: Boolean = false, liveOk: Boolean = false) {
                steps.add(step)
                _selfTestState.value = SelfTestState(
                    isRunning = running,
                    isFinished = done,
                    allLiveChecksPassed = liveOk,
                    steps = steps.toList(),
                )
            }

            _selfTestState.value = SelfTestState(isRunning = true, steps = emptyList())
            val qs = _queryState.value
            val from = qs.fromStation
            val to = qs.toStation
            val date = qs.selectedDate
            var liveOkCount = 0

            // Real Check 1: Beijing clock sync from kyfw.12306.cn
            val t0 = System.currentTimeMillis()
            val offsetMs = repo.api.fetchServerClockOffsetMs()
            val clockLatency = System.currentTimeMillis() - t0
            push(
                SelfTestStep(
                    label = "1. 北京时间校时 (kyfw.12306.cn)",
                    status = "OK",
                    detail = "时钟偏差 ${offsetMs}ms · 耗时 ${clockLatency}ms",
                )
            )
            liveOkCount++

            // Real Check 2: 12306 session checkUser
            val loggedIn = repo.verifyExistingSession()
            if (loggedIn) {
                push(
                    SelfTestStep(
                        label = "2. 12306 登录会话校验 (checkUser)",
                        status = "OK",
                        detail = "会话有效：${session.value.username}",
                    )
                )
                liveOkCount++
            } else {
                push(
                    SelfTestStep(
                        label = "2. 12306 登录会话校验 (checkUser)",
                        status = "WARN",
                        detail = "当前会话未登录或已过期，真实自动下单需先在「我的」登录12306",
                    )
                )
            }

            // Real Check 3: Passengers & allEncStr check
            val paxList = if (loggedIn) {
                repo.syncPassengersFrom12306().getOrElse { repo.getAllPassengersSnapshot() }
            } else {
                repo.getAllPassengersSnapshot()
            }
            val syncedPax = paxList.filter { it.isFrom12306 && it.allEncStr.isNotBlank() }
            if (syncedPax.isNotEmpty()) {
                push(
                    SelfTestStep(
                        label = "3. 乘车人加密令牌 (getPassengerDTOs)",
                        status = "OK",
                        detail = "已获取 ${syncedPax.size} 位带 allEncStr 的真实乘车人",
                    )
                )
                liveOkCount++
            } else {
                push(
                    SelfTestStep(
                        label = "3. 乘车人加密令牌 (getPassengerDTOs)",
                        status = "WARN",
                        detail = "暂无带加密令牌的官方乘车人（登录后会自动同步）",
                    )
                )
            }

            // Real Check 4: Live leftTicket API test
            val queryRes = repo.queryTrains(
                fromName = from.name,
                fromCode = from.telecode,
                toName = to.name,
                toCode = to.telecode,
                trainDate = date,
                recordHistory = false,
            )
            var drillTrainCode = "G1"
            queryRes.onSuccess { (trains, lat) ->
                if (trains.isNotEmpty()) {
                    drillTrainCode = trains.first().trainCode
                }
                push(
                    SelfTestStep(
                        label = "4. 余票查询接口连通性 (leftTicket)",
                        status = "OK",
                        detail = "${from.name}→${to.name} 实时返回 ${trains.size} 趟车次 (${lat}ms)",
                    )
                )
                liveOkCount++
            }.onFailure { err ->
                push(
                    SelfTestStep(
                        label = "4. 余票查询接口连通性 (leftTicket)",
                        status = "FAIL",
                        detail = err.message ?: "无法连接 kyfw.12306.cn",
                    )
                )
            }

            // Simulated Drill Steps (explicitly labeled as drill, zero real orders submitted!)
            val drillPaxName = syncedPax.firstOrNull()?.name ?: paxList.firstOrNull()?.name ?: "模拟乘车人"
            val drillRoute = "${from.name} 到 ${to.name}"
            delay(450)
            push(
                SelfTestStep(
                    label = "5. [演练] 模拟命中开售余票",
                    status = "OK",
                    detail = "$drillTrainCode 二等座有票（不会真实提交订单）",
                    isSimulated = true,
                )
            )
            delay(450)
            push(
                SelfTestStep(
                    label = "6. [演练] 构造 submitOrderRequest / initDc / checkOrderInfo",
                    status = "OK",
                    detail = "已按 12306 报文格式完成 $drillPaxName 演练校验",
                    isSimulated = true,
                )
            )
            delay(450)
            val demoOrderId = "E12306DRILL"
            push(
                SelfTestStep(
                    label = "7. [演练] 模拟出票成功并触发虚拟来电",
                    status = "OK",
                    detail = "演练订单号 $demoOrderId，即将弹出真实全屏来电提醒！",
                    isSimulated = true,
                ),
                running = false,
                done = true,
                liveOk = liveOkCount >= 4,
            )

            repo.appendBookingStepLog(
                trainCode = drillTrainCode,
                routeSummary = "$drillRoute ($date) [演练]",
                stepName = "全链路演练",
                succeeded = true,
                detail = "真实自检通过 $liveOkCount/4 项；已模拟占座并触发虚拟来电提醒（非真实订单）",
            )

            delay(500)
            NotificationHelper.triggerIncomingCallAlert(
                context = app,
                orderId = demoOrderId,
                trainCode = drillTrainCode,
                routeSummary = drillRoute,
                seatLabel = "二等座",
                passengerSummary = drillPaxName,
                isDrill = true,
                launchImmediately = true,
            )
        }
    }

    fun triggerTestCallAlert() {
        val qs = _queryState.value
        val pax = passengers.value.firstOrNull { it.isDefaultSelected }?.name
            ?: passengers.value.firstOrNull()?.name
            ?: "测试乘车人"
        NotificationHelper.triggerIncomingCallAlert(
            context = app,
            orderId = "E12306DEMO",
            trainCode = "G1",
            routeSummary = "${qs.fromStation.name} 到 ${qs.toStation.name}",
            seatLabel = "二等座",
            passengerSummary = pax,
            isDrill = true,
            launchImmediately = true,
        )
    }

    fun updateCallAlertSetting(enabled: Boolean) {
        viewModelScope.launch { repo.saveCallAlertSetting(enabled) }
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
