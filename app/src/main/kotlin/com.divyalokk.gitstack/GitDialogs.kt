package com.divyalokk.gitstack

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private const val MAX_DIFF_LINES = 4000

@Composable
private fun DialogTopBar(title: String, subtitle: String, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Close")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatPill(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
private fun DiffLine(line: String) {
    val scheme = MaterialTheme.colorScheme
    val isFile = line.startsWith("diff --git")
    val isMeta = line.startsWith("+++") || line.startsWith("---") || line.startsWith("index ") ||
        line.startsWith("new file") || line.startsWith("deleted file") || line.startsWith("similarity") ||
        line.startsWith("rename ") || line.startsWith("old mode") || line.startsWith("new mode")
    val (bg, fg) = when {
        isFile -> scheme.primaryContainer to scheme.onPrimaryContainer
        isMeta -> Color.Transparent to scheme.onSurfaceVariant
        line.startsWith("@@") -> StatusBlue.copy(alpha = 0.12f) to StatusBlue
        line.startsWith("+") -> StatusGreen.copy(alpha = 0.16f) to scheme.onSurface
        line.startsWith("-") -> StatusRed.copy(alpha = 0.16f) to scheme.onSurface
        else -> Color.Transparent to scheme.onSurface
    }
    Text(
        line.ifEmpty { " " },
        modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 8.dp, vertical = 1.dp),
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = if (isFile) FontWeight.SemiBold else FontWeight.Normal,
        color = fg,
        softWrap = false
    )
}

/** Full-screen unified-diff viewer with green/red lines, used for file changes and commits. */
@Composable
fun DiffDialog(view: DiffView, onClose: () -> Unit) {
    val all = remember(view.text) { view.text.split("\n") }
    val lines = remember(all) {
        if (all.size > MAX_DIFF_LINES) all.take(MAX_DIFF_LINES) + "… diff truncated (${all.size} lines)" else all
    }
    val added = remember(all) { all.count { it.startsWith("+") && !it.startsWith("+++") } }
    val removed = remember(all) { all.count { it.startsWith("-") && !it.startsWith("---") } }
    val files = remember(all) { all.count { it.startsWith("diff --git") } }
    val vs = rememberScrollState()
    val hs = rememberScrollState()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                DialogTopBar(view.title, view.subtitle, onClose)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (files > 0) StatPill("$files file${if (files == 1) "" else "s"}", StatusBlue)
                    StatPill("+$added", StatusGreen)
                    StatPill("-$removed", StatusRed)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(vs).horizontalScroll(hs)) {
                    Column(Modifier.width(IntrinsicSize.Max)) {
                        lines.forEach { DiffLine(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(label: String, lines: List<String>, color: Color) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth().background(color.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = 0.07f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            val shown = lines.take(40)
            Text(
                if (lines.isEmpty()) "(empty)" else shown.joinToString("\n") + if (lines.size > 40) "\n…" else "",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                softWrap = false,
                color = if (lines.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Lets the user pick "mine", "theirs" or both for every merge-conflict hunk of a file. */
@Composable
fun ConflictDialog(
    fileName: String,
    segments: List<Segment>,
    onApply: (List<ConflictChoice>) -> Unit,
    onClose: () -> Unit
) {
    val hunks = remember(segments) { segments.filterIsInstance<ConflictSeg>() }
    val choices = remember(segments) {
        mutableStateListOf<ConflictChoice?>().apply { repeat(hunks.size) { add(null) } }
    }
    val done = choices.count { it != null }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                DialogTopBar("Resolve $fileName", "$done of ${hunks.size} conflicts resolved", onClose)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { for (i in choices.indices) choices[i] = ConflictChoice.OURS }) {
                        Text("All mine")
                    }
                    TextButton(onClick = { for (i in choices.indices) choices[i] = ConflictChoice.THEIRS }) {
                        Text("All theirs")
                    }
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    itemsIndexed(hunks) { i, h ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Column(Modifier.padding(bottom = 8.dp)) {
                                Text(
                                    "Conflict ${i + 1}",
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                CodeBlock("Mine  ${h.oursLabel}".trim(), h.ours, StatusGreen)
                                Spacer(Modifier.height(6.dp))
                                CodeBlock("Theirs  ${h.theirsLabel}".trim(), h.theirs, StatusBlue)
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = choices[i] == ConflictChoice.OURS,
                                        onClick = { choices[i] = ConflictChoice.OURS },
                                        label = { Text("Mine") }
                                    )
                                    FilterChip(
                                        selected = choices[i] == ConflictChoice.THEIRS,
                                        onClick = { choices[i] = ConflictChoice.THEIRS },
                                        label = { Text("Theirs") }
                                    )
                                    FilterChip(
                                        selected = choices[i] == ConflictChoice.BOTH,
                                        onClick = { choices[i] = ConflictChoice.BOTH },
                                        label = { Text("Both") }
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = { onApply(choices.map { it ?: ConflictChoice.OURS }) },
                    enabled = done == hunks.size,
                    modifier = Modifier.fillMaxWidth().padding(12.dp).height(50.dp)
                ) {
                    Text("Save & mark resolved")
                }
            }
        }
    }
}
