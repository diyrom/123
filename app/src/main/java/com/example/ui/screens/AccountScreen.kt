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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LoginSession
import com.example.data.model.Passenger
import com.example.data.preferences.UserPrefs
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RailNavy
import com.example.ui.theme.RailNavyDeep
import com.example.ui.theme.TrackEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    session: LoginSession,
    passengers: List<Passenger>,
    stationCount: Int,
    prefs: UserPrefs,
    isSyncingPassengers: Boolean,
    isSyncingStations: Boolean,
    onOpenLogin: () -> Unit,
    onSyncPassengers: () -> Unit,
    onLogout: () -> Unit,
    onTogglePassengerSelected: (String, Boolean) -> Unit,
    onAddLocalPassenger: (name: String, idNo: String, mobile: String, typeName: String) -> Unit,
    onDeletePassenger: (String) -> Unit,
    onSyncStations: () -> Unit,
    onUpdateInterval: (Int) -> Unit,
    onUpdateAlerts: (Boolean, Boolean) -> Unit,
    onUpdateCallAlert: (Boolean) -> Unit,
    onTestCallAlert: () -> Unit,
) {
    var showAddPassengerDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Prominent 12306 Account Session Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(RailNavyDeep, RailNavy)
                            )
                        )
                        .padding(20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (session.isLoggedIn) Icons.Rounded.CheckCircle else Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = if (session.isLoggedIn) Color(0xFF7ADBA7) else Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (session.isLoggedIn) session.username else "尚未登录 12306 账号",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (session.isLoggedIn) {
                                    "${session.loginMethod.ifBlank { "已鉴权" }} · ${session.statusMessage}"
                                } else {
                                    "登录后自动调用 getPassengerDTOs 获取乘车人"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    if (session.isLoggedIn) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = onSyncPassengers,
                                enabled = !isSyncingPassengers,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_passengers_button"),
                            ) {
                                if (isSyncingPassengers) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("刷新乘车人")
                            }
                            OutlinedButton(
                                onClick = onLogout,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("logout_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("退出", color = Color.White)
                            }
                        }
                    } else {
                        Button(
                            onClick = onOpenLogin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_login_button"),
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("登录 12306（扫码 / 官方网页）")
                        }
                    }
                }
            }
        }

        // Security honesty banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "隐私保护：本应用从不保存您的12306密码；登录会话与乘车人仅保存在本机并直连官方 kyfw.12306.cn。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        // Passengers List Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("常用乘车人 (${passengers.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "勾选作为订票与抢票监控的默认乘车人",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { showAddPassengerDialog = true },
                    modifier = Modifier.testTag("add_local_passenger_button"),
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("本地添加")
                }
            }
        }

        if (passengers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("暂无乘车人信息", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "登录 12306 账号后将自动从官方接口获取全部常用乘车人（含订票所需的 encrypted allEncStr 令牌），也可先本地添加备用。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(passengers, key = { it.id }) { p ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (p.isDefaultSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTogglePassengerSelected(p.id, !p.isDefaultSelected) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = p.isDefaultSelected,
                            onCheckedChange = { onTogglePassengerSelected(p.id, it) },
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                StatusBadge(
                                    p.passengerTypeName,
                                    if (p.passengerType == "3") BadgeTone.WARNING else BadgeTone.INFO,
                                )
                                StatusBadge(
                                    if (p.isFrom12306) "12306同步" else "仅本机",
                                    if (p.isFrom12306) BadgeTone.SUCCESS else BadgeTone.NEUTRAL,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${p.idTypeName} · ${p.maskedIdNo}",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (p.mobileNo.isNotBlank()) {
                                Text(
                                    "手机 ${p.maskedMobile}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!p.isFrom12306) {
                            IconButton(onClick = { onDeletePassenger(p.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "删除本地乘车人", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Station Sync & Monitor Settings Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("字典与监控设置", style = MaterialTheme.typography.titleSmall)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("全国车站电报码字典", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "本地已缓存 $stationCount 个车站（可从 12306 同步完整列表）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onSyncStations,
                            enabled = !isSyncingStations,
                            modifier = Modifier.testTag("sync_stations_button"),
                        ) {
                            if (isSyncingStations) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("同步")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text("默认余票轮询频率", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 30, 60).forEach { sec ->
                            FilterChip(
                                selected = prefs.defaultIntervalSeconds == sec,
                                onClick = { onUpdateInterval(sec) },
                                label = { Text("${sec}秒") },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("发现余票提示音", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = prefs.enableSoundAlert,
                            onCheckedChange = { onUpdateAlerts(it, prefs.enableVibrateAlert) },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("发现余票强震动", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = prefs.enableVibrateAlert,
                            onCheckedChange = { onUpdateAlerts(prefs.enableSoundAlert, it) },
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("抢票成功虚拟来电提醒 + 语音播报", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "下单待支付时全屏响铃震动，接听后语音播报，挂断即跳支付",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = prefs.enableCallAlert,
                            onCheckedChange = onUpdateCallAlert,
                            modifier = Modifier.testTag("toggle_call_alert_switch"),
                        )
                    }

                    OutlinedButton(
                        onClick = onTestCallAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_test_call_button"),
                    ) {
                        Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("测试模拟来电响铃与语音")
                    }

                    if (session.lastVerifiedAt > 0L) {
                        Text(
                            "最近会话校验：${formatTimestampShort(session.lastVerifiedAt)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showAddPassengerDialog) {
        AddPassengerDialog(
            onDismiss = { showAddPassengerDialog = false },
            onSave = { name, idNo, mobile, typeName ->
                onAddLocalPassenger(name, idNo, mobile, typeName)
                showAddPassengerDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPassengerDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var idNo by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var typeName by remember { mutableStateOf("成人") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加本地乘车人") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "仅用于本机备忘；直连 12306 API 订票推荐使用「登录 12306」自动同步带加密令牌的官方乘车人。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("姓名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = idNo,
                    onValueChange = { idNo = it.uppercase() },
                    label = { Text("身份证号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("手机号（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("成人", "学生", "儿童").forEach { t ->
                        FilterChip(
                            selected = typeName == t,
                            onClick = { typeName = t },
                            label = { Text(t) },
                        )
                    }
                }
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            Button(
                onClick = { onSave(name, idNo, mobile, typeName) },
                enabled = name.isNotBlank() && idNo.length >= 6,
            ) {
                Text("保存")
            }
        },
    )
}
