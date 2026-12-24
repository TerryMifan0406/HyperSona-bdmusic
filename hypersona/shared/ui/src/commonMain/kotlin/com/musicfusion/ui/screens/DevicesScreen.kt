package com.musicfusion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.sync.DeviceInfo
import com.musicfusion.sync.DeviceStatus
import com.musicfusion.sync.DeviceType
import com.musicfusion.sync.SyncStatus
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakButton
import com.musicfusion.ui.teak.TeakCard
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakEmptyState
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakPageScaffold
import com.musicfusion.ui.teak.TeakPullToRefreshBox
import com.musicfusion.ui.teak.TeakSectionHeader
import com.musicfusion.ui.teak.TeakSwitch
import com.musicfusion.ui.teak.TrackTeakPageScroll
import com.musicfusion.ui.teak.rememberTeakPageScrollState
import com.musicfusion.ui.teak.teakPageContentTopPadding

@Composable
fun DevicesScreen(
    currentDevice: DeviceInfo,
    devices: List<DeviceInfo>,
    syncEnabled: Boolean,
    onToggleSync: (Boolean) -> Unit,
    syncStatus: SyncStatus,
    onManualSync: () -> Unit,
    onRemoveDevice: (DeviceInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    TeakPageScaffold(
        title = "设备与同步",
        subtitle = "${currentDevice.name} · ${currentDevice.type.label()}",
        pageState = pageState,
        modifier = modifier,
    ) {
        TeakPullToRefreshBox(
            isRefreshing = syncStatus == SyncStatus.SYNCING,
            onRefresh = onManualSync,
            enabled = syncEnabled && syncStatus != SyncStatus.SYNCING,
            indicatorTopPadding = statusTop + 58.dp,
            modifier = Modifier.fillMaxSize().testTag("devices-pull-refresh"),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = teakPageContentTopPadding(true),
                    bottom = 120.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
            item {
                TeakCard(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(TeakContinuousCornerShape(17.dp))
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Text(
                                text = "H",
                                color = colors.primary,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "当前设备",
                                color = colors.onBackgroundVariant,
                                fontSize = 11.5.sp,
                            )
                            Text(
                                text = currentDevice.name,
                                color = colors.onBackground,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "${currentDevice.type.label()} · ${currentDevice.status.label()}",
                                color = colors.onBackgroundVariant,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }

            item { TeakSectionHeader("跨设备同步") }
            item {
                TeakCard(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (syncEnabled) "同步已开启" else "同步已关闭",
                                color = colors.onBackground,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = syncStatus.label(),
                                color = syncStatusColor(syncStatus, colors),
                                fontSize = 11.5.sp,
                            )
                        }
                        TeakSwitch(checked = syncEnabled, onCheckedChange = onToggleSync)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(0.5.dp)
                            .background(colors.dividerLine),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TeakButton(
                            text = if (syncStatus == SyncStatus.SYNCING) "同步中…" else "立即同步",
                            onClick = onManualSync,
                            enabled = syncEnabled && syncStatus != SyncStatus.SYNCING,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item { TeakSectionHeader("最近设备") }
            if (devices.isEmpty()) {
                item {
                    TeakEmptyState(
                        title = "没有其他设备",
                        description = "配置同步后，Windows、手机和手表会使用同一套设计语言显示在这里。",
                    )
                }
            } else {
                items(devices, key = { it.id }) { device ->
                    TeakCard(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(TeakContinuousCornerShape(14.dp))
                                    .background(
                                        if (device.status == DeviceStatus.ONLINE) {
                                            colors.primaryContainer
                                        } else {
                                            colors.surfaceContainerHigh
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.material3.Text(
                                    text = device.type.shortLabel(),
                                    color = if (device.status == DeviceStatus.ONLINE) {
                                        colors.primary
                                    } else {
                                        colors.onBackgroundVariant
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = device.name,
                                    color = colors.onBackground,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "${device.type.label()} · ${device.status.label()}",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 11.5.sp,
                                )
                            }
                            if (device.id != currentDevice.id) {
                                TeakIconPillButton(
                                    icon = MfIconKind.CLOSE,
                                    contentDescription = "移除 ${device.name}",
                                    onClick = { onRemoveDevice(device) },
                                    tint = colors.error,
                                    size = 38.dp,
                                )
                            }
                        }
                    }
                }
            }

            item {
                TeakCard(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surfaceContainerHigh.copy(alpha = 0.65f),
                ) {
                    Text(
                        text = "在线状态只来自真实心跳或当前连接，不由同步记录推断。播放状态由各设备真实 PlaybackEngine 提供。",
                        color = colors.onBackgroundVariant,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(15.dp),
                    )
                }
            }
            }
        }
    }
}

private fun DeviceType.label(): String = when (this) {
    DeviceType.ANDROID_PHONE -> "Android 手机"
    DeviceType.ANDROID_TABLET -> "Android 平板"
    DeviceType.WINDOWS_DESKTOP -> "Windows 桌面"
    DeviceType.ANDROID_WATCH -> "Android 手表"
    DeviceType.UNKNOWN -> "未知设备"
}

private fun DeviceType.shortLabel(): String = when (this) {
    DeviceType.ANDROID_PHONE -> "PH"
    DeviceType.ANDROID_TABLET -> "TB"
    DeviceType.WINDOWS_DESKTOP -> "PC"
    DeviceType.ANDROID_WATCH -> "W"
    DeviceType.UNKNOWN -> "?"
}

private fun DeviceStatus.label(): String = when (this) {
    DeviceStatus.ONLINE -> "在线"
    DeviceStatus.OFFLINE -> "离线"
    DeviceStatus.CONNECTING -> "连接中"
    DeviceStatus.SYNCING -> "同步中"
    DeviceStatus.ERROR -> "异常"
    DeviceStatus.UNKNOWN -> "未知"
}

private fun SyncStatus.label(): String = when (this) {
    SyncStatus.IDLE -> "等待同步"
    SyncStatus.SYNCING -> "正在同步…"
    SyncStatus.SUCCESS -> "同步完成"
    SyncStatus.CONFLICT -> "存在冲突，等待处理"
    SyncStatus.ERROR -> "同步失败"
    SyncStatus.DISABLED -> "同步已关闭"
    SyncStatus.CONNECTING -> "正在连接…"
}

@Composable
private fun syncStatusColor(status: SyncStatus, colors: com.musicfusion.ui.teak.TeakColors) =
    when (status) {
        SyncStatus.SUCCESS -> colors.success
        SyncStatus.ERROR -> colors.error
        SyncStatus.CONFLICT -> colors.warning
        else -> colors.onBackgroundVariant
    }
