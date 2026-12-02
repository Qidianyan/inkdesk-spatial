package com.elidot.inkdesk.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elidot.inkdesk.model.LayoutPreset
import com.elidot.inkdesk.model.PanelId
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.TitleBar
import com.pico.spatial.ui.design.ToggleableChip
import com.pico.spatial.ui.design.windows.AlertDialog
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

/**
 * Window C (Right Wing Floating Panel):
 * Real-time bidirectional structural inspector synced to Stage A's selected 3D component,
 * compare-part caliper selector, persisted custom 3D callout anchors & pinnable sticky notes,
 * 3-window layout preset switcher, and real Markdown file export / Android Share callback.
 */
@Composable
fun NotesInspectorPanel(
    viewModel: InkDeskViewModel,
    modifier: Modifier = Modifier,
    onReportExported: ((filePath: String, markdown: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val anchorState by viewModel.anchorState.collectAsStateWithLifecycle()
    val calloutAnchors = viewModel.calloutAnchors(anchorState)
    val palette = InkDeskThemeTokens.paletteFor(state.ambientTheme)
    val artifact = viewModel.activeArtifact(state)
    val selectedPart = viewModel.selectedPart(state)
    val compareCandidates = artifact.parts.filter { it.id != selectedPart.id }
    val caliperMm = viewModel.caliperDistanceMm(state)
    val rightWingPose = viewModel.panelPoses(state)[PanelId.NOTES_INSPECTOR_RIGHT]
    val artifactNotes = state.notes
        .filter { it.artifactId == state.activeArtifactId }
        .sortedByDescending { it.pinned }

    var draftPinTitle by rememberSaveable { mutableStateOf("") }
    var draftNote by rememberSaveable { mutableStateOf("") }
    var pinError by rememberSaveable { mutableStateOf<String?>(null) }
    var exportedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var exportedMarkdown by rememberSaveable { mutableStateOf<String?>(null) }
    var showExportDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(context) {
        viewModel.bindStorageDirectory(context.filesDir)
    }

    LaunchedEffect(state.activeArtifactId) {
        pinError = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TitleBar(
            modifier = Modifier.fillMaxWidth(),
            title = {
                Text(text = "结构批注与空间手记")
            }
        )

        Text(
            text = "右翼位姿 (${"%.2f".format(rightWingPose?.positionMeters?.x ?: 0.78f)}m, 偏航 ${rightWingPose?.yawDegrees?.toInt() ?: -26}°)",
            style = PicoTheme.typography.bodySmall,
            color = palette.subtleText
        )

        // Layout Preset Switcher (Surround / Focus / Side-by-Side)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LayoutPreset.entries.forEach { preset ->
                ToggleableChip(
                    isToggleOn = preset == state.layoutPreset,
                    onClick = { viewModel.setLayoutPreset(preset) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(text = preset.labelZh)
                    }
                )
            }
        }

        // Live Synced Component Inspector + ComparePart Caliper Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.elevatedSurface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "${selectedPart.nameZh} · ${selectedPart.materialZh}",
                style = PicoTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.focalAccent
            )
            Text(
                text = "力学原理：${selectedPart.mechanicsPrinciple}",
                style = PicoTheme.typography.bodySmall,
                color = palette.primaryText
            )
            Text(
                text = "历史注记：${selectedPart.historicalNote}",
                style = PicoTheme.typography.bodySmall,
                color = palette.secondaryText
            )

            HorizontalDivider()

            val compareName = compareCandidates.firstOrNull { it.id == state.comparePartId }?.nameZh
            Text(
                text = if (compareName != null) {
                    "卡尺测距（至 $compareName）：${"%.1f".format(caliperMm)} mm"
                } else {
                    "选择对照构件以测量三维空间间距："
                },
                style = PicoTheme.typography.labelMedium,
                color = palette.secondaryAccent
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(compareCandidates, key = { it.id }) { candidate ->
                    val isCompared = candidate.id == state.comparePartId
                    ToggleableChip(
                        isToggleOn = isCompared,
                        onClick = {
                            viewModel.setComparePart(if (isCompared) null else candidate.id)
                        },
                        label = {
                            Text(text = candidate.nameZh.substringBefore("（"))
                        }
                    )
                }
            }
        }

        // Bidirectional 3D Spatial Callout Anchor Composer + Sticky Note
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = draftPinTitle,
                onValueChange = {
                    draftPinTitle = it
                    if (pinError != null) pinError = null
                },
                modifier = Modifier.weight(0.9f),
                placeholder = { Text("3D 批注钉标题") }
            )
            TextField(
                value = draftNote,
                onValueChange = {
                    draftNote = it
                    if (pinError != null) pinError = null
                },
                modifier = Modifier.weight(1.1f),
                placeholder = { Text("工艺/力学批注") }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val res = viewModel.addCustomCalloutAnchor(draftPinTitle, draftNote)
                    if (res.ok) {
                        pinError = null
                        draftPinTitle = ""
                        draftNote = ""
                    } else {
                        pinError = res.errorZh
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primaryAccent,
                    contentColor = palette.accentForeground
                )
            ) {
                Text("钉入 3D 锚点并保存")
            }
            Button(
                onClick = {
                    if (viewModel.addNote(draftNote) != null) {
                        pinError = null
                        draftNote = ""
                    } else {
                        pinError = "请输入手记正文内容。"
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("记空间手记")
            }
        }

        if (pinError != null) {
            Text(
                text = pinError!!,
                style = PicoTheme.typography.bodySmall,
                color = PicoTheme.colorScheme.error
            )
        }

        // Spatial Callout Anchors & Pinnable Sticky Notes List
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(calloutAnchors, key = { it.id }) { anchor ->
                val isFocused = anchor.id == anchorState.selectedAnchorId
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .spatialHoverEffect()
                        .clickable { viewModel.selectCalloutAnchor(anchor.id) }
                        .background(if (isFocused) palette.elevatedSurface else palette.cardSurface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${anchor.titleZh} · ${anchor.craftCategoryZh}",
                            style = PicoTheme.typography.titleSmall,
                            color = if (isFocused) palette.focalAccent else palette.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        if (anchor.isCustom) {
                            Text(
                                text = "删除",
                                style = PicoTheme.typography.labelMedium,
                                color = PicoTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .spatialHoverEffect()
                                    .clickable { viewModel.deleteCustomCalloutAnchor(anchor.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isFocused) "${anchor.eraOrPeriodZh}\n${anchor.craftDetailZh}" else anchor.mechanicsSummaryZh,
                        style = PicoTheme.typography.bodySmall,
                        color = palette.secondaryText
                    )
                }
            }
            items(artifactNotes, key = { it.id }) { note ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.cardSurface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (note.pinned) "[已置顶] " else "") + note.partNameZh,
                            style = PicoTheme.typography.labelMedium,
                            color = palette.secondaryAccent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .spatialHoverEffect()
                                .clickable { viewModel.selectPart(note.partId) }
                                .padding(vertical = 2.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (note.pinned) "取消置顶" else "置顶",
                                style = PicoTheme.typography.labelMedium,
                                color = palette.primaryAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .spatialHoverEffect()
                                    .clickable { viewModel.togglePinNote(note.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "删除",
                                style = PicoTheme.typography.labelMedium,
                                color = PicoTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .spatialHoverEffect()
                                    .clickable { viewModel.deleteNote(note.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = note.content,
                        style = PicoTheme.typography.bodySmall,
                        color = palette.primaryText
                    )
                }
            }
        }

        // Real File Export + Share Trigger & Workspace Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val exportDir = context.getExternalFilesDir("reports") ?: context.filesDir
                    val file = viewModel.exportMarkdownReportToFile(exportDir)
                    val markdown = viewModel.exportMarkdownReport()
                    exportedPath = file.absolutePath
                    exportedMarkdown = markdown
                    showExportDialog = true
                    onReportExported?.invoke(file.absolutePath, markdown)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primaryAccent,
                    contentColor = palette.accentForeground
                )
            ) {
                Text("导出研学报告 (.md)")
            }
            Button(
                onClick = { viewModel.resetWorkspaceLayout() }
            ) {
                Text("重置三窗")
            }
        }

        if (exportedPath != null) {
            Text(
                text = "已落盘：${exportedPath}",
                style = PicoTheme.typography.bodySmall,
                color = palette.secondaryAccent
            )
        }
    }

    if (showExportDialog && exportedMarkdown != null) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("研学报告已保存") },
            content = {
                Text(
                    text = "文件路径：${exportedPath.orEmpty()}\n\n${exportedMarkdown!!.take(480)}...",
                    style = PicoTheme.typography.bodySmall
                )
            },
            buttons = {
                Button(
                    onClick = { showExportDialog = false }
                ) {
                    Text("关闭")
                }
                Button(
                    onClick = {
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/markdown"
                                putExtra(Intent.EXTRA_SUBJECT, "砚境空间 · ${artifact.titleZh} 研学报告")
                                putExtra(Intent.EXTRA_TEXT, exportedMarkdown)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, "分享砚境空间研学报告")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        showExportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryAccent,
                        contentColor = palette.accentForeground
                    )
                ) {
                    Text("系统分享")
                }
            }
        )
    }
}
