package com.divyalokk.gitstack

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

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
    NavItem("Files", Icons.Default.Home),
    NavItem("Editor", Icons.Default.Edit),
    NavItem("Git", Icons.Default.Share),
    NavItem("Settings", Icons.Default.Settings)
)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(vm: AppViewModel = viewModel()) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf<InputKind?>(null) }
    var repoMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    LaunchedEffect(selectedIndex) {
        if (selectedIndex == 2) vm.refreshGit()
    }

    BackHandler(enabled = selectedIndex == 0 && vm.canGoUp) { vm.goUp() }
    BackHandler(enabled = selectedIndex != 0) { selectedIndex = 0 }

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
                                        selectedIndex = 0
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
                        selectedIndex = 0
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
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                navItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedIndex == index,
                        onClick = { selectedIndex = index },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        },
        floatingActionButton = {
            when (selectedIndex) {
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
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxSize()) {
                when (selectedIndex) {
                    0 -> FilesScreen(vm, onFileOpened = { selectedIndex = 1 })
                    2 -> GitScreen(vm)
                    3 -> SettingsScreen(vm)
                    else -> Unit
                }
                // The editor stays composed (just hidden) so cursor and scroll position survive tab switches
                Box(if (selectedIndex == 1) Modifier.fillMaxSize() else Modifier.size(0.dp)) {
                    EditorScreen(vm)
                }
            }
        }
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

    if (showAdd) {
        val hasRepo = vm.currentRepo != null
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add") },
            text = {
                Column {
                    if (hasRepo) {
                        TextButton(onClick = { showAdd = false; input = InputKind.NEW_FILE }) { Text("New file") }
                        TextButton(onClick = { showAdd = false; input = InputKind.NEW_FOLDER }) { Text("New folder") }
                    }
                    TextButton(onClick = { showAdd = false; input = InputKind.CLONE }) { Text("Clone repository") }
                    TextButton(onClick = { showAdd = false; input = InputKind.NEW_REPO }) { Text("New repository") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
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
                InputKind.NEW_FILE -> vm.createFile(value) { selectedIndex = 1 }
                InputKind.NEW_FOLDER -> vm.createFolder(value)
                InputKind.CLONE -> {
                    vm.cloneRepo(value)
                    selectedIndex = 0
                }
                InputKind.NEW_REPO -> {
                    vm.initRepo(value)
                    selectedIndex = 0
                }
                InputKind.COMMIT -> vm.commit(value)
            }
        }
    }
}
