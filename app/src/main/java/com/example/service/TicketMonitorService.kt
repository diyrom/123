package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.RailGrabApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground dataSync service that polls active 12306 monitor tasks on schedule
 * and sends a high-priority local notification the instant matching seats appear.
 */
class TicketMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildMonitorNotification(
            this,
            "12306 余票监控运行中",
            "正在按设定间隔轮询 kyfw.12306.cn",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID_MONITOR,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID_MONITOR, notification)
        }

        if (pollJob?.isActive != true) {
            startPollingLoop()
        }
        return START_STICKY
    }

    private fun startPollingLoop() {
        val repo = (application as RailGrabApp).container.repository
        val lastCheckedByTask = mutableMapOf<Long, Long>()

        pollJob = scope.launch {
            while (isActive) {
                val activeTasks = repo.getActiveTasksSnapshot()
                if (activeTasks.isEmpty()) {
                    stopSelf()
                    break
                }
                val prefs = repo.prefs.first()
                val now = System.currentTimeMillis()
                var nextSleepMs = 3_000L

                for (task in activeTasks) {
                    val last = lastCheckedByTask[task.id] ?: 0L
                    val intervalMs = (task.intervalSeconds.coerceAtLeast(3)) * 1000L
                    if (now - last < intervalMs) {
                        val remaining = intervalMs - (now - last)
                        if (remaining < nextSleepMs) nextSleepMs = remaining
                        continue
                    }

                    // If scheduled for a future release time more than 15s away, update countdown status
                    if (task.releaseTimeMillis > now + 15_000L) {
                        val diffSec = (task.releaseTimeMillis - now) / 1000L
                        repo.recordMonitorCheck(
                            id = task.id,
                            latencyMs = 0,
                            status = "等待开售 (${diffSec}s)",
                            matchedInfo = "",
                            level = "INFO",
                            logMessage = "距开售还有 ${diffSec} 秒，暂未发起余票请求",
                        )
                        lastCheckedByTask[task.id] = now
                        continue
                    }

                    lastCheckedByTask[task.id] = now
                    val result = repo.queryTrains(
                        fromName = task.fromStationName,
                        fromCode = task.fromStationCode,
                        toName = task.toStationName,
                        toCode = task.toStationCode,
                        trainDate = task.trainDate,
                        recordHistory = false,
                    )

                    result.onSuccess { (trains, latency) ->
                        val matched = trains.filter { train ->
                            val trainOk = task.targetTrainCodes.isEmpty() || train.trainCode in task.targetTrainCodes
                            val seatOk = train.seats.any { seat ->
                                (task.targetSeatTypes.isEmpty() || seat.seatType in task.targetSeatTypes) && seat.isAvailable
                            }
                            trainOk && seatOk
                        }

                        if (matched.isNotEmpty()) {
                            val summary = matched.take(3).joinToString("；") { train ->
                                val avail = train.seats
                                    .filter { (task.targetSeatTypes.isEmpty() || it.seatType in task.targetSeatTypes) && it.isAvailable }
                                    .joinToString(",") { "${it.seatType.shortLabel}:${it.rawText}" }
                                "${train.trainCode}($avail)"
                            }
                            repo.recordMonitorCheck(
                                id = task.id,
                                latencyMs = latency,
                                status = "发现余票！",
                                matchedInfo = summary,
                                level = "FOUND",
                                logMessage = "发现符合条件余票：$summary",
                            )
                            NotificationHelper.notifyTicketAlert(
                                context = this@TicketMonitorService,
                                notificationId = 2000 + task.id.toInt(),
                                title = "发现余票：${task.fromStationName} → ${task.toStationName}",
                                content = "$summary\n请点击立即确认并提交12306订单",
                                enableSound = prefs.enableSoundAlert,
                                enableVibrate = prefs.enableVibrateAlert,
                            )

                            // If user explicitly enabled auto-submit and is logged in with passengers, attempt booking pipeline
                            if (task.autoSubmit && repo.session.value.isLoggedIn && task.passengerIds.isNotEmpty()) {
                                val allPassengers = repo.getAllPassengersSnapshot()
                                val chosenPassengers = allPassengers.filter { it.id in task.passengerIds }
                                val targetTrain = matched.first()
                                val targetSeat = targetTrain.seats.firstOrNull {
                                    (task.targetSeatTypes.isEmpty() || it.seatType in task.targetSeatTypes) && it.isAvailable
                                }?.seatType
                                if (chosenPassengers.isNotEmpty() && targetSeat != null) {
                                    val progress = repo.executeBookingPipeline(targetTrain, targetSeat, chosenPassengers) {}
                                    if (progress.succeeded && progress.orderId != null) {
                                        repo.setMonitorTaskActive(task.id, false, "占座成功: ${progress.orderId}")
                                        NotificationHelper.notifyTicketAlert(
                                            context = this@TicketMonitorService,
                                            notificationId = 3000 + task.id.toInt(),
                                            title = "抢票占座成功！订单号 ${progress.orderId}",
                                            content = "${targetTrain.trainCode} ${targetSeat.label}，请立即前往12306完成支付",
                                            enableSound = prefs.enableSoundAlert,
                                            enableVibrate = prefs.enableVibrateAlert,
                                        )
                                    } else {
                                        repo.appendMonitorLog(
                                            task.id,
                                            "WARN",
                                            "自动下单未完成：${progress.errorMessage ?: "请手动前往官方12306完成"}",
                                        )
                                    }
                                }
                            }
                        } else {
                            repo.recordMonitorCheck(
                                id = task.id,
                                latencyMs = latency,
                                status = "监控中 · 暂无余票",
                                matchedInfo = "",
                                level = "INFO",
                                logMessage = "查询成功，共 ${trains.size} 趟车次，暂不符合目标条件",
                            )
                        }
                    }.onFailure { err ->
                        repo.recordMonitorCheck(
                            id = task.id,
                            latencyMs = 0,
                            status = "查询重试中",
                            matchedInfo = "",
                            level = "WARN",
                            logMessage = "12306 接口返回异常：${err.message ?: "网络超时"}",
                        )
                    }
                }
                delay(nextSleepMs.coerceIn(1_500L, 5_000L))
            }
        }
    }

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, TicketMonitorService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TicketMonitorService::class.java).setAction(ACTION_STOP)
            context.stopService(intent)
        }
    }
}
