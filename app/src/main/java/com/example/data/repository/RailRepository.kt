package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.BookingStepLogEntity
import com.example.data.local.MonitorLogEntity
import com.example.data.local.MonitorTaskEntity
import com.example.data.local.PassengerEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SeedStations
import com.example.data.local.StationEntity
import com.example.data.model.BookingProgress
import com.example.data.model.BookingStepLog
import com.example.data.model.LoginSession
import com.example.data.model.MonitorLog
import com.example.data.model.MonitorTask
import com.example.data.model.Passenger
import com.example.data.model.PendingOrder
import com.example.data.model.SearchHistoryItem
import com.example.data.model.SeatType
import com.example.data.model.Station
import com.example.data.model.TrainInfo
import com.example.data.model.TrainStop
import com.example.data.preferences.UserPrefs
import com.example.data.preferences.UserPrefsRepository
import com.example.data.remote.Rail12306Api
import com.example.data.remote.Rail12306Exception
import com.example.data.remote.Rail12306Parser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

class RailRepository(
    private val db: AppDatabase,
    val api: Rail12306Api,
    private val prefsRepo: UserPrefsRepository,
) {
    private val _session = MutableStateFlow(LoginSession())
    val session: StateFlow<LoginSession> = _session.asStateFlow()

    val prefs: Flow<UserPrefs> = prefsRepo.prefsFlow

    val stations: Flow<List<Station>> = db.stationDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val passengers: Flow<List<Passenger>> = db.passengerDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val monitorTasks: Flow<List<MonitorTask>> = db.monitorTaskDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val monitorLogs: Flow<List<MonitorLog>> = db.monitorLogDao().observeRecent().map { list ->
        list.map {
            MonitorLog(
                id = it.id,
                taskId = it.taskId,
                timestamp = it.timestamp,
                level = it.level,
                message = it.message,
                latencyMs = it.latencyMs,
            )
        }
    }

    val bookingStepLogs: Flow<List<BookingStepLog>> = db.bookingStepLogDao().observeRecent().map { list ->
        list.map {
            BookingStepLog(
                id = it.id,
                trainCode = it.trainCode,
                routeSummary = it.routeSummary,
                timestamp = it.timestamp,
                stepName = it.stepName,
                succeeded = it.succeeded,
                detail = it.detail,
            )
        }
    }

    val searchHistory: Flow<List<SearchHistoryItem>> = db.searchHistoryDao().observeRecent().map { list ->
        list.map {
            SearchHistoryItem(
                fromName = it.fromName,
                fromCode = it.fromCode,
                toName = it.toName,
                toCode = it.toCode,
                timestamp = it.timestamp,
            )
        }
    }

    suspend fun ensureSeedStations() {
        if (db.stationDao().count() < 200) {
            db.stationDao().insertAll(SeedStations.stations.map { it.toEntity() })
        }
    }

    suspend fun stationCount(): Int = db.stationDao().count()

    suspend fun syncStationsFrom12306(): Result<Int> = runCatching {
        val rawJs = api.fetchStationNameJs()
        val parsed = Rail12306Parser.parseStationNameJs(rawJs, SeedStations.saleTimeByCodeOrName)
        if (parsed.isEmpty()) throw Rail12306Exception("未解析到车站数据")
        db.stationDao().insertAll(parsed.map { it.toEntity() })
        parsed.size
    }

    suspend fun queryTrains(
        fromName: String,
        fromCode: String,
        toName: String,
        toCode: String,
        trainDate: String,
        recordHistory: Boolean = true,
    ): Result<Pair<List<TrainInfo>, Long>> {
        val startMs = System.currentTimeMillis()
        return runCatching {
            val raw = api.queryLeftTicketsRaw(trainDate, fromCode, toCode)
            val trains = Rail12306Parser.parseLeftTicketJson(raw, trainDate)
            val latency = System.currentTimeMillis() - startMs
            if (recordHistory) {
                prefsRepo.saveLastRoute(fromName, fromCode, toName, toCode)
                db.searchHistoryDao().upsert(
                    SearchHistoryEntity(
                        routeKey = "${fromCode}_$toCode",
                        fromName = fromName,
                        fromCode = fromCode,
                        toName = toName,
                        toCode = toCode,
                        timestamp = System.currentTimeMillis(),
                    )
                )
            }
            trains to latency
        }
    }

    suspend fun fetchTicketPrices(train: TrainInfo): Result<Map<SeatType, String>> = runCatching {
        val raw = api.queryTicketPriceRaw(
            trainNo = train.trainNo,
            fromStationNo = train.fromStationNo,
            toStationNo = train.toStationNo,
            seatTypes = train.seatTypesRaw,
            trainDate = train.trainDate,
        )
        Rail12306Parser.parsePricesJson(raw)
    }

    suspend fun fetchTrainStops(train: TrainInfo): Result<List<TrainStop>> = runCatching {
        val raw = api.queryStopsRaw(
            trainNo = train.trainNo,
            fromCode = train.fromStationCode,
            toCode = train.toStationCode,
            departDate = train.trainDate,
        )
        Rail12306Parser.parseStopsJson(raw, train.fromStationName, train.toStationName)
    }

    // --- 12306 Authentication & Automatic Passenger Sync ---

    suspend fun requestQrCode(): Result<Pair<String, String>> = runCatching {
        val raw = api.createQrCode()
        val json = JSONObject(raw)
        val resultCode = json.optString("result_code")
        if (resultCode != "0") {
            throw Rail12306Exception(json.optString("result_message", "无法生成12306二维码"), needsWebFallback = true)
        }
        val uuid = json.optString("uuid")
        val image = json.optString("image")
        if (uuid.isBlank() || image.isBlank()) {
            throw Rail12306Exception("12306 二维码返回数据不完整", needsWebFallback = true)
        }
        uuid to image
    }

    /**
     * Checks QR login status. Returns pair of (resultCode, message).
     * 0: Waiting, 1: Scanned awaiting confirm, 2: Login Success, 3: Expired
     */
    suspend fun checkQrStatus(uuid: String): Result<Pair<Int, String>> = runCatching {
        val raw = api.checkQrCode(uuid)
        val json = JSONObject(raw)
        val code = json.optString("result_code").toIntOrNull() ?: -1
        val msg = json.optString("result_message", "状态未知")
        code to msg
    }

    /**
     * Completes official 12306 uamtk -> uamauthclient handshake and immediately
     * fetches the account's passenger list via getPassengerDTOs.
     */
    suspend fun completeLoginAndSyncPassengers(method: String): Result<LoginSession> = runCatching {
        val uamtkRaw = api.requestUamtk()
        val uamtkJson = JSONObject(uamtkRaw)
        val tk = uamtkJson.optString("newapptk")
        if (uamtkJson.optInt("result_code", -1) != 0 || tk.isBlank()) {
            val msg = uamtkJson.optString("result_message", "未检测到有效的12306登录态")
            throw Rail12306Exception(msg, needsWebFallback = true)
        }

        val authRaw = api.authClientWithToken(tk)
        val authJson = JSONObject(authRaw)
        val username = authJson.optString("username").ifBlank { "12306用户" }
        if (authJson.optInt("result_code", -1) != 0) {
            throw Rail12306Exception(authJson.optString("result_message", "12306 会话鉴权失败"))
        }

        val fetchedPassengers = runCatching { syncPassengersFrom12306Internal() }.getOrElse { emptyList() }
        val newSession = LoginSession(
            isLoggedIn = true,
            username = username,
            lastVerifiedAt = System.currentTimeMillis(),
            loginMethod = method,
            passengerCount = fetchedPassengers.size,
            statusMessage = if (fetchedPassengers.isNotEmpty()) {
                "已登录并同步 ${fetchedPassengers.size} 位乘车人"
            } else {
                "已登录（可点击手动刷新乘车人）"
            },
        )
        _session.value = newSession
        prefsRepo.saveSessionMeta(username, method)
        newSession
    }

    suspend fun verifyExistingSession(): Boolean {
        return try {
            if (!api.cookieJar.hasAuthCookie()) {
                _session.value = LoginSession(isLoggedIn = false, statusMessage = "未登录")
                return false
            }
            val raw = api.checkUser()
            val json = JSONObject(raw)
            val flag = json.optJSONObject("data")?.optBoolean("flag", false) ?: false
            if (flag) {
                val existingCount = db.passengerDao().getAll().count { it.isFrom12306 }
                _session.value = _session.value.copy(
                    isLoggedIn = true,
                    lastVerifiedAt = System.currentTimeMillis(),
                    passengerCount = existingCount,
                    statusMessage = "会话有效",
                )
            } else {
                _session.value = LoginSession(isLoggedIn = false, statusMessage = "会话已过期，请重新登录")
            }
            flag
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncPassengersFrom12306(): Result<List<Passenger>> = runCatching {
        syncPassengersFrom12306Internal()
    }

    private suspend fun syncPassengersFrom12306Internal(): List<Passenger> {
        val raw = api.getPassengerDTOsRaw()
        val parsed = Rail12306Parser.parsePassengersJson(raw)
        if (parsed.isEmpty()) {
            val json = JSONObject(raw)
            val status = json.optBoolean("status", true)
            if (!status) {
                throw Rail12306Exception("12306 返回未登录或会话失效，请重新登录", needsWebFallback = true)
            }
        }
        val existingSelected = db.passengerDao().getAll()
            .filter { it.isDefaultSelected }
            .map { it.id }
            .toSet()

        db.passengerDao().clearSyncedFrom12306()
        val entities = parsed.mapIndexed { idx, p ->
            p.copy(
                isDefaultSelected = if (existingSelected.isNotEmpty()) {
                    p.id in existingSelected
                } else {
                    idx == 0
                }
            ).toEntity()
        }
        db.passengerDao().upsertAll(entities)
        _session.value = _session.value.copy(
            passengerCount = entities.size,
            lastVerifiedAt = System.currentTimeMillis(),
            statusMessage = "已同步 ${entities.size} 位乘车人",
        )
        return entities.map { it.toDomain() }
    }

    suspend fun logout() {
        api.logout()
        db.passengerDao().clearSyncedFrom12306()
        prefsRepo.clearSessionMeta()
        _session.value = LoginSession(isLoggedIn = false, statusMessage = "已退出登录")
    }

    suspend fun togglePassengerSelected(id: String, selected: Boolean) {
        db.passengerDao().setSelected(id, selected)
    }

    suspend fun saveLocalPassenger(passenger: Passenger) {
        db.passengerDao().upsert(passenger.toEntity())
    }

    suspend fun deletePassenger(id: String) {
        db.passengerDao().deleteById(id)
    }

    suspend fun getAllPassengersSnapshot(): List<Passenger> =
        db.passengerDao().getAll().map { it.toDomain() }

    // --- Real 12306 Order Submission Pipeline ---

    suspend fun executeBookingPipeline(
        train: TrainInfo,
        seatType: SeatType,
        selectedPassengers: List<Passenger>,
        chooseSeats: String = "",
        onProgress: (BookingProgress) -> Unit,
    ): BookingProgress {
        val routeSummary = "${train.fromStationName} → ${train.toStationName} (${train.trainDate})"
        val steps = mutableListOf<Pair<String, String>>()

        suspend fun record(step: String, ok: Boolean, detail: String) {
            steps.add(step to if (ok) "成功：$detail" else "失败：$detail")
            db.bookingStepLogDao().insert(
                BookingStepLogEntity(
                    trainCode = train.trainCode,
                    routeSummary = routeSummary,
                    timestamp = System.currentTimeMillis(),
                    stepName = step,
                    succeeded = ok,
                    detail = detail,
                )
            )
            onProgress(
                BookingProgress(
                    isRunning = true,
                    currentStep = step,
                    steps = steps.toList(),
                )
            )
        }

        if (selectedPassengers.isEmpty()) {
            val fail = BookingProgress(
                isRunning = false,
                isFinished = true,
                succeeded = false,
                errorMessage = "请至少选择一位乘车人",
            )
            onProgress(fail)
            return fail
        }

        try {
            // 1. checkUser
            onProgress(BookingProgress(isRunning = true, currentStep = "1/7 校验12306登录态", steps = steps))
            val checkRaw = api.checkUser()
            val checkOk = JSONObject(checkRaw).optJSONObject("data")?.optBoolean("flag", false) ?: false
            if (!checkOk) {
                record("checkUser", false, "登录会话已失效，请重新登录12306账号")
                return BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = "12306 登录会话已失效，请先重新登录",
                    needsWebFallback = true,
                ).also(onProgress)
            }
            record("checkUser", true, "会话有效")

            // 2. submitOrderRequest
            onProgress(BookingProgress(isRunning = true, currentStep = "2/7 提交预下单请求", steps = steps))
            val submitRaw = api.submitOrderRequest(
                secretStr = train.secretStr,
                trainDate = train.trainDate,
                fromName = train.fromStationName,
                toName = train.toStationName,
            )
            val submitJson = JSONObject(submitRaw)
            if (!submitJson.optBoolean("status", false)) {
                val err = submitJson.optJSONArray("messages")?.optString(0)?.takeIf { it.isNotBlank() }
                    ?: "12306 拒绝了预下单请求（可能已售罄、未到起售时间或触发风控）"
                record("submitOrderRequest", false, err)
                return BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = err,
                    needsWebFallback = true,
                ).also(onProgress)
            }
            record("submitOrderRequest", true, "已进入确认乘车人页")

            // 3. initDc
            onProgress(BookingProgress(isRunning = true, currentStep = "3/7 提取防重放令牌 initDc", steps = steps))
            val initHtml = api.initDcHtml()
            val tokens = Rail12306Parser.parseInitDcHtml(initHtml)
            if (tokens == null) {
                record("initDc", false, "未解析到 globalRepeatSubmitToken（可能触发官方风控验证）")
                return BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = "12306 返回了验证页，无法直连解析令牌，建议点下方按钮直接进入已登录的官方网页完成提交。",
                    needsWebFallback = true,
                ).also(onProgress)
            }
            record("initDc", true, "已获取提交令牌")

            val pTicketStr = Rail12306Parser.buildPassengerTicketStr(selectedPassengers, seatType)
            val oldPStr = Rail12306Parser.buildOldPassengerStr(selectedPassengers)

            // 4. checkOrderInfo
            onProgress(BookingProgress(isRunning = true, currentStep = "4/7 校验乘车人与席别", steps = steps))
            val orderInfoRaw = api.checkOrderInfo(pTicketStr, oldPStr, tokens.repeatSubmitToken)
            val orderInfoData = JSONObject(orderInfoRaw).optJSONObject("data")
            val submitStatus = orderInfoData?.optBoolean("submitStatus", false) ?: false
            if (!submitStatus) {
                val err = orderInfoData?.optString("errMsg").orEmpty().ifBlank { "乘车人/席别校验未通过" }
                record("checkOrderInfo", false, err)
                return BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = err,
                    needsWebFallback = true,
                ).also(onProgress)
            }
            record("checkOrderInfo", true, "已校验 ${selectedPassengers.size} 位乘车人 (${seatType.label})")

            // 5. getQueueCount
            onProgress(BookingProgress(isRunning = true, currentStep = "5/7 查询实时排队余票", steps = steps))
            val jsDate = formatJsDate(train.trainDate)
            val queueRaw = api.getQueueCount(
                trainDateJs = jsDate,
                trainNo = tokens.trainNo.ifBlank { train.trainNo },
                stationTrainCode = tokens.stationTrainCode.ifBlank { train.trainCode },
                seatTypeCode = SeatType.bookingCode(seatType),
                fromStationCode = tokens.fromStationTelecode.ifBlank { train.fromStationCode },
                toStationCode = tokens.toStationTelecode.ifBlank { train.toStationCode },
                leftTicketStr = tokens.leftTicketStr,
                purposeCodes = tokens.purposeCodes,
                trainLocation = tokens.trainLocation,
                repeatSubmitToken = tokens.repeatSubmitToken,
            )
            val queueJson = JSONObject(queueRaw)
            val queueData = queueJson.optJSONObject("data")
            val countT = queueData?.optString("countT", "0") ?: "0"
            val ticketStr = queueData?.optString("ticket", "未知") ?: "未知"
            record("getQueueCount", queueJson.optBoolean("status", false), "排队人数 $countT，余票标识 $ticketStr")

            // 6. confirmSingleForQueue
            onProgress(BookingProgress(isRunning = true, currentStep = "6/7 提交出票队列", steps = steps))
            val confirmRaw = api.confirmSingleForQueue(
                passengerTicketStr = pTicketStr,
                oldPassengerStr = oldPStr,
                purposeCodes = tokens.purposeCodes,
                keyCheckIsChange = tokens.keyCheckIsChange,
                leftTicketStr = tokens.leftTicketStr,
                trainLocation = tokens.trainLocation,
                chooseSeats = chooseSeats,
                repeatSubmitToken = tokens.repeatSubmitToken,
            )
            val confirmData = JSONObject(confirmRaw).optJSONObject("data")
            if (confirmData?.optBoolean("submitStatus", false) != true) {
                val err = confirmData?.optString("errMsg").orEmpty().ifBlank { "提交队列失败" }
                record("confirmSingleForQueue", false, err)
                return BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = err,
                    needsWebFallback = true,
                ).also(onProgress)
            }
            record("confirmSingleForQueue", true, "已提交至12306出票队列")

            // 7. queryOrderWaitTime
            onProgress(BookingProgress(isRunning = true, currentStep = "7/7 等待12306分配订单号", steps = steps))
            var orderId: String? = null
            repeat(12) {
                delay(1500)
                val waitRaw = api.queryOrderWaitTime(tokens.repeatSubmitToken)
                val waitData = JSONObject(waitRaw).optJSONObject("data") ?: return@repeat
                val candidateId = waitData.optString("orderId")
                if (candidateId.isNotBlank() && candidateId != "null") {
                    orderId = candidateId
                    return@repeat
                }
                val waitTime = waitData.optInt("waitTime", 0)
                if (waitTime < 0) {
                    val msg = waitData.optString("msg", "出票队列失败")
                    record("queryOrderWaitTime", false, msg)
                    return BookingProgress(
                        isRunning = false,
                        isFinished = true,
                        succeeded = false,
                        steps = steps,
                        errorMessage = msg,
                        needsWebFallback = true,
                    ).also(onProgress)
                }
            }

            return if (!orderId.isNullOrBlank()) {
                record("queryOrderWaitTime", true, "占座成功！订单号 $orderId")
                BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = true,
                    orderId = orderId,
                    steps = steps,
                ).also(onProgress)
            } else {
                record("queryOrderWaitTime", false, "排队超时，请前往「订单」或官方12306核实")
                BookingProgress(
                    isRunning = false,
                    isFinished = true,
                    succeeded = false,
                    steps = steps,
                    errorMessage = "订单仍在12306后台排队，请打开官方订单页查看并支付。",
                    needsWebFallback = true,
                ).also(onProgress)
            }
        } catch (e: Rail12306Exception) {
            record("网络异常", false, e.message ?: "12306 接口调用失败")
            return BookingProgress(
                isRunning = false,
                isFinished = true,
                succeeded = false,
                steps = steps,
                errorMessage = e.message,
                needsWebFallback = e.needsWebFallback,
            ).also(onProgress)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "未知错误"
            record("异常中止", false, msg)
            return BookingProgress(
                isRunning = false,
                isFinished = true,
                succeeded = false,
                steps = steps,
                errorMessage = msg,
                needsWebFallback = true,
            ).also(onProgress)
        }
    }

    suspend fun fetchPendingOrders(): Result<List<PendingOrder>> = runCatching {
        val raw = api.queryMyOrderNoCompleteRaw()
        Rail12306Parser.parsePendingOrdersJson(raw)
    }

    // --- Monitor Tasks & Logs ---

    suspend fun createMonitorTask(task: MonitorTask): Long {
        val id = db.monitorTaskDao().insert(task.toEntity())
        appendMonitorLog(id, "INFO", "已创建监控任务：${task.fromStationName}→${task.toStationName} (${task.trainDate})，每 ${task.intervalSeconds}s 查询")
        return id
    }

    suspend fun setMonitorTaskActive(id: Long, active: Boolean, status: String) {
        db.monitorTaskDao().setActive(id, active, status)
        appendMonitorLog(id, "INFO", if (active) "已启动监控：$status" else "已暂停监控")
    }

    suspend fun recordMonitorCheck(
        id: Long,
        latencyMs: Long,
        status: String,
        matchedInfo: String,
        level: String,
        logMessage: String,
    ) {
        db.monitorTaskDao().recordCheck(
            id = id,
            time = System.currentTimeMillis(),
            latency = latencyMs,
            status = status,
            matched = matchedInfo,
        )
        appendMonitorLog(id, level, logMessage, latencyMs)
    }

    suspend fun getActiveTasksSnapshot(): List<MonitorTask> =
        db.monitorTaskDao().getActiveTasks().map { it.toDomain() }

    suspend fun deleteMonitorTask(id: Long) {
        db.monitorTaskDao().deleteById(id)
        db.monitorLogDao().deleteForTask(id)
    }

    suspend fun appendMonitorLog(taskId: Long, level: String, message: String, latencyMs: Long = 0L) {
        db.monitorLogDao().insert(
            MonitorLogEntity(
                taskId = taskId,
                timestamp = System.currentTimeMillis(),
                level = level,
                message = message,
                latencyMs = latencyMs,
            )
        )
    }

    suspend fun appendBookingStepLog(
        trainCode: String,
        routeSummary: String,
        stepName: String,
        succeeded: Boolean,
        detail: String,
    ) {
        db.bookingStepLogDao().insert(
            BookingStepLogEntity(
                trainCode = trainCode,
                routeSummary = routeSummary,
                timestamp = System.currentTimeMillis(),
                stepName = stepName,
                succeeded = succeeded,
                detail = detail,
            )
        )
    }

    suspend fun clearMonitorLogs() = db.monitorLogDao().clearAll()
    suspend fun clearBookingLogs() = db.bookingStepLogDao().clearAll()

    // --- Preferences ---

    suspend fun savePollingInterval(seconds: Int) = prefsRepo.savePollingInterval(seconds)
    suspend fun saveAlertSettings(sound: Boolean, vibrate: Boolean) = prefsRepo.saveAlertSettings(sound, vibrate)
    suspend fun saveCallAlertSetting(enabled: Boolean) = prefsRepo.saveCallAlertSetting(enabled)

    private fun formatJsDate(yyyyMmDd: String): String = try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(yyyyMmDd)!!
        val out = SimpleDateFormat("EEE MMM dd yyyy '00:00:00 GMT+0800 (中国标准时间)'", Locale.ENGLISH)
        out.format(date)
    } catch (_: Exception) {
        yyyyMmDd
    }

    // --- Mappers ---

    private fun StationEntity.toDomain() = Station(name, telecode, pinyin, initials, city, saleOpenTime, isHot)
    private fun Station.toEntity() = StationEntity(telecode, name, pinyin, initials, city, saleOpenTime, isHot)

    private fun PassengerEntity.toDomain() = Passenger(
        id = id,
        name = name,
        idTypeCode = idTypeCode,
        idTypeName = idTypeName,
        idNo = idNo,
        mobileNo = mobileNo,
        passengerType = passengerType,
        passengerTypeName = passengerTypeName,
        allEncStr = allEncStr,
        isDefaultSelected = isDefaultSelected,
        isFrom12306 = isFrom12306,
    )

    private fun Passenger.toEntity() = PassengerEntity(
        id = id,
        name = name,
        idTypeCode = idTypeCode,
        idTypeName = idTypeName,
        idNo = idNo,
        mobileNo = mobileNo,
        passengerType = passengerType,
        passengerTypeName = passengerTypeName,
        allEncStr = allEncStr,
        isDefaultSelected = isDefaultSelected,
        isFrom12306 = isFrom12306,
    )

    private fun MonitorTaskEntity.toDomain() = MonitorTask(
        id = id,
        fromStationName = fromStationName,
        fromStationCode = fromStationCode,
        toStationName = toStationName,
        toStationCode = toStationCode,
        trainDate = trainDate,
        targetTrainCodes = targetTrainCodesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        targetSeatTypes = targetSeatCodesCsv.split(",").mapNotNull { SeatType.fromCode(it.trim()) },
        passengerIds = passengerIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        passengerNames = passengerNamesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        intervalSeconds = intervalSeconds,
        autoSubmit = autoSubmit,
        releaseTimeMillis = releaseTimeMillis,
        isActive = isActive,
        status = status,
        attemptCount = attemptCount,
        lastCheckTime = lastCheckTime,
        lastLatencyMs = lastLatencyMs,
        lastMatchedInfo = lastMatchedInfo,
        createdAt = createdAt,
    )

    private fun MonitorTask.toEntity() = MonitorTaskEntity(
        id = id,
        fromStationName = fromStationName,
        fromStationCode = fromStationCode,
        toStationName = toStationName,
        toStationCode = toStationCode,
        trainDate = trainDate,
        targetTrainCodesCsv = targetTrainCodes.joinToString(","),
        targetSeatCodesCsv = targetSeatTypes.joinToString(",") { it.code },
        passengerIdsCsv = passengerIds.joinToString(","),
        passengerNamesCsv = passengerNames.joinToString(","),
        intervalSeconds = intervalSeconds,
        autoSubmit = autoSubmit,
        releaseTimeMillis = releaseTimeMillis,
        isActive = isActive,
        status = status,
        attemptCount = attemptCount,
        lastCheckTime = lastCheckTime,
        lastLatencyMs = lastLatencyMs,
        lastMatchedInfo = lastMatchedInfo,
        createdAt = createdAt,
    )
}
