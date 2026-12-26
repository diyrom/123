package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.LoginSession
import com.example.data.model.SearchHistoryItem
import com.example.data.model.Station
import com.example.data.model.TrainFilterType
import com.example.data.model.TrainInfo
import com.example.data.remote.Rail12306Api
import com.example.ui.TicketQueryUiState
import com.example.ui.TrainDetailSheetState
import com.example.ui.TrainSortOrder
import com.example.ui.buildDateOptions
import com.example.ui.components.BadgeTone
import com.example.ui.components.StationPickerBottomSheet
import com.example.ui.components.StatusBadge
import com.example.ui.components.TrainCodeBadge
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PlatformAmber
import com.example.ui.theme.RailNavy
import com.example.ui.theme.RailNavyDeep
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TrackEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TicketSearchScreen(
    queryState: TicketQueryUiState,
    filteredTrains: List<TrainInfo>,
    stations: List<Station>,
    searchHistory: List<SearchHistoryItem>,
    session: LoginSession,
    trainDetail: TrainDetailSheetState?,
    onSelectFrom: (Station) -> Unit,
    onSelectTo: (Station) -> Unit,
    onSwapStations: () -> Unit,
    onApplyHistory: (SearchHistoryItem) -> Unit,
    onSelectDate: (String) -> Unit,
    onSelectFilter: (TrainFilterType) -> Unit,
    onToggleOnlyAvailable: () -> Unit,
    onSelectSort: (TrainSortOrder) -> Unit,
    onSearch: () -> Unit,
    onTrainClick: (TrainInfo) -> Unit,
    onDismissTrainDetail: () -> Unit,
    onBookTrain: (TrainInfo) -> Unit,
    onCreateMonitor: (TrainInfo) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenOfficialWeb: (String, String) -> Unit,
    isSyncingStations: Boolean = false,
    stationSyncError: String? = null,
    onSyncStations: () -> Unit = {},
) {
    var pickingFrom by remember { mutableStateOf(false) }
    var pickingTo by remember { mutableStateOf(false) }
    var swapAngle by remember { mutableFloatStateOf(0f) }
    val animatedSwapAngle by animateFloatAsState(
        targetValue = swapAngle,
        animationSpec = spring(stiffness = 380f),
        label = "swap_angle",
    )
    val dateOptions = remember { buildDateOptions() }
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_crh_hero_banner) else null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        // Hero CRH Banner with overlaid status & login pill
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
            ) {
                AsyncImage(
                    model = R.drawable.img_crh_hero_banner,
                    contentDescription = "复兴号高铁列车景观",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    RailNavyDeep.copy(alpha = 0.72f),
                                    RailNavy.copy(alpha = 0.45f),
                                    RailNavyDeep.copy(alpha = 0.85f),
                                )
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                "高铁抢票助手",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                            )
                            Text(
                                "直连 kyfw.12306.cn 实时余票接口",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (session.isLoggedIn) TrackEmerald.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clickable { onOpenLogin() }
                                .testTag("hero_login_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (session.isLoggedIn) Icons.Rounded.CheckCircle else Icons.Rounded.AccountCircle,
                                    contentDescription = "登录状态",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (session.isLoggedIn) session.username.take(8) else "登录12306",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 26.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = Color(0xFFFFD699),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            "${queryState.fromStation.name}站 官方起售 ${queryState.fromStation.saleOpenTime} · 预售期15天",
                            color = Color.White.copy(alpha = 0.92f),
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        // Overlapping Floating Route Search Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .offset(y = (-28).dp),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // From <-> To Selector Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { pickingFrom = true }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                                .testTag("select_from_station"),
                        ) {
                            Text(
                                "出发站",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                queryState.fromStation.name,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                queryState.fromStation.telecode,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        IconButton(
                            onClick = {
                                swapAngle += 180f
                                onSwapStations()
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .testTag("swap_stations_button"),
                        ) {
                            Icon(
                                Icons.Rounded.SwapHoriz,
                                contentDescription = "互换出发和到达站",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.rotate(animatedSwapAngle),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { pickingTo = true }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                                .testTag("select_to_station"),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                "到达站",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                queryState.toStation.name,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                queryState.toStation.telecode,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    )

                    // 15-Day Horizontal Date Rail
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(dateOptions, key = { it.first }) { (apiDate, label) ->
                            val selected = apiDate == queryState.selectedDate
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clickable { onSelectDate(apiDate) }
                                    .testTag("date_chip_$apiDate"),
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Query CTA Button
                    Button(
                        onClick = onSearch,
                        enabled = !queryState.isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("search_tickets_button"),
                    ) {
                        if (queryState.isLoading) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("正在查询 12306 余票...", style = MaterialTheme.typography.titleSmall)
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("查询实时余票", style = MaterialTheme.typography.titleSmall)
                        }
                    }

                    // Recent Search History Chips
                    if (searchHistory.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(searchHistory.take(5), key = { "${it.fromCode}_${it.toCode}" }) { item ->
                                    Text(
                                        text = "${item.fromName}→${item.toName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                            .clickable { onApplyHistory(item) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Filter & Sort Bar
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .offset(y = (-14).dp),
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TrainFilterType.entries) { filter ->
                        FilterChip(
                            selected = queryState.filterType == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label, maxLines = 1) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = queryState.onlyAvailable,
                            onClick = onToggleOnlyAvailable,
                            label = { Text("仅看有票") },
                            modifier = Modifier.testTag("filter_only_available"),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrainSortOrder.entries.forEach { order ->
                            val selected = queryState.sortOrder == order
                            Text(
                                text = order.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectSort(order) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (queryState.lastQueryTime > 0L) {
                        Text(
                            "${formatTimestampShort(queryState.lastQueryTime)} · ${queryState.lastLatencyMs}ms",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Error or Network Diagnostic Banner
        if (queryState.errorMessage != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "12306 实时查询提示",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    queryState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onSearch,
                                modifier = Modifier.testTag("retry_query_button"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重试接口")
                            }
                            if (queryState.needsWebFallback) {
                                Button(
                                    onClick = { onOpenOfficialWeb(Rail12306Api.OFFICIAL_TICKET_URL, "12306 官方余票查询") },
                                    modifier = Modifier.testTag("open_official_ticket_web"),
                                ) {
                                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("打开官方网页")
                                }
                            }
                        }
                    }
                }
            }
        }

        // First-launch Friendly Tip Card
        if (!queryState.hasQueriedOnce && filteredTrains.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Rounded.Train,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("选择出发/到达站与日期，点击查询实时余票", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "本应用直接调用中国铁路 kyfw.12306.cn 公开余票、经停站与票价接口，并支持登录后同步您的 12306 常用乘车人直接订票或开启后台余票监控。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onOpenLogin,
                                modifier = Modifier.testTag("welcome_login_button"),
                            ) {
                                Text(if (session.isLoggedIn) "查看已登录账号" else "先登录 12306 账号")
                            }
                            Button(
                                onClick = onSearch,
                                modifier = Modifier.testTag("welcome_query_button"),
                            ) {
                                Text("立即查询车次")
                            }
                        }
                    }
                }
            }
        }

        // Train Cards List
        items(filteredTrains, key = { "${it.trainNo}_${it.fromStationCode}_${it.toStationCode}" }) { train ->
            TrainCard(
                train = train,
                onClick = { onTrainClick(train) },
                onBook = { onBookTrain(train) },
                onMonitor = { onCreateMonitor(train) },
            )
        }
    }

    if (pickingFrom) {
        StationPickerBottomSheet(
            title = "选择出发站",
            stations = stations,
            isSyncingStations = isSyncingStations,
            syncError = stationSyncError,
            onSyncStations = onSyncStations,
            onSelect = {
                onSelectFrom(it)
                pickingFrom = false
            },
            onDismiss = { pickingFrom = false },
        )
    }

    if (pickingTo) {
        StationPickerBottomSheet(
            title = "选择到达站",
            stations = stations,
            isSyncingStations = isSyncingStations,
            syncError = stationSyncError,
            onSyncStations = onSyncStations,
            onSelect = {
                onSelectTo(it)
                pickingTo = false
            },
            onDismiss = { pickingTo = false },
        )
    }

    if (trainDetail != null) {
        TrainDetailBottomSheet(
            detail = trainDetail,
            onDismiss = onDismissTrainDetail,
            onBook = { onBookTrain(trainDetail.train) },
            onMonitor = { onCreateMonitor(trainDetail.train) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainCard(
    train: TrainInfo,
    onClick: () -> Unit,
    onBook: () -> Unit,
    onMonitor: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onClick() }
            .testTag("train_card_${train.trainCode}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrainCodeBadge(train.trainCode)
                    if (train.supportsCard) {
                        StatusBadge("刷证", BadgeTone.INFO)
                    }
                    if (train.isNotYetOnSale) {
                        StatusBadge(train.buttonText, BadgeTone.WARNING)
                    }
                }
                Text(
                    "历时 ${train.duration.replace(":", "时")}分",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Departure -> Arrival Timeline
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        train.startTime,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        train.fromStationName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            train.arriveTime,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (train.dayDiffLabel.isNotEmpty()) {
                            Text(
                                train.dayDiffLabel,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = SignalCrimson,
                                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                            )
                        }
                    }
                    Text(
                        train.toStationName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Spacer(Modifier.height(10.dp))

            // Seat Availability Grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                train.availableSeats.forEach { seat ->
                    val color = when {
                        seat.rawText == "有" -> TrackEmerald
                        seat.isAvailable -> PlatformAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            seat.seatType.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            seat.rawText,
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Direct Actions: Monitor or Book with 12306 Passengers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onMonitor,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("monitor_train_${train.trainCode}"),
                ) {
                    Icon(
                        if (train.hasAnyTicket) Icons.Outlined.NotificationsActive else Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (train.isNotYetOnSale) "开售监控" else "余票抢票")
                }

                Button(
                    onClick = onBook,
                    enabled = train.canWebBuy || train.hasAnyTicket,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (train.hasAnyTicket) MaterialTheme.colorScheme.primary else SignalCrimson,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("book_train_${train.trainCode}"),
                ) {
                    Text(if (train.hasAnyTicket) "选乘车人订票" else train.buttonText.take(6))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrainDetailBottomSheet(
    detail: TrainDetailSheetState,
    onDismiss: () -> Unit,
    onBook: () -> Unit,
    onMonitor: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TrainCodeBadge(detail.train.trainCode)
                    Text(
                        "${detail.train.fromStationName} → ${detail.train.toStationName}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }

            Spacer(Modifier.height(10.dp))

            // Ticket Prices Section
            Text("实时票价 (12306 queryTicketPrice)", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            if (detail.isLoadingPrices) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (detail.prices.isEmpty()) {
                Text(
                    "暂未获取到官方票价（可能被接口限流或网络不可达）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(detail.prices.entries.toList()) { (seat, price) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(seat.label, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    price,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = SignalCrimson,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("经停时刻表 (czxx/queryByTrainNo)", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))

            if (detail.isLoadingStops) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            } else if (detail.stops.isEmpty()) {
                Text(
                    detail.errorMessage ?: "暂无经停站数据",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                ) {
                    items(detail.stops, key = { it.stationNo }) { stop ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (stop.isOriginOrDest) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else Color.Transparent
                                )
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stop.stationNo,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(34.dp),
                            )
                            Text(
                                stop.stationName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (stop.isOriginOrDest) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stop.arriveTime,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                modifier = Modifier.width(54.dp),
                            )
                            Text(
                                stop.startTime,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                modifier = Modifier.width(54.dp),
                            )
                            Text(
                                stop.stopoverTime,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(46.dp),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onMonitor, modifier = Modifier.weight(1f)) {
                    Text("加入抢票监控")
                }
                Button(onClick = onBook, modifier = Modifier.weight(1f)) {
                    Text("选乘车人订票")
                }
            }
        }
    }
}
