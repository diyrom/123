package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Station
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PlatformAmber
import com.example.ui.theme.PlatformAmberSoft
import com.example.ui.theme.RailNavy
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalCrimsonSoft
import com.example.ui.theme.TrackEmerald
import com.example.ui.theme.TrackEmeraldSoft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTimestampShort(millis: Long): String {
    if (millis <= 0L) return "--"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
}

fun formatCountdown(diffMillis: Long): String {
    if (diffMillis <= 0L) return "已到开售时间"
    val totalSec = diffMillis / 1000L
    val days = totalSec / 86400L
    val hours = (totalSec % 86400L) / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        days > 0 -> "${days}天 ${hours}时${mins}分"
        hours > 0 -> String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        else -> String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun launchOfficial12306AppOrWeb(context: Context, fallbackUrl: String) {
    val pm = context.packageManager
    val officialIntent = pm.getLaunchIntentForPackage("com.MobileTicket")
    if (officialIntent != null) {
        officialIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(officialIntent)
    } else {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    }
}

@Composable
fun StatusBadge(
    text: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = when (tone) {
        BadgeTone.SUCCESS -> TrackEmeraldSoft to TrackEmerald
        BadgeTone.DANGER -> SignalCrimsonSoft to SignalCrimson
        BadgeTone.WARNING -> PlatformAmberSoft to PlatformAmber
        BadgeTone.INFO -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BadgeTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

enum class BadgeTone { SUCCESS, DANGER, WARNING, INFO, NEUTRAL }

@Composable
fun TrainCodeBadge(trainCode: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when {
        trainCode.startsWith("G") || trainCode.startsWith("C") -> RailNavy to Color.White
        trainCode.startsWith("D") -> Color(0xFF1A5E8B) to Color.White
        else -> Color(0xFF475569) to Color.White
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = trainCode,
            color = fg,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.2.sp,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StationPickerBottomSheet(
    title: String,
    stations: List<Station>,
    isSyncingStations: Boolean = false,
    syncError: String? = null,
    onSyncStations: () -> Unit = {},
    onSelect: (Station) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val hotStations = remember(stations) { stations.filter { it.isHot }.take(14) }
    val filtered = remember(stations, query) {
        val raw = query.trim().lowercase().replace(" ", "")
        val q = if (raw.length >= 2 && raw.endsWith("站")) raw.dropLast(1) else raw
        if (q.isEmpty()) stations.take(100)
        else stations
            .mapNotNull { st ->
                val name = st.name.lowercase()
                val city = st.city.lowercase()
                val py = st.pinyin.lowercase()
                val init = st.initials.lowercase()
                val code = st.telecode.lowercase()
                val score = when {
                    name == q || code == q -> 0
                    name.startsWith(q) -> 1
                    py.startsWith(q) || init == q -> 2
                    name.contains(q) -> 3
                    city == q || city.startsWith(q) -> 4
                    city.contains(q) || py.contains(q) || init.contains(q) || code.contains(q) -> 5
                    else -> return@mapNotNull null
                }
                score to st
            }
            .sortedWith(compareBy({ it.first }, { it.second.name.length }, { it.second.name }))
            .map { it.second }
            .take(100)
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
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (isSyncingStations) "正在从 12306 同步全国车站..."
                        else "本地已加载 ${stations.size} 个车站",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stations.size < 500) PlatformAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onSyncStations,
                    enabled = !isSyncingStations,
                    modifier = Modifier.testTag("station_picker_sync_button"),
                ) {
                    if (isSyncingStations) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("同步全国")
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("station_picker_close"),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭")
                }
            }

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("输入中文、拼音、简拼或电报码（如 SHH）") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("station_search_input"),
            )

            Spacer(Modifier.height(14.dp))

            if (query.isBlank() && hotStations.isNotEmpty()) {
                Text(
                    "热门高铁站",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    hotStations.forEach { st ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier
                                .clickable { onSelect(st) }
                                .testTag("hot_station_${st.telecode}"),
                        ) {
                            Text(
                                text = st.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            Text(
                if (query.isBlank()) "车站列表（点击选择）" else "匹配结果 (${filtered.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "未在本地找到「${query.trim()}」",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        syncError ?: "部分县级站/小站需先同步 12306 全国车站字典（共 3000+ 站）",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncError != null) SignalCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onSyncStations,
                        enabled = !isSyncingStations,
                        modifier = Modifier.testTag("empty_sync_stations_button"),
                    ) {
                        if (isSyncingStations) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("正在同步全国车站...")
                        } else {
                            Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("一键同步 12306 全国车站")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                ) {
                    items(filtered, key = { it.telecode }) { st ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(st) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (st.isHot) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                ),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(st.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${st.city} · ${st.pinyin}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "${st.saleOpenTime}起售",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                st.telecode,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(6.dp),
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            }
        }
    }
}
