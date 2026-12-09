package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ai.ScanTraceEntry
import com.example.data.ai.ScanTraceStore
import com.example.data.ai.TraceLevel
import com.example.ui.theme.*

@Composable
fun ScanTraceViewerPanel(
    entries: List<ScanTraceEntry>,
    onClearLogs: () -> Unit,
    onLogsCopied: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") maxListHeightDp: Int = 260
) {
    val clipboardManager = LocalClipboardManager.current
    var showFullDialog by remember { mutableStateOf(false) }

    // Show the latest scan's full trace (or last 20 lines) inline without nested scrolling
    // so parent screen scrolling flows naturally across ML Kit, LiteRT Vision, Offline Dex, and Cloud lines.
    val visibleEntries = remember(entries) {
        if (entries.isEmpty()) {
            emptyList()
        } else {
            val latestTraceId = entries.lastOrNull { !it.traceId.isNullOrBlank() }?.traceId
            val latestScanLines = if (latestTraceId != null) {
                entries.filter { it.traceId == latestTraceId }
            } else {
                emptyList()
            }
            if (latestScanLines.isNotEmpty() && latestScanLines.size <= 24) {
                val lastScanStartIndex = entries.indexOfFirst { it.id == latestScanLines.first().id }
                val trailingGlobalLines = if (lastScanStartIndex >= 0) {
                    entries.drop(lastScanStartIndex)
                } else {
                    entries.takeLast(20)
                }
                trailingGlobalLines.takeLast(24)
            } else {
                entries.takeLast(20)
            }
        }
    }

    if (showFullDialog) {
        FullScanTraceDialog(
            entries = entries,
            onDismiss = { showFullDialog = false },
            onCopyAll = {
                if (entries.isNotEmpty()) {
                    clipboardManager.setText(AnnotatedString(ScanTraceStore.formatAllForClipboard()))
                    onLogsCopied()
                }
            },
            onClearLogs = onClearLogs
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("scan_trace_viewer_panel"),
        shape = RoundedCornerShape(18.dp),
        color = InkCharcoal,
        border = BorderStroke(1.dp, CobaltBlue.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BugReport,
                        contentDescription = "Scan debug trace",
                        tint = ElectricGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Scan Trace (${entries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { showFullDialog = true },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("expand_scan_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInFull,
                            contentDescription = "Expand full scan trace",
                            tint = if (entries.isNotEmpty()) ElectricGold else Color.White.copy(alpha = 0.38f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (entries.isNotEmpty()) {
                                clipboardManager.setText(AnnotatedString(ScanTraceStore.formatAllForClipboard()))
                                onLogsCopied()
                            }
                        },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("copy_scan_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy scan logs",
                            tint = if (entries.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.38f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClearLogs,
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_scan_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear scan logs",
                            tint = if (entries.isNotEmpty()) DangerRedSoft else Color.White.copy(alpha = 0.38f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "No scan trace events recorded yet. Pick a photo on the Scanner screen to watch the Observer, Vision Pack, Offline Dex, and Cloud trace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            } else {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleEntries.forEach { entry ->
                            TraceEntryLine(entry = entry)
                        }
                    }
                }

                if (entries.size > visibleEntries.size) {
                    TextButton(
                        onClick = { showFullDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("view_all_scan_logs_button")
                    ) {
                        Text(
                            text = "Showing latest ${visibleEntries.size} of ${entries.size} entries — Tap to view full history",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricGold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceEntryLine(entry: ScanTraceEntry) {
    val levelColor = when (entry.level) {
        TraceLevel.DEBUG -> Color(0xFF93C5FD)
        TraceLevel.INFO -> Color(0xFF86EFAC)
        TraceLevel.WARN -> Color(0xFFFDE047)
        TraceLevel.ERROR -> Color(0xFFFCA5A5)
    }
    Text(
        text = entry.formatLine(),
        color = levelColor,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
}

@Composable
private fun FullScanTraceDialog(
    entries: List<ScanTraceEntry>,
    onDismiss: () -> Unit,
    onCopyAll: () -> Unit,
    onClearLogs: () -> Unit
) {
    var newestFirst by remember { mutableStateOf(false) }
    val displayed = remember(entries, newestFirst) {
        if (newestFirst) entries.asReversed() else entries
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("full_scan_trace_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = InkCharcoal,
            border = BorderStroke(1.dp, CobaltBlue.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Full Trace (${entries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { newestFirst = !newestFirst },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_trace_order_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = "Toggle log order",
                                tint = ElectricGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (newestFirst) "Newest" else "Chrono",
                                color = ElectricGold,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        IconButton(
                            onClick = onCopyAll,
                            enabled = entries.isNotEmpty(),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy all scan logs",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onClearLogs,
                            enabled = entries.isNotEmpty(),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear all scan logs",
                                tint = DangerRedSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_full_trace_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close trace dialog",
                                tint = Color.White
                            )
                        }
                    }
                }

                SelectionContainer(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayed, key = { it.id }) { entry ->
                            TraceEntryLine(entry = entry)
                        }
                    }
                }
            }
        }
    }
}
