package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.BookingProgress
import com.example.data.model.LoginSession
import com.example.data.model.Passenger
import com.example.data.model.QrLoginState
import com.example.data.model.SeatType
import com.example.data.model.TrainInfo
import com.example.data.remote.Rail12306Api
import com.example.ui.WebViewOverlayState
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadge
import com.example.ui.components.TrainCodeBadge
import com.example.ui.components.launchOfficial12306AppOrWeb
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TrackEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginModalSheet(
    qrState: QrLoginState,
    onStartQrLogin: () -> Unit,
    onOpenOfficialWebLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 0 && qrState.imageBase64.isBlank() && !qrState.isLoading) {
            onStartQrLogin()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("登录中国铁路 12306", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭登录窗口")
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "登录后自动调用 uamtk → uamauthclient → getPassengerDTOs 获取您账号内的常用乘车人",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("扫码登录 (推荐)") },
                    modifier = Modifier.testTag("login_tab_qr"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("官方网页登录") },
                    modifier = Modifier.testTag("login_tab_web"),
                )
            }

            Spacer(Modifier.height(18.dp))

            if (selectedTab == 0) {
                val qrBitmap = remember(qrState.imageBase64) {
                    if (qrState.imageBase64.isBlank()) null
                    else try {
                        val cleaned = qrState.imageBase64.substringAfter("base64,", qrState.imageBase64)
                        val bytes = Base64.decode(cleaned, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    } catch (_: Exception) {
                        null
                    }
                }

                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        qrState.isLoading -> CircularProgressIndicator()
                        qrBitmap != null -> Image(
                            bitmap = qrBitmap,
                            contentDescription = "12306 扫码登录二维码",
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Outlined.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "暂未获取到二维码",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    qrState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = when (qrState.statusCode) {
                        1, 2 -> TrackEmerald
                        3 -> SignalCrimson
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onStartQrLogin,
                        enabled = !qrState.isLoading,
                        modifier = Modifier.testTag("refresh_qr_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("刷新二维码")
                    }
                    Button(
                        onClick = onOpenOfficialWebLogin,
                        modifier = Modifier.testTag("switch_to_web_login_button"),
                    ) {
                        Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("改用网页登录")
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("支持官方完整风控验证", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "• 支持 12306 账号+密码+滑块验证\n• 支持短信验证码+身份证后4位登录\n• 支持内置浏览器安全保存 Cookie 会话（不存储您的密码）\n• 登录完成后自动同步乘车人名单",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onOpenOfficialWebLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_web_login_cta"),
                ) {
                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("打开官方 12306 登录页")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookingBottomSheet(
    train: TrainInfo,
    session: LoginSession,
    passengers: List<Passenger>,
    progress: BookingProgress?,
    onOpenLogin: () -> Unit,
    onSyncPassengers: () -> Unit,
    onSubmitBooking: (seatType: SeatType, selectedPassengers: List<Passenger>, chooseSeats: String) -> Unit,
    onOpenOfficialWeb: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialSeat = remember(train) {
        train.seats.firstOrNull { it.isAvailable }?.seatType ?: SeatType.SECOND
    }
    var selectedSeat by remember(train) { mutableStateOf(initialSeat) }
    var selectedSeatPref by remember { mutableStateOf("") }
    val pickedIds = remember(passengers) {
        mutableStateListOf<String>().apply {
            passengers.filter { it.isDefaultSelected }.forEach { add(it.id) }
            if (isEmpty() && passengers.isNotEmpty()) add(passengers.first().id)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrainCodeBadge(train.trainCode)
                    Text("确认订票信息", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "关闭") }
            }

            // Route Summary Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "${train.fromStationName} (${train.startTime})  →  ${train.toStationName} (${train.arriveTime})",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${train.trainDate} · 历时 ${train.duration.replace(":", "时")}分",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (progress == null) {
                // Seat class picker
                Text("选择席别", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    train.availableSeats.forEach { seat ->
                        FilterChip(
                            selected = selectedSeat == seat.seatType,
                            onClick = { selectedSeat = seat.seatType },
                            label = { Text("${seat.seatType.shortLabel} (${seat.rawText})") },
                        )
                    }
                }

                // High-speed preferred seat code (single passenger hint)
                if (selectedSeat in listOf(SeatType.SECOND, SeatType.FIRST, SeatType.BUSINESS)) {
                    Text("选座偏好（选填，1人有效）", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("" to "系统自动", "1A" to "窗 A", "1C" to "过道 C", "1D" to "过道 D", "1F" to "窗 F").forEach { (code, label) ->
                            FilterChip(
                                selected = selectedSeatPref == code,
                                onClick = { selectedSeatPref = code },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                // 12306 Passengers Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("选择乘车人 (${pickedIds.size})", style = MaterialTheme.typography.labelLarge)
                    if (session.isLoggedIn) {
                        OutlinedButton(onClick = onSyncPassengers) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("刷新12306")
                        }
                    }
                }

                if (!session.isLoggedIn) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "需先登录 12306 账号才能直接拉取乘车人并提交订单",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = onOpenLogin) { Text("去登录") }
                        }
                    }
                } else if (passengers.isEmpty()) {
                    OutlinedButton(onClick = onSyncPassengers, modifier = Modifier.fillMaxWidth()) {
                        Text("点击从 12306 获取常用乘车人")
                    }
                } else {
                    passengers.forEach { p ->
                        val checked = p.id in pickedIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (checked) 0.7f else 0.3f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (checked) pickedIds.remove(p.id) else pickedIds.add(p.id) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { if (it) pickedIds.add(p.id) else pickedIds.remove(p.id) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(p.name, style = MaterialTheme.typography.titleSmall)
                                        StatusBadge(p.passengerTypeName, BadgeTone.INFO)
                                        if (!p.isFrom12306) {
                                            StatusBadge("缺encStr", BadgeTone.WARNING)
                                        }
                                    }
                                    Text(
                                        p.maskedIdNo,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                val canSubmit = session.isLoggedIn && pickedIds.isNotEmpty()
                Button(
                    onClick = {
                        val chosen = passengers.filter { it.id in pickedIds }
                        onSubmitBooking(selectedSeat, chosen, selectedSeatPref)
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_submit_booking_button"),
                ) {
                    Text("提交 12306 订票队列 (${pickedIds.size}人 · ${selectedSeat.shortLabel})")
                }

                OutlinedButton(
                    onClick = { onOpenOfficialWeb(Rail12306Api.OFFICIAL_TICKET_URL, "12306 官方预订页") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("或在已登录的官方网页预订")
                }
            } else {
                // Live 7-Step Booking Pipeline Progress View
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (progress.isRunning) {
                            Text(progress.currentStep, style = MaterialTheme.typography.titleSmall)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else if (progress.succeeded) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = TrackEmerald)
                                Text(
                                    "占座成功！订单号：${progress.orderId}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TrackEmerald,
                                )
                            }
                            Text(
                                "请在 10 分钟内前往官方 12306 完成实名支付，否则席位将自动释放。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = SignalCrimson)
                                Column {
                                    Text("直连下单未完成", style = MaterialTheme.typography.titleSmall, color = SignalCrimson)
                                    Text(
                                        progress.errorMessage ?: "请前往官方网页继续提交",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        progress.steps.forEach { (step, detail) ->
                            val isFail = detail.startsWith("失败")
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    if (isFail) "✗" else "✓",
                                    color = if (isFail) SignalCrimson else TrackEmerald,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(18.dp),
                                )
                                Text(
                                    "$step — $detail",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (progress.succeeded || progress.needsWebFallback) {
                    Button(
                        onClick = {
                            onOpenOfficialWeb(
                                if (progress.succeeded) Rail12306Api.OFFICIAL_ORDERS_URL else Rail12306Api.OFFICIAL_TICKET_URL,
                                if (progress.succeeded) "12306 待支付订单" else "12306 官方预订页",
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (progress.succeeded) "前往官方 12306 支付订单" else "使用已登录会话在官方网页完成")
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OfficialWebViewOverlay(
    state: WebViewOverlayState,
    onClose: () -> Unit,
    onConfirmLoginComplete: () -> Unit,
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(state.url) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loginDetected by remember { mutableStateOf(false) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Browser Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("webview_close_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        currentUrl,
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "刷新网页")
                }
                IconButton(onClick = { launchOfficial12306AppOrWeb(context, currentUrl) }) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "打开铁路12306官方App或浏览器")
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Real 12306 Official WebView sharing cookies with OkHttp
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val url = request?.url?.toString().orEmpty()
                            currentUrl = url
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            val pageUrl = url.orEmpty()
                            currentUrl = pageUrl
                            CookieManager.getInstance().flush()
                            val cookies = CookieManager.getInstance().getCookie("https://kyfw.12306.cn").orEmpty()
                            if (state.isLoginFlow && (
                                    pageUrl.contains("/otn/view/index.html") ||
                                        pageUrl.contains("/otn/login/userLogin") ||
                                        cookies.contains("tk=")
                                    )
                            ) {
                                loginDetected = true
                            }
                        }
                    }
                    loadUrl(state.url)
                    webViewRef = this
                }
            },
        )

        if (state.isLoginFlow) {
            Surface(
                color = if (loginDetected) TrackEmerald else MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (loginDetected) "已检测到 12306 登录成功！点击同步乘车人"
                        else "完成上方登录验证后，点击右侧同步乘车人",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (loginDetected) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            CookieManager.getInstance().flush()
                            onConfirmLoginComplete()
                        },
                        modifier = Modifier.testTag("confirm_web_login_sync_button"),
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("同步乘车人")
                    }
                }
            }
        }
    }
}
