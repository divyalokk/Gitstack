package com.divyalokk.gitstack

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val dark = vm.themeMode.isDark()
            // Keep status/navigation bar icons readable when the chosen theme differs from the system one.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                    ) { dark }
                )
                onDispose {}
            }
            GitstackTheme(dark = dark) {
                Home(vm)
            }
        }
    }
}

private data class NavItem(val label: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("Files", Icons.Outlined.Folder),
    NavItem("Editor", Icons.Outlined.Code),
    NavItem("Git", Icons.Outlined.AccountTree),
    NavItem("Settings", Icons.Outlined.Settings)
)

private const val EDITOR_PAGE = 1

private enum class InputKind(val title: String, val label: String, val action: String) {
    NEW_FILE("New file", "File name (e.g. main.kt)", "Create"),
    NEW_FOLDER("New folder", "Folder name", "Create"),
    CLONE("Clone repository", "HTTPS URL", "Clone"),
    NEW_REPO("New repository", "Repository name", "Create"),
    COMMIT("Commit changes", "Commit message", "Commit")
}

@Composable
private fun AppFab(icon: ImageVector, description: String, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.large
    ) {
        Icon(icon, contentDescription = description)
    }
}

private fun indexAt(x: Float, width: Int): Int {
    if (width <= 0) return 0
    return (x / (width.toFloat() / navItems.size)).toInt().coerceIn(0, navItems.size - 1)
}

/**
 * Telegram-style bottom bar: a pill slides under the tabs while the pager moves, and the bar itself
 * can be tapped or dragged sideways to scrub between tabs.
 */
@Composable
private fun SlidingBottomBar(pagerState: PagerState, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainer,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp
    ) {
        BoxWithConstraints(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .height(60.dp)
                .pointerInput(Unit) {
                    detectTapGestures { o -> onSelect(indexAt(o.x, size.width)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> onSelect(indexAt(o.x, size.width)) }
                    ) { change, _ ->
                        change.consume()
                        onSelect(indexAt(change.position.x, size.width))
                    }
                }
        ) {
            val itemWidth = maxWidth / navItems.size
            // Sliding pill; position is read inside the offset lambda so only layout re-runs per frame.
            Box(
                Modifier
                    .offset {
                        val pos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        IntOffset((itemWidth.toPx() * pos).roundToInt(), 0)
                    }
                    .width(itemWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(scheme.primaryContainer)
            )
            Row(Modifier.fillMaxSize()) {
                val pos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                navItems.forEachIndexed { index, item ->
                    val f = (1f - abs(pos - index)).coerceIn(0f, 1f)
                    val tint = lerp(scheme.onSurfaceVariant, scheme.onPrimaryContainer, f)
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = f > 0.5f
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.graphicsLayer {
                                val s = 1f + 0.12f * f
                                scaleX = s
                                scaleY = s
                            }
                        )
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (f > 0.5f) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAction(icon: ImageVector, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(vm: AppViewModel = viewModel()) {
    val pagerState = rememberPagerState { navItems.size }
    val scope = rememberCoroutineScope()
    val focus: FocusManager = LocalFocusManager.current
    val selectedIndex = pagerState.currentPage
    var showAdd by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf<InputKind?>(null) }
    var repoMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // System picker: any file or image from the device, several at once.
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> vm.importFiles(uris) }

    fun goTo(index: Int) {
        if (index != pagerState.targetPage) scope.launch { pagerState.animateScrollToPage(index) }
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage == 2) vm.refreshGit()
    }

    // Drop focus (and the keyboard) once the editor has been left.
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != EDITOR_PAGE) focus.clearFocus()
    }

    BackHandler(enabled = selectedIndex == 0 && vm.canGoUp) { vm.goUp() }
    BackHandler(enabled = selectedIndex != 0) { goTo(0) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Image(
                        painter = painterResource(R.drawable.gitstack_logo),
                        contentDescription = "Gitstack logo",
                        modifier = Modifier.height(36.dp),
                        contentScale = ContentScale.Fit
                    )
                },
                navigationIcon = {
                    Box {
                        IconButton(onClick = { repoMenu = true }) {
                            Icon(Icons.Default.Menu, contentDescription = "Repositories")
                        }
                        DropdownMenu(expanded = repoMenu, onDismissRequest = { repoMenu = false }) {
                            if (vm.repos.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No repositories yet") },
                                    onClick = { repoMenu = false }
                                )
                            }
                            vm.repos.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text(if (r == vm.currentRepo) "✓ ${r.name}" else r.name) },
                                    onClick = {
                                        repoMenu = false
                                        vm.selectRepo(r)
                                        goTo(0)
                                    }
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.preview() }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Preview HTML + CSS + JS")
                    }
                    IconButton(onClick = {
                        vm.toggleSearch()
                        goTo(0)
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = { SlidingBottomBar(pagerState) { goTo(it) } },
        floatingActionButton = {
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut())
                },
                label = "fab"
            ) { page ->
                when (page) {
                    0 -> AppFab(Icons.Default.Add, "Add") { showAdd = true }
                    1 -> {
                        if (vm.openFile != null) AppFab(Icons.Default.Check, "Save") { vm.save() }
                    }
                    2 -> {
                        if (vm.currentRepo != null) {
                            AppFab(Icons.Default.Check, "Commit") { input = InputKind.COMMIT }
                        }
                    }
                    else -> {}
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // Keep every tab composed so the editor keeps its cursor and scroll position.
                beyondViewportPageCount = navItems.size,
                // The code editor scrolls sideways itself, so swiping away from it is left to the bar.
                userScrollEnabled = selectedIndex != EDITOR_PAGE
            ) { page ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val off = abs(pagerState.currentPage - page + pagerState.currentPageOffsetFraction)
                            alpha = 1f - 0.4f * off.coerceIn(0f, 1f)
                        }
                ) {
                    when (page) {
                        0 -> FilesScreen(vm, onFileOpened = { goTo(EDITOR_PAGE) })
                        1 -> EditorScreen(vm)
                        2 -> GitScreen(vm)
                        else -> SettingsScreen(vm)
                    }
                }
            }
        }
    }

    vm.updateInfo?.let { u ->
        UpdateDialog(
            info = u,
            status = vm.updateStatus,
            currentVersion = vm.appVersion,
            onDownload = { vm.downloadUpdate() },
            onDismiss = { vm.dismissUpdate() }
        )
    }

    vm.imageFile?.let { img ->
        ImageViewerDialog(file = img, onClose = { vm.closeImage() })
    }

    vm.previewHtml?.let { html ->
        PreviewDialog(
            title = vm.previewTitle,
            html = html,
            onRefresh = { vm.preview() },
            onClose = { vm.closePreview() }
        )
    }

    vm.diffView?.let { d ->
        DiffDialog(view = d, onClose = { vm.closeDiff() })
    }

    vm.conflictFile?.let { f ->
        ConflictDialog(
            fileName = f.name,
            segments = vm.conflictSegments,
            onApply = { vm.applyConflict(it) },
            onClose = { vm.closeConflict() }
        )
    }

    if (showAdd) {
        val hasRepo = vm.currentRepo != null
        ModalBottomSheet(onDismissRequest = { showAdd = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(
                    "Add",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                if (hasRepo) {
                    AddAction(Icons.Outlined.Description, "New file") {
                        showAdd = false; input = InputKind.NEW_FILE
                    }
                    AddAction(Icons.Outlined.CreateNewFolder, "New folder") {
                        showAdd = false; input = InputKind.NEW_FOLDER
                    }
                    AddAction(Icons.Outlined.FileUpload, "Import file or image") {
                        showAdd = false; importLauncher.launch(arrayOf("*/*"))
                    }
                }
                AddAction(Icons.Outlined.CloudDownload, "Clone repository") {
                    showAdd = false; input = InputKind.CLONE
                }
                AddAction(Icons.Outlined.AccountTree, "New repository") {
                    showAdd = false; input = InputKind.NEW_REPO
                }
            }
        }
    }

    input?.let { kind ->
        InputDialog(
            title = kind.title,
            label = kind.label,
            confirmText = kind.action,
            onDismiss = { input = null }
        ) { value ->
            input = null
            when (kind) {
                InputKind.NEW_FILE -> vm.createFile(value) { goTo(EDITOR_PAGE) }
                InputKind.NEW_FOLDER -> vm.createFolder(value)
                InputKind.CLONE -> {
                    vm.cloneRepo(value)
                    goTo(0)
                }
                InputKind.NEW_REPO -> {
                    vm.initRepo(value)
                    goTo(0)
                }
                InputKind.COMMIT -> vm.commit(value)
            }
        }
    }
}
