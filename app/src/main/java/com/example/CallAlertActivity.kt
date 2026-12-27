package com.example

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.NotificationHelper
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RailGrabTheme
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TrackEmerald
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Full-screen incoming virtual phone call activity triggered when a ticket is booked
 * (or during a user-initiated simulation drill). Loops ringtone + vibration until
 * answered, speaks a Chinese TTS announcement, and jumps directly to the payment/order view.
 */
class CallAlertActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var orderId by mutableStateOf("")
    private var trainCode by mutableStateOf("")
    private var routeSummary by mutableStateOf("")
    private var seatLabel by mutableStateOf("")
    private var passengerSummary by mutableStateOf("")
    private var isDrill by mutableStateOf(false)

    private var isAnswered by mutableStateOf(false)
    private var isSpeaking by mutableStateOf(false)
    private var callDurationSec by mutableIntStateOf(0)
    private var ttsStatusText by mutableStateOf("正在准备中文语音播报...")

    private val speechMessage: String
        get() {
            val prefix = if (isDrill) "演练测试提醒！您好，" else "您好！"
            val pax = if (passengerSummary.isNotBlank()) "乘车人$passengerSummary，" else ""
            val end = if (isDrill) {
                "这是模拟抢票成功来电测试。挂断后将跳转订单页面确认演练结果。祝您购票顺利！"
            } else {
                "请立即前往 12306 完成付款，以免订单超时自动取消！挂断电话后将直接为您打开待支付订单页面。"
            }
            return "${prefix}高铁抢票助手通知您：车票已抢票成功！车次 $trainCode，$routeSummary，$seatLabel，$pax 订单号 $orderId。$end"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWake()
        enableEdgeToEdge()
        readExtras(intent)

        tts = TextToSpeech(this, this)
        startRinging()

        setContent {
            RailGrabTheme(darkTheme = true) {
                LaunchedEffect(isAnswered) {
                    if (isAnswered) {
                        while (true) {
                            delay(1000)
                            callDurationSec += 1
                        }
                    }
                }
                IncomingCallScreen(
                    orderId = orderId,
                    trainCode = trainCode,
                    routeSummary = routeSummary,
                    seatLabel = seatLabel,
                    passengerSummary = passengerSummary,
                    isDrill = isDrill,
                    isAnswered = isAnswered,
                    isSpeaking = isSpeaking,
                    callDurationSec = callDurationSec,
                    ttsStatusText = ttsStatusText,
                    transcript = speechMessage,
                    onAnswer = ::answerCall,
                    onReplaySpeech = ::speakAnnouncement,
                    onHangUpAndPay = ::hangUpAndJumpToPayment,
                    onDismissOnly = ::dismissCall,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readExtras(intent)
        if (!isAnswered) {
            stopRinging()
            startRinging()
        }
    }

    private fun readExtras(intent: Intent?) {
        orderId = intent?.getStringExtra(EXTRA_ORDER_ID).orEmpty().ifBlank { "E12306DEMO" }
        trainCode = intent?.getStringExtra(EXTRA_TRAIN_CODE).orEmpty().ifBlank { "G1" }
        routeSummary = intent?.getStringExtra(EXTRA_ROUTE_SUMMARY).orEmpty().ifBlank { "北京南 到 上海虹桥" }
        seatLabel = intent?.getStringExtra(EXTRA_SEAT_LABEL).orEmpty().ifBlank { "二等座" }
        passengerSummary = intent?.getStringExtra(EXTRA_PASSENGER_SUMMARY).orEmpty()
        isDrill = intent?.getBooleanExtra(EXTRA_IS_DRILL, false) ?: false
    }

    private fun configureLockScreenWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallback = tts?.setLanguage(Locale.CHINESE)
                ttsReady = fallback != TextToSpeech.LANG_MISSING_DATA && fallback != TextToSpeech.LANG_NOT_SUPPORTED
            } else {
                ttsReady = true
            }
            tts?.setSpeechRate(1.02f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        isSpeaking = true
                        ttsStatusText = "正在语音播报订单详情..."
                    }
                }

                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        isSpeaking = false
                        ttsStatusText = "播报完成，挂断或点击按钮立即前往支付"
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        isSpeaking = false
                        ttsStatusText = "语音播报受限，请直接查看下方订单文字"
                    }
                }
            })
            if (isAnswered) {
                speakAnnouncement()
            } else {
                ttsStatusText = "接听后将自动语音播报订单"
            }
        } else {
            ttsReady = false
            ttsStatusText = "系统未安装中文语音引擎（仍可查看文字并跳转支付）"
        }
    }

    private fun startRinging() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@CallAlertActivity, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        } catch (_: Throwable) {
            // Device may be silent or ringtone URI inaccessible
        }

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            val pattern = longArrayOf(0, 900, 650, 900, 650)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Throwable) {
        }
    }

    private fun stopRinging() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Throwable) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
        }
    }

    private fun answerCall() {
        if (isAnswered) return
        isAnswered = true
        stopRinging()
        if (ttsReady) {
            speakAnnouncement()
        } else {
            ttsStatusText = "正在启动语音播报，如无声音请查看下方文字"
        }
    }

    private fun speakAnnouncement() {
        if (!ttsReady) {
            ttsStatusText = "系统未就绪中文语音引擎，请直接查看下方订单信息"
            return
        }
        try {
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "rail_call_${System.currentTimeMillis()}")
            }
            tts?.speak(speechMessage, TextToSpeech.QUEUE_FLUSH, params, "rail_call_utt")
        } catch (_: Throwable) {
            ttsStatusText = "语音播报失败，请直接点击前往支付"
        }
    }

    private fun hangUpAndJumpToPayment() {
        stopAllMedia()
        NotificationHelper.cancelIncomingCallNotification(this)

        val km = getSystemService(KeyguardManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km?.isKeyguardLocked == true) {
            km.requestDismissKeyguard(this, null)
        }

        val openMain = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "orders")
            putExtra("open_payment_web", !isDrill)
            putExtra("from_drill_call", isDrill)
        }
        startActivity(openMain)
        finish()
    }

    private fun dismissCall() {
        stopAllMedia()
        NotificationHelper.cancelIncomingCallNotification(this)
        finish()
    }

    private fun stopAllMedia() {
        stopRinging()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        stopAllMedia()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_TRAIN_CODE = "extra_train_code"
        const val EXTRA_ROUTE_SUMMARY = "extra_route_summary"
        const val EXTRA_SEAT_LABEL = "extra_seat_label"
        const val EXTRA_PASSENGER_SUMMARY = "extra_passenger_summary"
        const val EXTRA_IS_DRILL = "extra_is_drill"

        fun createIntent(
            context: Context,
            orderId: String,
            trainCode: String,
            routeSummary: String,
            seatLabel: String,
            passengerSummary: String,
            isDrill: Boolean,
        ): Intent = Intent(context, CallAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ORDER_ID, orderId)
            putExtra(EXTRA_TRAIN_CODE, trainCode)
            putExtra(EXTRA_ROUTE_SUMMARY, routeSummary)
            putExtra(EXTRA_SEAT_LABEL, seatLabel)
            putExtra(EXTRA_PASSENGER_SUMMARY, passengerSummary)
            putExtra(EXTRA_IS_DRILL, isDrill)
        }
    }
}

@Composable
private fun IncomingCallScreen(
    orderId: String,
    trainCode: String,
    routeSummary: String,
    seatLabel: String,
    passengerSummary: String,
    isDrill: Boolean,
    isAnswered: Boolean,
    isSpeaking: Boolean,
    callDurationSec: Int,
    ttsStatusText: String,
    transcript: String,
    onAnswer: () -> Unit,
    onReplaySpeech: () -> Unit,
    onHangUpAndPay: () -> Unit,
    onDismissOnly: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_scale",
    )
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_alpha",
    )

    val timerText = String.format(Locale.US, "%02d:%02d", callDurationSec / 60, callDurationSec % 60)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF06111F),
                        Color(0xFF0F3D6E),
                        Color(0xFF091A30),
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Caller Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDrill) Color(0xFFB45309).copy(alpha = 0.85f) else TrackEmerald.copy(alpha = 0.85f),
                ) {
                    Text(
                        text = if (isDrill) "演练模拟来电 · 非真实订单" else "12306 抢票成功 · 待支付提醒",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = if (isAnswered) "通话中 · $timerText" else "高铁抢票助手来电",
                    fontFamily = if (isAnswered) JetBrainsMono else null,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isAnswered) ttsStatusText else "您的车票已占座成功，请在 10 分钟内付款！",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                )
            }

            // Center Radar Avatar + Order Detail Card (Tapping card jumps straight to payment!)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(148.dp)) {
                    if (!isAnswered || isSpeaking) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    (if (isAnswered) TrackEmerald else Color(0xFF60A5FA))
                                        .copy(alpha = pulseAlpha)
                                ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(102.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF1D62A6), Color(0xFF0A2E54)))
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isAnswered) Icons.Rounded.RecordVoiceOver else Icons.Rounded.Train,
                            contentDescription = "高铁抢票来电图标",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHangUpAndPay() }
                        .testTag("call_order_detail_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "$trainCode  ·  $seatLabel",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = Color.White,
                        )
                        Text(
                            text = routeSummary,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                        if (passengerSummary.isNotBlank()) {
                            Text(
                                text = "乘车人：$passengerSummary",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                        }
                        Text(
                            text = "订单号：$orderId",
                            fontFamily = JetBrainsMono,
                            fontSize = 13.sp,
                            color = Color(0xFF93C5FD),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "点击此卡片直接跳转支付与订单详情 →",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF7ADBA7),
                        )
                    }
                }

                if (isAnswered) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFF7ADBA7),
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = transcript,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }

            // Bottom Action Controls
            if (!isAnswered) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallCircleButton(
                        label = "挂断并去支付",
                        color = SignalCrimson,
                        icon = Icons.Rounded.CallEnd,
                        onClick = onHangUpAndPay,
                        testTag = "call_decline_button",
                    )
                    CallCircleButton(
                        label = "接听语音播报",
                        color = TrackEmerald,
                        icon = Icons.Rounded.Call,
                        onClick = onAnswer,
                        testTag = "call_answer_button",
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onReplaySpeech,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重播语音", color = Color.White)
                        }
                        Button(
                            onClick = onHangUpAndPay,
                            colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("call_go_pay_button"),
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isDrill) "跳转订单页" else "立即去支付")
                        }
                    }

                    CallCircleButton(
                        label = "挂断电话并跳转订单",
                        color = SignalCrimson,
                        icon = Icons.Rounded.CallEnd,
                        onClick = onHangUpAndPay,
                        testTag = "call_hangup_pay_button",
                    )

                    Text(
                        text = "暂不跳转，仅关闭提醒",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clickable { onDismissOnly() }
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleButton(
    label: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = color,
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(74.dp)
                .clickable { onClick() }
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
