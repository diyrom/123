package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.LoginSession
import com.example.data.model.MonitorLog
import com.example.data.model.MonitorTask
import com.example.data.model.Passenger
import com.example.data.model.SeatType
import com.example.data.model.Station
import com.example.data.model.TrainInfo
import com.example.ui.SelfTestState
import com.example.ui.SelfTestStep
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PlatformAmber
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TrackEmerald
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    tasks: List<MonitorTask>,
    logs: List<MonitorLog>,
    passengers: List<Passenger>,
    session: LoginSession,
    defaultIntervalSeconds: Int,
    selfTestState: SelfTestState,
    onRunSelfTest: () -> Unit,
    onTestCallAlert: () -> Unit,
    onToggleTask: (MonitorTask) -> Unit,
    onDeleteTask: (MonitorTask) -> Unit,
    onClearLogs: () -> Unit,
    onOpenNewTaskDialog: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    var showLogs by remember { mutableStateOf(true) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowMs = System.currentTimeMillis()
        }
    }

    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_tasks) else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewTaskDialog,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_monitor_task"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "新建抢票监控任务")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("余票监控与抢票", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "后台前台服务持续轮询 · 发现余票立即震动提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusBadge(
                        text = "${tasks.count { it.isActive }} 运行中",
                        tone = if (tasks.any { it.isActive }) BadgeTone.SUCCESS else BadgeTone.NEUTRAL,
                    )
                }
            }

            item {
                SelfTestDrillCard(
                    state = selfTestState,
                    onRunSelfTest = onRunSelfTest,
                    onTestCallAlert = onTestCallAlert,
                )
            }

            if (!session.isLoggedIn && tasks.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("未登录 12306 账号", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "当前仅可监控余票并提醒；登录后可同步乘车人并启用自动下单",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = onOpenLogin) { Text("去登录") }
                        }
                    }
                }
            }

            if (tasks.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AsyncImage(
                                model = R.drawable.img_empty_tasks,
                                contentDescription = "暂无抢票监控任务插图",
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .aspectRatio(4f / 3f),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("还没有正在监控的抢票任务", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "可在「车票」结果页点击任意车次的「余票抢票」，或点右下角 + 创建自定义蹲票/开售监控任务。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onOpenNewTaskDialog) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("创建监控任务")
                            }
                        }
                    }
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    MonitorTaskCard(
                        task = task,
                        nowMs = nowMs,
                        onToggle = { onToggleTask(task) },
                        onDelete = { onDeleteTask(task) },
                    )
                }
            }

            // Real-time Monitor Console Log Section
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLogs = !showLogs },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    Icons.Outlined.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("实时监控日志 (${logs.size})", style = MaterialTheme.typography.titleSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (logs.isNotEmpty()) {
                                    TextButton(onClick = onClearLogs) { Text("清空") }
                                }
                                Text(
                                    if (showLogs) "收起" else "展开",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        if (showLogs) {
                            Spacer(Modifier.height(6.dp))
                            if (logs.isEmpty()) {
                                Text(
                                    "任务启动后，每一次 kyfw.12306.cn 请求延迟与余票匹配结果都会记录在这里。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                logs.take(20).forEach { log ->
                                    val dotColor = when (log.level) {
                                        "FOUND" -> TrackEmerald
                                        "WARN" -> PlatformAmber
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            formatTimestampShort(log.timestamp),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(64.dp),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 5.dp, end = 6.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                        Text(
                                            buildString {
                                                append(log.message)
                                                if (log.latencyMs > 0) append(" (${log.latencyMs}ms)")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (log.level == "FOUND") TrackEmerald else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (log.level == "FOUND") FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfTestDrillCard(
    state: SelfTestState,
    onRunSelfTest: () -> Unit,
    onTestCallAlert: () -> Unit,
) {
    val hasFail = state.steps.any { it.status == "FAIL" }
    val badgeTone = when {
        state.isRunning -> BadgeTone.INFO
        state.isFinished && !hasFail && state.allLiveChecksPassed -> BadgeTone.SUCCESS
        state.isFinished && hasFail -> BadgeTone.DANGER
        state.isFinished -> BadgeTone.WARNING
        else -> BadgeTone.NEUTRAL
    }
    val badgeText = when {
        state.isRunning -> "检测中"
        state.isFinished && state.allLiveChecksPassed -> "就绪"
        state.isFinished && hasFail -> "有异常"
        state.isFinished -> "需关注"
        else -> "未检测"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("self_test_drill_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Rounded.FactCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("抢票全链路自检与模拟演练", style = MaterialTheme.typography.titleSmall)
                }
                StatusBadge(text = badgeText, tone = badgeTone)
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "前4步调用真实12306接口检测，后3步演练出票并弹出真实来电（不产生真实订单）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onRunSelfTest,
                    enabled = !state.isRunning,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("run_self_test_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    if (state.isRunning) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("正在检测...")
                    } else {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("运行自检与演练")
                    }
                }
                OutlinedButton(
                    onClick = onTestCallAlert,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_call_alert_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("测试虚拟来电")
                }
            }

            if (state.steps.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.steps.forEach { step ->
                        SelfTestStepRow(step)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfTestStepRow(step: SelfTestStep) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (step.status) {
                "RUNNING" -> CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                "OK" -> Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "通过",
                    tint = TrackEmerald,
                    modifier = Modifier.size(16.dp),
                )
                "WARN" -> Icon(
                    Icons.Rounded.Warning,
                    contentDescription = "警告",
                    tint = PlatformAmber,
                    modifier = Modifier.size(16.dp),
                )
                "FAIL" -> Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = "失败",
                    tint = SignalCrimson,
                    modifier = Modifier.size(16.dp),
                )
                else -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    step.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (step.isSimulated) {
                    StatusBadge(text = "演练", tone = BadgeTone.INFO)
                }
            }
            if (step.detail.isNotBlank()) {
                Text(
                    step.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (step.status) {
                        "FAIL" -> SignalCrimson
                        "WARN" -> PlatformAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonitorTaskCard(
    task: MonitorTask,
    nowMs: Long,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val countdownText = if (task.releaseTimeMillis > nowMs) {
        "距开售 ${formatCountdown(task.releaseTimeMillis - nowMs)}"
    } else null

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (task.status.contains("发现余票")) TrackEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monitor_task_${task.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    task.status.contains("发现余票") -> TrackEmerald
                                    task.isActive -> SignalCrimson
                                    else -> Color.Gray
                                }
                            ),
                    )
                    Text(
                        "${task.fromStationName} → ${task.toStationName}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                StatusBadge(
                    text = task.status,
                    tone = when {
                        task.status.contains("发现余票") || task.status.contains("成功") -> BadgeTone.SUCCESS
                        task.isActive -> BadgeTone.INFO
                        else -> BadgeTone.NEUTRAL
                    },
                )
            }

            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusBadge(task.trainDate, BadgeTone.NEUTRAL)
                StatusBadge("每 ${task.intervalSeconds}s", BadgeTone.INFO)
                if (task.autoSubmit) {
                    StatusBadge("自动尝试提交", BadgeTone.WARNING)
                }
                if (countdownText != null) {
                    StatusBadge(countdownText, BadgeTone.DANGER)
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                buildString {
                    append("目标车次：")
                    append(if (task.targetTrainCodes.isEmpty()) "不限车次" else task.targetTrainCodes.joinToString("、"))
                    append("  |  席别：")
                    append(if (task.targetSeatTypes.isEmpty()) "不限" else task.targetSeatTypes.joinToString("、") { it.shortLabel })
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (task.passengerNames.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "绑定乘车人：${task.passengerNames.joinToString("、")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (task.lastMatchedInfo.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TrackEmerald.copy(alpha = 0.1f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = TrackEmerald, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        task.lastMatchedInfo,
                        style = MaterialTheme.typography.labelMedium,
                        color = TrackEmerald,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        "已查 ${task.attemptCount} 次 · 最近 ${formatTimestampShort(task.lastCheckTime)}",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(onClick = onToggle, modifier = Modifier.testTag("toggle_task_${task.id}")) {
                        Icon(
                            if (task.isActive) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (task.isActive) "暂停监控" else "启动监控",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_task_${task.id}")) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "删除监控",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateMonitorTaskDialog(
    initialTrain: TrainInfo?,
    defaultFrom: Station,
    defaultTo: Station,
    defaultDate: String,
    defaultInterval: Int,
    passengers: List<Passenger>,
    isLoggedIn: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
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
        releaseTimeMillis: Long,
    ) -> Unit,
) {
    val fromName = initialTrain?.fromStationName ?: defaultFrom.name
    val fromCode = initialTrain?.fromStationCode ?: defaultFrom.telecode
    val toName = initialTrain?.toStationName ?: defaultTo.name
    val toCode = initialTrain?.toStationCode ?: defaultTo.telecode
    val trainDate = initialTrain?.trainDate ?: defaultDate

    var trainCodesInput by remember { mutableStateOf(initialTrain?.trainCode.orEmpty()) }
    var intervalSec by remember { mutableStateOf(defaultInterval.coerceIn(5, 60)) }
    var autoSubmit by remember { mutableStateOf(false) }
    var enableScheduledBurst by remember { mutableStateOf(initialTrain?.isNotYetOnSale == true) }
    var saleDayOffset by remember { mutableStateOf(0) } // 0 = 今天, 1 = 明天
    var selectedSaleHourMin by remember {
        mutableStateOf(defaultFrom.saleOpenTime.takeIf { it.contains(":") } ?: "10:00")
    }

    val selectedSeats = remember {
        mutableStateListOf<SeatType>().apply {
            add(SeatType.SECOND)
            if (initialTrain?.seats?.any { it.seatType == SeatType.FIRST } == true) add(SeatType.FIRST)
        }
    }
    val selectedPassengerIds = remember(passengers) {
        mutableStateListOf<String>().apply {
            passengers.filter { it.isDefaultSelected }.forEach { add(it.id) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("创建抢票监控任务") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "$fromName → $toName · $trainDate",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedTextField(
                    value = trainCodesInput,
                    onValueChange = { trainCodesInput = it.uppercase() },
                    label = { Text("目标车次（逗号分隔，留空监控全部）") },
                    placeholder = { Text("如 G1,G3,D31") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("目标席别", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(SeatType.SECOND, SeatType.FIRST, SeatType.BUSINESS, SeatType.SOFT_SLEEPER, SeatType.HARD_SLEEPER, SeatType.HARD_SEAT, SeatType.NO_SEAT).forEach { seat ->
                        val picked = seat in selectedSeats
                        FilterChip(
                            selected = picked,
                            onClick = { if (picked) selectedSeats.remove(seat) else selectedSeats.add(seat) },
                            label = { Text(seat.shortLabel) },
                        )
                    }
                }

                Text("轮询间隔", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = intervalSec == sec,
                            onClick = { intervalSec = sec },
                            label = { Text("${sec}s") },
                        )
                    }
                }

                if (passengers.isNotEmpty()) {
                    Text("绑定乘车人（用于发现余票时快速提交）", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        passengers.forEach { p ->
                            val picked = p.id in selectedPassengerIds
                            FilterChip(
                                selected = picked,
                                onClick = { if (picked) selectedPassengerIds.remove(p.id) else selectedPassengerIds.add(p.id) },
                                label = { Text(p.name) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("定时开售冲刺（北京时间）", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "开售前 35s 自动预热，前 2s 起冲刺 5 分钟（1.5s/次）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enableScheduledBurst,
                        onCheckedChange = { enableScheduledBurst = it },
                    )
                }

                if (enableScheduledBurst) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = saleDayOffset == 0,
                            onClick = { saleDayOffset = 0 },
                            label = { Text("今天") },
                        )
                        FilterChip(
                            selected = saleDayOffset == 1,
                            onClick = { saleDayOffset = 1 },
                            label = { Text("明天") },
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("08:00", "09:00", "10:00", "11:00", "12:30", "13:30", "14:00", "15:00", "16:00", "17:00").forEach { hm ->
                            FilterChip(
                                selected = selectedSaleHourMin == hm,
                                onClick = { selectedSaleHourMin = hm },
                                label = { Text(hm) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("发现余票自动尝试下单", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (isLoggedIn) "触发时调用官方 confirmPassenger 排队接口" else "需先登录12306账号并同步乘车人",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoSubmit && isLoggedIn,
                        onCheckedChange = { autoSubmit = it },
                        enabled = isLoggedIn && passengers.isNotEmpty(),
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val codes = trainCodesInput.split(",", "，", " ").map { it.trim() }.filter { it.isNotEmpty() }
                    val chosenPassengers = passengers.filter { it.id in selectedPassengerIds }
                    val releaseMs = if (enableScheduledBurst) {
                        val parts = selectedSaleHourMin.split(":")
                        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 10
                        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        val tz = java.util.TimeZone.getTimeZone("Asia/Shanghai")
                        java.util.Calendar.getInstance(tz).apply {
                            add(java.util.Calendar.DAY_OF_YEAR, saleDayOffset)
                            set(java.util.Calendar.HOUR_OF_DAY, hour)
                            set(java.util.Calendar.MINUTE, min)
                            set(java.util.Calendar.SECOND, 0)
                            set(java.util.Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    } else {
                        0L
                    }
                    onConfirm(
                        fromName,
                        fromCode,
                        toName,
                        toCode,
                        trainDate,
                        codes,
                        selectedSeats.toList(),
                        chosenPassengers,
                        intervalSec,
                        autoSubmit && isLoggedIn,
                        releaseMs,
                    )
                },
                modifier = Modifier.testTag("confirm_create_monitor_task"),
            ) {
                Text("启动监控")
            }
        },
    )
}
