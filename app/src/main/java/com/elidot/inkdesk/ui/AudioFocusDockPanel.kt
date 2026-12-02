package com.elidot.inkdesk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elidot.inkdesk.model.AmbientLightingTheme
import com.elidot.inkdesk.model.PanelId
import com.elidot.inkdesk.model.Vec3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TitleBar
import com.pico.spatial.ui.design.ToggleableChip
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

/**
 * Window B (Left Wing Floating Panel):
 * Manages the 4 movable 3D spatial soundscape anchors (HRTF azimuth & distance attenuation),
 * head yaw orientation listening preview, spatial audio master toggle,
 * 25-minute Pomodoro timer, and ambient light color-temperature switching.
 */
@Composable
fun AudioFocusDockPanel(
    viewModel: InkDeskViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = InkDeskThemeTokens.paletteFor(state.ambientTheme)
    val audioStates = viewModel.evaluateAudio(state).associateBy { it.anchorId }
    val leftWingPose = viewModel.panelPoses(state)[PanelId.AUDIO_FOCUS_LEFT]

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TitleBar(
            modifier = Modifier.fillMaxWidth(),
            title = {
                Text(text = "空间声景锚点 · 专注坞")
            }
        )

        Text(
            text = "左翼位姿 (${"%.2f".format(leftWingPose?.positionMeters?.x ?: -0.78f)}m, 偏航 ${leftWingPose?.yawDegrees?.toInt() ?: 26}°)",
            style = PicoTheme.typography.bodySmall,
            color = palette.subtleText
        )

        // Spatial Audio Master Toggle & Head Yaw Listener Slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.elevatedSurface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "空间声景主控开关",
                        style = PicoTheme.typography.titleSmall,
                        color = palette.primaryText
                    )
                    Text(
                        text = if (state.spatialAudioMasterEnabled) "四隅 3D 对象音频通道已开启" else "全舱空间音频已静音",
                        style = PicoTheme.typography.bodySmall,
                        color = palette.secondaryText
                    )
                }
                Switch(
                    checked = state.spatialAudioMasterEnabled,
                    onCheckedChange = { viewModel.setSpatialAudioMasterEnabled(it) }
                )
            }

            HorizontalDivider()

            Text(
                text = "头部偏航监听角：${state.headYawDegrees.toInt()}°（实时重算双耳方位与增益）",
                style = PicoTheme.typography.bodySmall,
                color = palette.secondaryText
            )
            Slider(
                value = state.headYawDegrees,
                onValueChange = { viewModel.setHeadYaw(it) },
                valueRange = -180f..180f
            )
        }

        // Scrollable 4 Spatial Sound Anchors
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.soundAnchors, key = { it.id.name }) { anchor ->
                val render = audioStates[anchor.id]
                val effectiveActive = state.spatialAudioMasterEnabled && anchor.enabled
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardSurface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = anchor.id.titleZh,
                                style = PicoTheme.typography.titleSmall,
                                color = palette.primaryText
                            )
                            Text(
                                text = "方位 ${render?.azimuthDegrees?.toInt() ?: 0}° · 距离 ${"%.2f".format(render?.distanceMeters ?: 1f)}m · L/R ${"%.2f".format(render?.leftGain ?: 0f)}/${"%.2f".format(render?.rightGain ?: 0f)}",
                                style = PicoTheme.typography.bodySmall,
                                color = palette.secondaryText
                            )
                        }
                        Switch(
                            checked = anchor.enabled,
                            enabled = state.spatialAudioMasterEnabled,
                            onCheckedChange = { viewModel.toggleSoundAnchor(anchor.id) }
                        )
                    }
                    Slider(
                        value = anchor.gain,
                        enabled = effectiveActive,
                        onValueChange = { viewModel.setSoundAnchorGain(anchor.id, it) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "左前" to Vec3(-1.3f, 0.25f, -1.0f),
                            "近侧" to Vec3(-0.6f, -0.1f, -0.7f),
                            "右前" to Vec3(1.3f, 0.25f, -1.0f)
                        ).forEach { (label, pos) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .spatialHoverEffect()
                                    .clickable { viewModel.moveSoundAnchor(anchor.id, pos) }
                                    .background(palette.elevatedSurface)
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PicoTheme.typography.labelMedium,
                                    color = palette.secondaryText
                                )
                            }
                        }
                    }
                }
            }
        }

        // 25-Minute Immersive Pomodoro Focus Timer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.elevatedSurface)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "沉浸番茄钟 · 已完成 ${state.focusTimer.completedSessions} 轮",
                    style = PicoTheme.typography.bodySmall,
                    color = palette.secondaryText
                )
                Text(
                    text = state.focusTimer.formattedClock(),
                    style = PicoTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.focalAccent
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.toggleFocusTimer() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryAccent,
                        contentColor = palette.accentForeground
                    )
                ) {
                    Text(if (state.focusTimer.isRunning) "暂停" else "开始")
                }
                Button(
                    onClick = { viewModel.resetFocusTimer() }
                ) {
                    Text("重置")
                }
            }
        }

        // Ambient Color Temperature Switcher (Dawn / Afternoon / Candlelight)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AmbientLightingTheme.entries.forEach { theme ->
                val selected = theme == state.ambientTheme
                ToggleableChip(
                    isToggleOn = selected,
                    onClick = { viewModel.setAmbientTheme(theme) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(text = "${theme.labelZh} ${theme.kelvin}K")
                    }
                )
            }
        }
    }
}
