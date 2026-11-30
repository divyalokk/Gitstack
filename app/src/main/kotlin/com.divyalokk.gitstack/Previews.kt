package com.divyalokk.gitstack

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

// Sample data so every screen can be previewed without a ViewModel.

private val sampleEntries = listOf(
    FileEntryUi("src", true),
    FileEntryUi("assets", true),
    FileEntryUi("index.html", false),
    FileEntryUi("style.css", false),
    FileEntryUi("script.js", false),
    FileEntryUi("logo.png", false),
    FileEntryUi("README.md", false)
)

private val sampleInfo = GitInfo(
    branch = "main",
    branches = listOf("main", "dev", "feature/new-ui"),
    changes = listOf(
        FileChange("index.html", "Modified"),
        FileChange("style.css", "New"),
        FileChange("old.js", "Deleted")
    ),
    commits = listOf(
        CommitInfo("a1b2c3d4", "Add landing page", "Divya", 1_764_300_000_000L),
        CommitInfo("e5f6a7b8", "Initial commit", "Divya", 1_764_200_000_000L)
    )
)

@Composable
private fun Frame(dark: Boolean = false, content: @Composable () -> Unit) {
    GitstackTheme(dark = dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

@Preview(name = "Files", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun FilesPreview() = Frame {
    FilesContent(
        title = "my-site",
        entries = sampleEntries,
        canGoUp = false,
        searchVisible = false,
        searchQuery = "",
        onSearchChange = {},
        onUp = {},
        onOpen = {},
        onRename = {},
        onDelete = {},
        onDeleteRepo = {}
    )
}

@Preview(name = "Files - subfolder + search", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun FilesSubfolderPreview() = Frame {
    FilesContent(
        title = "my-site/src",
        entries = sampleEntries.drop(2),
        canGoUp = true,
        searchVisible = true,
        searchQuery = "s",
        onSearchChange = {},
        onUp = {},
        onOpen = {},
        onRename = {},
        onDelete = {},
        onDeleteRepo = {}
    )
}

@Preview(name = "Files - empty", showBackground = true, widthDp = 392, heightDp = 560)
@Composable
fun FilesEmptyPreview() = Frame {
    EmptyState("No repository yet", "Tap + to clone or create one", icon = Icons.Outlined.AccountTree)
}

@Preview(name = "Editor header", showBackground = true, widthDp = 392, heightDp = 560)
@Composable
fun EditorHeaderPreview() = Frame {
    Column(Modifier.fillMaxSize()) {
        EditorHeader(name = "index.html", dirty = true)
        EditorHeader(name = "style.css", dirty = false)
    }
}

@Preview(name = "Editor - empty", showBackground = true, widthDp = 392, heightDp = 560)
@Composable
fun EditorEmptyPreview() = Frame {
    EmptyState("No file open", "Pick a file from the Files tab", icon = Icons.Outlined.Description)
}

@Preview(name = "Git", showBackground = true, widthDp = 392, heightDp = 860)
@Composable
fun GitPreview() = Frame {
    GitContent(
        repoName = "my-site",
        info = sampleInfo,
        busy = false,
        onPull = {},
        onPush = {},
        onRefresh = {},
        onBranches = {},
        formatTime = { "28 Nov 2026, 10:30" }
    )
}

@Preview(name = "Git - clean", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun GitCleanPreview() = Frame {
    GitContent(
        repoName = "my-site",
        info = sampleInfo.copy(changes = emptyList(), commits = emptyList()),
        busy = false,
        onPull = {},
        onPush = {},
        onRefresh = {},
        onBranches = {}
    )
}

@Preview(name = "Git - changes only", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun GitChangesPreview() = Frame {
    GitContent(
        repoName = "my-site",
        info = sampleInfo.copy(commits = emptyList()),
        busy = false,
        onPull = {},
        onPush = {},
        onRefresh = {},
        onBranches = {}
    )
}

@Preview(name = "Git - commits only", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun GitCommitsPreview() = Frame {
    GitContent(
        repoName = "my-site",
        info = sampleInfo.copy(changes = emptyList()),
        busy = false,
        onPull = {},
        onPush = {},
        onRefresh = {},
        onBranches = {},
        formatTime = { "28 Nov 2026, 10:30" }
    )
}

@Preview(name = "Settings", showBackground = true, widthDp = 392, heightDp = 860)
@Composable
fun SettingsPreview() = Frame {
    SettingsForm(
        user = "divyalokk",
        onUser = {},
        token = "ghp_exampletoken",
        onToken = {},
        name = "Divya Lokk",
        onName = {},
        email = "divya@example.com",
        onEmail = {},
        onSave = {},
        scrollable = false
    )
}

@Preview(name = "Git - dark", showBackground = true, widthDp = 392, heightDp = 860)
@Composable
fun GitDarkPreview() = Frame(dark = true) {
    GitContent(
        repoName = "my-site",
        info = sampleInfo,
        busy = false,
        onPull = {},
        onPush = {},
        onRefresh = {},
        onBranches = {},
        formatTime = { "28 Nov 2026, 10:30" }
    )
}

@Preview(name = "Files - dark", showBackground = true, widthDp = 392, heightDp = 760)
@Composable
fun FilesDarkPreview() = Frame(dark = true) {
    FilesContent(
        title = "my-site",
        entries = sampleEntries,
        canGoUp = false,
        searchVisible = false,
        searchQuery = "",
        onSearchChange = {},
        onUp = {},
        onOpen = {},
        onRename = {},
        onDelete = {},
        onDeleteRepo = {}
    )
}
