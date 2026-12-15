package com.divyalokk.gitstack

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- shared

@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.FolderOpen,
    action: (@Composable () -> Unit)? = null
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier, count: Int? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    "$count",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SoftCard(
    color: Color,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(modifier.fillMaxWidth(), shape = shape, color = color) {
        Column(content = content)
    }
}

@Composable
private fun Divider1() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun TintedIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun InputDialog(
    title: String,
    label: String,
    confirmText: String,
    onDismiss: () -> Unit,
    initial: String = "",
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) {
                Text(confirmText)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------- files

/** UI model for one row; [file] is null only in previews. */
data class FileEntryUi(val name: String, val isDir: Boolean, val file: File? = null)

private fun extOf(name: String): String = name.substringAfterLast('.', "")

private fun hasExt(name: String, vararg exts: String): Boolean {
    val e = extOf(name)
    return exts.any { e.equals(it, ignoreCase = true) }
}

private fun visualFor(name: String, isDir: Boolean): Pair<ImageVector, Color> = when {
    isDir -> Icons.Outlined.Folder to Color(0xFFF59E0B)
    hasExt(name, "html", "htm") -> Icons.Outlined.Code to Color(0xFFEA580C)
    hasExt(name, "css", "scss") -> Icons.Outlined.Code to Color(0xFF2563EB)
    hasExt(name, "js", "ts", "json") -> Icons.Outlined.Code to Color(0xFFCA8A04)
    hasExt(name, "kt", "java", "py", "xml", "gradle") -> Icons.Outlined.Code to Color(0xFF7C3AED)
    hasExt(name, "png", "jpg", "jpeg", "gif", "webp", "svg") -> Icons.Outlined.Image to Color(0xFF16A34A)
    else -> Icons.Outlined.Description to Color(0xFF64748B)
}

@Composable
private fun FileRow(
    entry: FileEntryUi,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val (icon, tint) = visualFor(entry.name, entry.isDir)
    val ext = extOf(entry.name)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIcon(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (entry.isDir) "Folder" else if (ext.isEmpty()) "File" else "$ext file",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (menu) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menu = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}

/** Results of a whole-project text search; the matched text is highlighted in each snippet. */
@Composable
private fun SearchResults(
    query: String,
    hits: List<SearchHit>,
    searching: Boolean,
    onHit: (SearchHit) -> Unit
) {
    val q = query.trim()
    if (q.isEmpty()) {
        Text(
            "Type to search inside every file of this repository",
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val highlight = MaterialTheme.colorScheme.primaryContainer
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
        item {
            Text(
                if (searching) "Searching…"
                else if (hits.isEmpty()) "No results"
                else "${hits.size}${if (hits.size >= 300) "+" else ""} results",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(hits) { h ->
            Column(
                Modifier.fillMaxWidth().clickable { onHit(h) }.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    "${h.path}:${h.line}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val idx = h.text.indexOf(q, ignoreCase = true)
                Text(
                    buildAnnotatedString {
                        if (idx < 0) append(h.text) else {
                            append(h.text.substring(0, idx))
                            withStyle(SpanStyle(background = highlight, fontWeight = FontWeight.Bold)) {
                                append(h.text.substring(idx, idx + q.length))
                            }
                            append(h.text.substring(idx + q.length))
                        }
                    },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun FilesContent(
    title: String,
    entries: List<FileEntryUi>,
    canGoUp: Boolean,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onUp: () -> Unit,
    onOpen: (FileEntryUi) -> Unit,
    onRename: (FileEntryUi) -> Unit,
    onDelete: (FileEntryUi) -> Unit,
    onDeleteRepo: () -> Unit,
    modifier: Modifier = Modifier,
    contentSearch: Boolean = false,
    hits: List<SearchHit> = emptyList(),
    searching: Boolean = false,
    onContentSearchChange: (Boolean) -> Unit = {},
    onHit: (SearchHit) -> Unit = {}
) {
    Column(modifier.fillMaxSize()) {
        if (searchVisible) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(if (contentSearch) "Search text in all files" else "Search in this folder")
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !contentSearch,
                        onClick = { onContentSearchChange(false) },
                        label = { Text("File names") }
                    )
                    FilterChip(
                        selected = contentSearch,
                        onClick = { onContentSearchChange(true) },
                        label = { Text("Text in project") }
                    )
                }
            }
        }

        if (searchVisible && contentSearch) {
            SearchResults(searchQuery, hits, searching, onHit)
            return@Column
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.AccountTree,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDeleteRepo) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete repository",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (canGoUp) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onUp)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TintedIcon(Icons.Outlined.ArrowUpward, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text("Parent folder", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            items(entries, key = { it.file?.absolutePath ?: it.name }) { e ->
                FileRow(
                    entry = e,
                    onOpen = { onOpen(e) },
                    onRename = { onRename(e) },
                    onDelete = { onDelete(e) }
                )
            }
            if (entries.isEmpty()) {
                item {
                    Text(
                        "This folder is empty",
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun FilesScreen(vm: AppViewModel, onFileOpened: () -> Unit, modifier: Modifier = Modifier) {
    val repo = vm.currentRepo
    val dir = vm.currentDir
    var confirmDelete by remember { mutableStateOf<File?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }

    renameTarget?.let { target ->
        InputDialog(
            title = "Rename",
            label = "New name",
            confirmText = "Rename",
            onDismiss = { renameTarget = null },
            initial = target.name
        ) { value ->
            renameTarget = null
            vm.renameEntry(target, value)
        }
    }

    if (repo == null || dir == null) {
        EmptyState(
            "No repository yet",
            "Tap + to clone or create one",
            modifier,
            icon = Icons.Outlined.AccountTree
        )
    } else {
        val query = vm.searchQuery.trim()
        val shown =
            if (query.isEmpty()) vm.entries
            else vm.entries.filter { it.name.contains(query, ignoreCase = true) }
        val rel = dir.relativeTo(repo).path
        val title = if (rel.isEmpty()) repo.name else "${repo.name}/$rel"

        FilesContent(
            title = title,
            entries = shown.map { FileEntryUi(it.name, it.isDirectory, it) },
            canGoUp = vm.canGoUp,
            searchVisible = vm.searchVisible,
            searchQuery = vm.searchQuery,
            onSearchChange = { vm.updateSearch(it) },
            contentSearch = vm.contentSearch,
            hits = vm.hits,
            searching = vm.searching,
            onContentSearchChange = { vm.useContentSearch(it) },
            onHit = { h -> vm.openAt(h.file, h.line, onFileOpened) },
            onUp = { vm.goUp() },
            onOpen = { e ->
                val f = e.file
                if (f != null) {
                    if (e.isDir) vm.openDir(f) else vm.open(f, onFileOpened)
                }
            },
            onRename = { e -> renameTarget = e.file },
            onDelete = { e -> confirmDelete = e.file },
            onDeleteRepo = { confirmDelete = repo },
            modifier = modifier
        )

        confirmDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { Text("Delete ${target.name}?") },
                text = {
                    Text(
                        if (target == repo) "This removes the repository from the phone."
                        else "This cannot be undone."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (target == repo) vm.deleteRepo(target) else vm.deleteEntry(target)
                        confirmDelete = null
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
            )
        }
    }
}

// ---------------------------------------------------------------- editor

@Composable
fun EditorHeader(name: String, dirty: Boolean, modifier: Modifier = Modifier) {
    val (icon, tint) = visualFor(name, false)
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val statusColor = if (dirty) StatusAmber else StatusGreen
            Surface(shape = CircleShape, color = statusColor.copy(alpha = 0.14f)) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (dirty) "Unsaved" else "Saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/** Row of open files; tap to switch, X to close. */
@Composable
fun EditorTabs(
    tabs: List<File>,
    active: File?,
    dirty: Boolean,
    onSelect: (File) -> Unit,
    onClose: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { f ->
            val isActive = f == active
            Surface(
                onClick = { onSelect(f) },
                shape = MaterialTheme.shapes.small,
                color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    Modifier.padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isActive && dirty) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(StatusAmber))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        f.name,
                        modifier = Modifier.widthIn(max = 140.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = { onClose(f) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Close ${f.name}",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val file = vm.openFile
    if (file == null) {
        EmptyState("No file open", "Pick a file from the Files tab", modifier, icon = Icons.Outlined.Description)
    } else {
        // Re-read the latest text when this tab is re-entered so unsaved edits survive tab switches
        val initial = remember(file, vm.fileText) { vm.editorText }
        Column(modifier.fillMaxSize()) {
            if (vm.tabs.size > 1) {
                EditorTabs(
                    tabs = vm.tabs,
                    active = file,
                    dirty = vm.dirty,
                    onSelect = { if (it != file) vm.open(it) },
                    onClose = { vm.closeTab(it) }
                )
            }
            EditorHeader(name = file.name, dirty = vm.dirty)
            CodeEditor(
                file = file,
                text = initial,
                onChange = { vm.onEditorChanged(it) },
                modifier = Modifier.fillMaxSize(),
                jumpToLine = vm.jumpLine,
                onJumpConsumed = { vm.consumeJump() }
            )
        }
    }
}

// ---------------------------------------------------------------- git

private fun changeColor(kind: String): Color = when (kind) {
    "New", "Added" -> StatusGreen
    "Modified" -> StatusAmber
    "Deleted", "Removed", "Conflict" -> StatusRed
    else -> StatusBlue
}

/** One changed file: tap for its diff, the +/- button stages or unstages it, the menu has the rest. */
@Composable
private fun ChangeRow(
    c: FileChange,
    onDiff: () -> Unit,
    onToggleStage: () -> Unit,
    onDiscard: () -> Unit,
    onResolve: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val color = changeColor(c.kind)
    val conflict = c.kind == "Conflict"
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = if (conflict) onResolve else onDiff)
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = MaterialTheme.shapes.extraSmall, color = color.copy(alpha = 0.14f)) {
            Text(
                c.kind,
                modifier = Modifier.width(72.dp).padding(vertical = 3.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            c.path,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!conflict) {
            IconButton(onClick = onToggleStage) {
                Icon(
                    if (c.staged) Icons.Outlined.Remove else Icons.Outlined.Add,
                    contentDescription = if (c.staged) "Unstage" else "Stage",
                    tint = if (c.staged) StatusAmber else StatusGreen
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (menu) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                    if (conflict) {
                        DropdownMenuItem(
                            text = { Text("Resolve conflicts") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = { menu = false; onResolve() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("View diff") },
                            leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                            onClick = { menu = false; onDiff() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (c.staged) "Unstage" else "Stage") },
                            leadingIcon = {
                                Icon(
                                    if (c.staged) Icons.Outlined.Remove else Icons.Outlined.Add,
                                    contentDescription = null
                                )
                            },
                            onClick = { menu = false; onToggleStage() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Discard changes") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = { menu = false; onDiscard() }
                    )
                }
            }
        }
    }
}

@Composable
fun GitContent(
    repoName: String,
    info: GitInfo,
    busy: Boolean,
    onPull: () -> Unit,
    onPush: () -> Unit,
    onRefresh: () -> Unit,
    onBranches: () -> Unit,
    modifier: Modifier = Modifier,
    formatTime: (Long) -> String = { it.toString() },
    onCommitPush: () -> Unit = {},
    onDiff: (FileChange) -> Unit = {},
    onStage: (FileChange) -> Unit = {},
    onUnstage: (FileChange) -> Unit = {},
    onDiscard: (FileChange) -> Unit = {},
    onResolve: (FileChange) -> Unit = {},
    onStageAll: () -> Unit = {},
    onUnstageAll: () -> Unit = {},
    onCommit: (CommitInfo) -> Unit = {}
) {
    val staged = info.changes.filter { it.staged }
    val unstaged = info.changes.filter { !it.staged }
    val changeRow: @Composable (FileChange) -> Unit = { c ->
        ChangeRow(
            c = c,
            onDiff = { onDiff(c) },
            onToggleStage = { if (c.staged) onUnstage(c) else onStage(c) },
            onDiscard = { onDiscard(c) },
            onResolve = { onResolve(c) }
        )
    }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SoftCard(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        repoName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            modifier = Modifier.clickable(onClick = onBranches)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.AccountTree,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    info.branch,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onBranches) { Text("Branches (${info.branches.size})") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = onPull, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Pull")
                        }
                        Button(onClick = onPush, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Push")
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = "Refresh",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (staged.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Staged", count = staged.size)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onUnstageAll) { Text("Unstage all") }
                }
            }
            item {
                SoftCard(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    for (i in staged.indices) {
                        if (i > 0) Divider1()
                        changeRow(staged[i])
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("Changes", count = unstaged.size)
                Spacer(Modifier.weight(1f))
                if (unstaged.any { it.kind != "Conflict" }) {
                    TextButton(onClick = onStageAll) { Text("Stage all") }
                }
            }
        }
        item {
            SoftCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                if (info.changes.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusGreen)
                        Spacer(Modifier.width(12.dp))
                        Text("Working tree clean", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    if (unstaged.isEmpty()) {
                        Text(
                            "Everything is staged",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (i in unstaged.indices) {
                        if (i > 0) Divider1()
                        changeRow(unstaged[i])
                    }
                    Button(
                        onClick = onCommitPush,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (staged.isNotEmpty()) "Commit staged & Push" else "Commit all & Push")
                    }
                }
            }
        }

        item { SectionTitle("Recent commits", count = info.commits.size, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) }
        item {
            SoftCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                if (info.commits.isEmpty()) {
                    Text(
                        "No commits yet",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    for (i in info.commits.indices) {
                        val c = info.commits[i]
                        if (i > 0) Divider1()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onCommit(c) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    c.message,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${c.author} · ${formatTime(c.time)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    c.id,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GitScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val repo = vm.currentRepo
    val info = vm.gitInfo
    var showBranches by remember { mutableStateOf(false) }
    var showCommitPush by remember { mutableStateOf(false) }
    var discardTarget by remember { mutableStateOf<FileChange?>(null) }

    when {
        repo == null -> EmptyState(
            "No repository",
            "Clone or create one from the Files tab",
            modifier,
            icon = Icons.Outlined.AccountTree
        )
        info == null -> EmptyState(
            "Loading git info",
            "Not a git repository, or still loading",
            modifier,
            icon = Icons.Outlined.History,
            action = { OutlinedButton(onClick = { vm.refreshGit() }) { Text("Refresh") } }
        )
        else -> {
            val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }
            GitContent(
                repoName = repo.name,
                info = info,
                busy = vm.busy,
                onPull = { vm.pull() },
                onPush = { vm.push() },
                onRefresh = { vm.refreshGit() },
                onBranches = { showBranches = true },
                modifier = modifier,
                formatTime = { fmt.format(Date(it)) },
                onCommitPush = { showCommitPush = true },
                onDiff = { vm.showDiff(it) },
                onStage = { vm.stage(it.path) },
                onUnstage = { vm.unstage(it.path) },
                onDiscard = { discardTarget = it },
                onResolve = { vm.openConflict(it.path) },
                onStageAll = { vm.stageAll() },
                onUnstageAll = { vm.unstageAll() },
                onCommit = { vm.showCommit(it) }
            )

            discardTarget?.let { target ->
                AlertDialog(
                    onDismissRequest = { discardTarget = null },
                    title = { Text("Discard changes?") },
                    text = {
                        Text(
                            if (target.kind == "New") "${target.path} is a new file and will be deleted. This cannot be undone."
                            else "Your edits to ${target.path} will be lost. This cannot be undone."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.discard(target)
                            discardTarget = null
                        }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { discardTarget = null }) { Text("Cancel") } }
                )
            }

            if (showCommitPush) {
                InputDialog(
                    title = "Commit & Push",
                    label = "Commit message",
                    confirmText = "Commit & Push",
                    onDismiss = { showCommitPush = false }
                ) { value ->
                    showCommitPush = false
                    vm.commitAndPush(value)
                }
            }

            if (showBranches) {
                BranchDialog(
                    info = info,
                    onDismiss = { showBranches = false },
                    onCheckout = { vm.checkout(it); showBranches = false },
                    onCreate = { vm.createBranch(it); showBranches = false }
                )
            }
        }
    }
}

@Composable
fun BranchDialog(
    info: GitInfo,
    onDismiss: () -> Unit,
    onCheckout: (String) -> Unit,
    onCreate: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Branches") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New branch") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onCreate(newName) }, enabled = newName.isNotBlank()) {
                        Text("Create")
                    }
                }
                Spacer(Modifier.height(8.dp))
                info.branches.forEach { b ->
                    val current = b == info.branch
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onCheckout(b) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (current) Icons.Outlined.CheckCircle else Icons.Outlined.AccountTree,
                            contentDescription = null,
                            tint = if (current) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            b,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

// ---------------------------------------------------------------- settings

@Composable
private fun SettingsCard(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    SoftCard(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIcon(icon, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

/** Category heading that groups the settings cards below it. */
@Composable
private fun SettingsSectionHeader(title: String, subtitle: String, first: Boolean = false) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = if (first) 0.dp else 12.dp, bottom = 0.dp)
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SettingsForm(
    user: String,
    onUser: (String) -> Unit,
    token: String,
    onToken: (String) -> Unit,
    name: String,
    onName: (String) -> Unit,
    email: String,
    onEmail: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeMode: (ThemeMode) -> Unit = {},
    appVersion: String = "",
    updateStatus: UpdateStatus = UpdateStatus.Idle,
    onCheckUpdate: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {}
) {
    var showToken by remember { mutableStateOf(false) }
    val scrollModifier = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(
        modifier
            .fillMaxSize()
            .then(scrollModifier)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSectionHeader("General", "How the app looks", first = true)
        SettingsCard("Appearance", Icons.Outlined.Palette) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                "System follows your phone's light/dark setting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsSectionHeader("Git account", "Sign-in and commit identity")
        SettingsCard("GitHub access", Icons.Outlined.Lock) {
            OutlinedTextField(
                value = user,
                onValueChange = onUser,
                label = { Text("Username") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = token,
                onValueChange = onToken,
                label = { Text("Personal access token") },
                leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showToken) "Hide token" else "Show token"
                        )
                    }
                },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Create a token in GitHub > Settings > Developer settings with the 'repo' scope. " +
                    "It is stored encrypted on this device and only used for clone, pull and push.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard("Commit author", Icons.Outlined.Person) {
            OutlinedTextField(
                value = name,
                onValueChange = onName,
                label = { Text("Name") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = email,
                onValueChange = onEmail,
                label = { Text("Email") },
                leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = onSave,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save settings")
        }

        if (appVersion.isNotBlank()) {
            SettingsSectionHeader("App", "Updates and information")
            SettingsCard("App update", Icons.Outlined.CloudDownload) {
                UpdateSectionContent(
                    status = updateStatus,
                    currentVersion = appVersion,
                    onCheck = onCheckUpdate,
                    onDownload = onDownloadUpdate
                )
            }
            SettingsCard("About", Icons.Outlined.Info) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("App version", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        appVersion,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val uriHandler = LocalUriHandler.current
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Telegram", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "t.me/gitstac",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { uriHandler.openUri("https://t.me/gitstac") }
                    )
                }
            }
        }
        Spacer(Modifier.height(72.dp))
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val saved = vm.credentials
    var user by remember { mutableStateOf(saved.username) }
    var token by remember { mutableStateOf(saved.token) }
    var name by remember { mutableStateOf(saved.authorName) }
    var email by remember { mutableStateOf(saved.authorEmail) }

    SettingsForm(
        user = user, onUser = { user = it },
        token = token, onToken = { token = it },
        name = name, onName = { name = it },
        email = email, onEmail = { email = it },
        onSave = {
            vm.saveCredentials(GitCredentials(user.trim(), token.trim(), name.trim(), email.trim()))
        },
        modifier = modifier,
        themeMode = vm.themeMode,
        onThemeMode = { vm.setTheme(it) },
        appVersion = vm.appVersion,
        updateStatus = vm.updateStatus,
        onCheckUpdate = { vm.checkForUpdateNow() },
        onDownloadUpdate = { vm.downloadUpdate() }
    )
}
