package com.divyalokk.gitstack

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A diff to show in the full-screen viewer (a file change or a whole commit). */
data class DiffView(val title: String, val text: String, val subtitle: String = "")

/** One matching line of a whole-project text search; [line] is 1-based. */
data class SearchHit(val file: File, val path: String, val line: Int, val text: String)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val git = GitManager()
    private val settings = AppSettings(app)
    private val state = app.getSharedPreferences("gitstack_state", 0)
    private val root = File(app.filesDir, "repos").apply { mkdirs() }

    var credentials by mutableStateOf(settings.load())
        private set
    var themeMode by mutableStateOf(settings.loadTheme())
        private set
    /** Installed version name, shown in Settings and compared with the latest GitHub release. */
    val appVersion: String = UpdateChecker.installedVersion(app)
    /** Set when GitHub has a newer release; cleared when the user closes the update dialog. */
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
        private set
    /** Check / download / install progress, shown in Settings > App update and in the update dialog. */
    var updateStatus by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    /** Image currently shown in the viewer (tapped from the file list). */
    var imageFile by mutableStateOf<File?>(null)
        private set
    var repos by mutableStateOf<List<File>>(emptyList())
        private set
    var currentRepo by mutableStateOf<File?>(null)
        private set
    var currentDir by mutableStateOf<File?>(null)
        private set
    var entries by mutableStateOf<List<File>>(emptyList())
        private set
    var openFile by mutableStateOf<File?>(null)
        private set
    var fileText by mutableStateOf("")
        private set
    var dirty by mutableStateOf(false)
        private set
    var gitInfo by mutableStateOf<GitInfo?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var searchVisible by mutableStateOf(false)
        private set
    var searchQuery by mutableStateOf("")

    /** Files kept open as editor tabs; [openFile] is the active one. */
    var tabs by mutableStateOf<List<File>>(emptyList())
        private set
    /** 1-based line the editor should scroll to once (set when opening a search hit). */
    var jumpLine by mutableStateOf<Int?>(null)
        private set
    var diffView by mutableStateOf<DiffView?>(null)
        private set
    var conflictFile by mutableStateOf<File?>(null)
        private set
    var conflictSegments by mutableStateOf<List<Segment>>(emptyList())
        private set
    /** True when the search box searches inside every file of the repository instead of file names. */
    var contentSearch by mutableStateOf(false)
        private set
    var hits by mutableStateOf<List<SearchHit>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    private var searchJob: Job? = null

    /** Latest text in the editor (not Compose state on purpose: updated on every keystroke). */
    var editorText: String = ""
        private set

    val canGoUp: Boolean
        get() = currentRepo != null && currentDir != currentRepo

    init {
        // JGit needs a home dir; Android doesn't define one.
        System.setProperty("user.home", app.filesDir.absolutePath)
        reloadRepos()
        val last = state.getString("last", null)
        (repos.firstOrNull { it.name == last } ?: repos.firstOrNull())?.let { selectRepo(it) }
        checkForUpdate()
    }

    /** One silent check per app start (the ViewModel survives rotation, so this does not repeat). */
    private fun checkForUpdate() {
        viewModelScope.launch {
            // An APK downloaded before this start is either installed now or stale; drop it.
            withContext(Dispatchers.IO) { UpdateInstaller.cleanup(getApplication()) }
            val latest = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
            if (latest != null && UpdateChecker.isNewer(latest.version, appVersion)) {
                updateInfo = latest
                // Do not overwrite a manual check or download the user already started.
                if (updateStatus is UpdateStatus.Idle) updateStatus = UpdateStatus.Available(latest)
            }
        }
    }

    /** "Check for updates" button in Settings. */
    fun checkForUpdateNow() {
        if (updateStatus is UpdateStatus.Checking || updateStatus is UpdateStatus.Downloading) return
        updateStatus = UpdateStatus.Checking
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
            updateStatus = when {
                latest == null -> UpdateStatus.Failed("Couldn't reach GitHub. Check your connection and try again.")
                UpdateChecker.isNewer(latest.version, appVersion) -> UpdateStatus.Available(latest)
                else -> UpdateStatus.UpToDate
            }
        }
    }

    /** Downloads the APK of the offered release; the status moves on to Ready (then the UI offers Install) or Failed. */
    fun downloadUpdate() {
        val info = when (val s = updateStatus) {
            is UpdateStatus.Available -> s.info
            is UpdateStatus.Failed -> s.info
            else -> null
        } ?: return
        updateStatus = UpdateStatus.Downloading(info, 0L, info.apkSize)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    UpdateInstaller.download(getApplication(), info) { done, total ->
                        updateStatus = UpdateStatus.Downloading(info, done, total)
                    }
                }
            }
            updateStatus = result.fold(
                onSuccess = { UpdateStatus.Ready(info, it) },
                onFailure = { UpdateStatus.Failed(it.message ?: "Download failed.", info) }
            )
        }
    }

    fun dismissUpdate() {
        updateInfo = null
    }

    // ---------- UI helpers ----------

    fun clearMessage() {
        message = null
    }

    fun toggleSearch() {
        searchVisible = !searchVisible
        if (!searchVisible) {
            searchQuery = ""
            searchJob?.cancel()
            hits = emptyList()
            searching = false
        }
    }

    fun updateSearch(q: String) {
        searchQuery = q
        if (contentSearch) scheduleSearch()
    }

    fun useContentSearch(on: Boolean) {
        contentSearch = on
        if (on) scheduleSearch() else {
            searchJob?.cancel()
            hits = emptyList()
            searching = false
        }
    }

    private fun scheduleSearch() {
        searchJob?.cancel()
        val repo = currentRepo
        val q = searchQuery.trim()
        if (repo == null || q.isEmpty()) {
            hits = emptyList()
            searching = false
            return
        }
        searchJob = viewModelScope.launch {
            searching = true
            delay(300) // wait for the user to stop typing
            val found = withContext(Dispatchers.IO) { searchRepo(repo, q) }
            hits = found
            searching = false
        }
    }

    /** Case-insensitive text search through every readable file of the repository (max 300 hits). */
    private fun searchRepo(repo: File, query: String): List<SearchHit> {
        val out = ArrayList<SearchHit>()
        val skipDirs = setOf(".git", "node_modules", "build", ".gradle", ".idea")
        for (f in repo.walkTopDown().onEnter { it.name !in skipDirs }) {
            if (out.size >= MAX_HITS) break
            if (!f.isFile || f.length() > 1_000_000L || isImageFile(f)) continue
            val text = try { f.readText() } catch (e: Exception) { continue }
            if (text.contains('\u0000')) continue
            var n = 0
            for (line in text.lineSequence()) {
                n++
                if (line.contains(query, ignoreCase = true)) {
                    out += SearchHit(f, f.relativeTo(repo).path, n, line.trim().take(160))
                    if (out.size >= MAX_HITS) break
                }
            }
        }
        return out
    }

    /** Opens [file] in the editor and scrolls to [line] (used by project search results). */
    fun openAt(file: File, line: Int, onOpened: () -> Unit = {}) {
        open(file) {
            jumpLine = line
            onOpened()
        }
    }

    fun consumeJump() {
        jumpLine = null
    }

    fun setTheme(mode: ThemeMode) {
        settings.saveTheme(mode)
        themeMode = mode
    }

    fun closeImage() {
        imageFile = null
    }

    fun saveCredentials(c: GitCredentials) {
        settings.save(c)
        credentials = c
        message = "Settings saved"
    }

    // ---------- Repositories ----------

    fun reloadRepos() {
        repos = root.listFiles { f -> f.isDirectory }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    fun selectRepo(dir: File) {
        flushSync() // never lose unsaved edits when switching repositories
        currentRepo = dir
        currentDir = dir
        tabs = emptyList()
        clearEditor()
        searchQuery = ""
        hits = emptyList()
        state.edit().putString("last", dir.name).apply()
        refreshEntries()
        refreshGit()
    }

    private fun uniqueDir(base: String): File {
        val clean = base.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "repo" }
        var dir = File(root, clean)
        var i = 2
        while (dir.exists()) dir = File(root, "$clean-${i++}")
        return dir
    }

    fun cloneRepo(url: String) {
        val clean = url.trim()
        if (!GitManager.isGitHubHttpsUrl(clean)) {
            message = "Use a GitHub HTTPS URL (https://github.com/user/repo.git)"
            return
        }
        val name = clean.removeSuffix("/").removeSuffix(".git").substringAfterLast('/')
        val dir = uniqueDir(name)
        runBusy(onDone = { reloadRepos(); selectRepo(dir) }) {
            try {
                git.clone(clean, dir, credentials)
            } catch (e: Exception) {
                dir.deleteRecursively()
                throw e
            }
            "Cloned ${dir.name}"
        }
    }

    fun initRepo(name: String) {
        val dir = uniqueDir(name.trim())
        runBusy(onDone = { reloadRepos(); selectRepo(dir) }) {
            git.init(dir)
            writeStarterFiles(dir, name.trim().ifBlank { dir.name })
            "Created ${dir.name}"
        }
    }

    /** Every new repository starts with a linked HTML + CSS + JS page. */
    private fun writeStarterFiles(dir: File, title: String) {
        val safeTitle = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        File(dir, "index.html").writeText(
            """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>$safeTitle</title>
  <link rel="stylesheet" href="style.css">
</head>
<body>
  <h1>Hello, $safeTitle!</h1>
  <p>Edit index.html, style.css and script.js, then tap Preview.</p>
  <button id="btn">Click me</button>

  <script src="script.js"></script>
</body>
</html>
"""
        )
        File(dir, "style.css").writeText(
            """body {
  font-family: sans-serif;
  margin: 0;
  padding: 24px;
  text-align: center;
}

h1 {
  color: #2563eb;
}

button {
  padding: 10px 20px;
  border: 0;
  border-radius: 8px;
  background: #2563eb;
  color: #fff;
  font-size: 16px;
}
"""
        )
        File(dir, "script.js").writeText(
            """document.getElementById('btn').addEventListener('click', function () {
  alert('Hello from script.js!');
});
"""
        )
    }

    // ---------- Preview ----------

    var previewHtml by mutableStateOf<String?>(null)
        private set
    var previewTitle by mutableStateOf("")
        private set

    /** Saves the open file, then combines the HTML with its linked CSS and JS into one preview page. */
    fun preview() {
        val repo = currentRepo
        if (repo == null) { message = "Open a repository first"; return }
        viewModelScope.launch {
            saveIfDirty()
            val entry = withContext(Dispatchers.IO) { findPreviewEntry(repo, openFile, currentDir) }
            if (entry == null) {
                message = "No HTML file to preview"
                return@launch
            }
            val html = withContext(Dispatchers.IO) { runCatching { buildPreviewHtml(entry, repo) }.getOrNull() }
            if (html == null) message = "Could not build preview"
            else {
                previewTitle = entry.relativeTo(repo).path
                previewHtml = html
            }
        }
    }

    fun closePreview() {
        previewHtml = null
    }

    fun deleteRepo(dir: File) {
        runBusy(onDone = {
            reloadRepos()
            if (currentRepo == dir) {
                currentRepo = null
                currentDir = null
                entries = emptyList()
                gitInfo = null
                tabs = emptyList()
                clearEditor()
                repos.firstOrNull()?.let { selectRepo(it) }
            }
        }) {
            dir.deleteRecursively()
            "Deleted ${dir.name}"
        }
    }

    // ---------- Files ----------

    fun refreshEntries() {
        val dir = currentDir ?: return
        entries = dir.listFiles()
            ?.filter { it.name != ".git" }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?: emptyList()
    }

    fun openDir(dir: File) {
        currentDir = dir
        refreshEntries()
    }

    fun goUp() {
        val repo = currentRepo ?: return
        val dir = currentDir ?: return
        if (dir == repo) return
        currentDir = dir.parentFile
        refreshEntries()
    }

    private fun validName(n: String) =
        n.isNotBlank() && !n.contains('/') && !n.contains('\\') && n != "." && n != ".." && n != ".git"

    fun createFile(name: String, onOpened: () -> Unit = {}) {
        val dir = currentDir ?: return
        val n = name.trim()
        if (!validName(n)) { message = "Invalid name"; return }
        val f = File(dir, n)
        if (f.exists()) { message = "Already exists"; return }
        try {
            f.createNewFile()
            // New web files start with a useful skeleton
            when (f.extension.lowercase()) {
                "html", "htm" -> f.writeText(
                    "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n" +
                        "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                        "  <title>${f.nameWithoutExtension}</title>\n  <link rel=\"stylesheet\" href=\"style.css\">\n" +
                        "</head>\n<body>\n\n  <script src=\"script.js\"></script>\n</body>\n</html>\n"
                )
            }
        } catch (e: Exception) {
            message = "Could not create file: ${e.message}"
            return
        }
        refreshEntries()
        refreshGit()
        open(f, onOpened)
    }

    fun createFolder(name: String) {
        val dir = currentDir ?: return
        val n = name.trim()
        if (!validName(n)) { message = "Invalid name"; return }
        val f = File(dir, n)
        if (f.exists()) { message = "Already exists"; return }
        if (!f.mkdirs()) message = "Could not create folder"
        refreshEntries()
    }

    /** Copies files/images picked from the device into the folder currently shown in the file list. */
    fun importFiles(uris: List<Uri>) {
        val dir = currentDir
        if (dir == null) { message = "Open a repository first"; return }
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                var done = 0
                for (uri in uris) {
                    try {
                        var name: String? = null
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) name = c.getString(0)
                        }
                        var n = (name ?: uri.lastPathSegment ?: "imported_file")
                            .substringAfterLast('/').substringAfterLast('\\').trim()
                        if (!validName(n)) n = "imported_file"
                        // Never overwrite: add " (1)", " (2)" ... before the extension.
                        var target = File(dir, n)
                        var i = 1
                        val base = target.nameWithoutExtension
                        val ext = target.extension.let { if (it.isEmpty()) "" else ".$it" }
                        while (target.exists()) { target = File(dir, "$base ($i)$ext"); i++ }
                        val input = resolver.openInputStream(uri) ?: continue
                        input.use { ins -> target.outputStream().use { out -> ins.copyTo(out) } }
                        done++
                    } catch (e: Exception) {
                        // skip this file, keep importing the rest
                    }
                }
                done
            }
            refreshEntries()
            refreshGit()
            message = if (count == 0) "Nothing imported"
            else if (count == 1) "Imported 1 file" else "Imported $count files"
        }
    }

    fun deleteEntry(file: File) {
        file.deleteRecursively()
        val open = openFile
        if (open != null && (open == file || open.absolutePath.startsWith(file.absolutePath + File.separator))) {
            clearEditor()
        }
        tabs = tabs.filterNot { it == file || it.absolutePath.startsWith(file.absolutePath + File.separator) }
        if (openFile == null) tabs.firstOrNull()?.let { open(it) }
        refreshEntries()
        refreshGit()
    }

    fun open(file: File, onOpened: () -> Unit = {}) {
        if (isImageFile(file)) {
            imageFile = file
            return
        }
        viewModelScope.launch {
            if (file != openFile) saveIfDirty()
            if (file.length() > MAX_FILE_BYTES) {
                message = "File too large (max 2 MB)"
                return@launch
            }
            val text = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrNull() }
            when {
                text == null -> message = "Cannot read file"
                text.contains('\u0000') -> message = "Binary file can't be edited"
                else -> {
                    openFile = file
                    fileText = text
                    editorText = text
                    dirty = false
                    if (file !in tabs) tabs = tabs + file
                    onOpened()
                }
            }
        }
    }

    /** Closes one editor tab; the neighbouring tab becomes active if the closed one was. */
    fun closeTab(file: File) {
        val idx = tabs.indexOf(file)
        if (idx < 0) return
        val wasActive = file == openFile
        if (wasActive) flushSync()
        tabs = tabs - file
        if (wasActive) {
            val next = tabs.getOrNull(idx) ?: tabs.getOrNull(idx - 1)
            if (next != null) open(next) else clearEditor()
        }
    }

    private var autosaveJob: Job? = null

    /** Called on every edit; the file is saved automatically 1.5 s after typing stops. */
    fun onEditorChanged(text: String) {
        editorText = text
        dirty = true
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1500)
            saveIfDirty() // git status is refreshed when the Git tab opens, not on every autosave
        }
    }

    /** Writes unsaved edits immediately (used before the open file could be lost). */
    private fun flushSync() {
        val f = openFile ?: return
        if (!dirty) return
        runCatching { f.writeText(editorText) }.onSuccess { dirty = false }
    }

    fun renameEntry(file: File, newName: String) {
        val n = newName.trim()
        if (!validName(n)) { message = "Invalid name"; return }
        val target = File(file.parentFile, n)
        if (target.exists()) { message = "Already exists"; return }
        flushSync()
        if (!file.renameTo(target)) { message = "Could not rename"; return }
        val open = openFile
        when {
            open == null -> Unit
            open == file -> openFile = target
            open.absolutePath.startsWith(file.absolutePath + File.separator) -> clearEditor()
        }
        tabs = tabs.mapNotNull { t ->
            when {
                t == file -> target
                t.absolutePath.startsWith(file.absolutePath + File.separator) -> null
                else -> t
            }
        }
        refreshEntries()
        refreshGit()
        message = "Renamed to $n"
    }

    fun save() {
        viewModelScope.launch {
            val f = openFile
            if (f == null) {
                message = "No file open"
            } else {
                if (saveIfDirty()) message = "Saved ${f.name}"
                refreshGit()
            }
        }
    }

    private suspend fun saveIfDirty(): Boolean {
        val f = openFile ?: return true
        if (!dirty) return true
        val text = editorText
        return try {
            withContext(Dispatchers.IO) { f.writeText(text) }
            dirty = false
            true
        } catch (e: Exception) {
            message = "Save failed: ${e.message}"
            false
        }
    }

    private fun clearEditor() {
        openFile = null
        fileText = ""
        editorText = ""
        dirty = false
    }

    private fun reloadOpenFile() {
        tabs = tabs.filter { it.exists() }
        val f = openFile ?: return
        if (f.exists()) open(f) else {
            clearEditor()
            tabs.firstOrNull()?.let { open(it) }
        }
    }

    // ---------- Git ----------

    fun refreshGit() {
        val repo = currentRepo
        if (repo == null) {
            gitInfo = null
            return
        }
        viewModelScope.launch {
            gitInfo = withContext(Dispatchers.IO) { runCatching { git.info(repo) }.getOrNull() }
        }
    }

    /** True when something is already staged, so a commit should take only the staged files. */
    private fun hasStaged(): Boolean = gitInfo?.changes?.any { it.staged } == true

    fun commit(msg: String) {
        val repo = currentRepo ?: return
        if (msg.isBlank()) { message = "Commit message required"; return }
        viewModelScope.launch {
            saveIfDirty()
            val onlyStaged = hasStaged()
            runBusy(onDone = { refreshGit(); refreshEntries() }) {
                if (git.commit(repo, msg.trim(), credentials, onlyStaged)) "Committed" else "Nothing to commit"
            }
        }
    }

    /** Runs a quick git index operation on IO and refreshes the status (no progress bar flicker). */
    private fun gitQuick(block: (File) -> Unit) {
        val repo = currentRepo ?: return
        viewModelScope.launch {
            try {
                saveIfDirty()
                withContext(Dispatchers.IO) { block(repo) }
            } catch (e: Exception) {
                message = e.message ?: "Git error"
            }
            refreshGit()
            refreshEntries()
        }
    }

    fun stage(path: String) = gitQuick { git.stage(it, listOf(path)) }

    fun unstage(path: String) = gitQuick { git.unstage(it, listOf(path)) }

    fun stageAll() = gitQuick { git.stageAll(it) }

    fun unstageAll() = gitQuick { git.unstageAll(it) }

    fun discard(change: FileChange) {
        val repo = currentRepo ?: return
        val file = File(repo, change.path)
        viewModelScope.launch {
            // the editor must not write its old text back over the restored file
            if (file == openFile) { dirty = false; autosaveJob?.cancel() }
            try {
                withContext(Dispatchers.IO) { git.discard(repo, change) }
                message = "Discarded ${change.path}"
            } catch (e: Exception) {
                message = "Could not discard: ${e.message}"
            }
            refreshGit()
            refreshEntries()
            reloadOpenFile()
        }
    }

    fun showDiff(change: FileChange) {
        val repo = currentRepo ?: return
        viewModelScope.launch {
            saveIfDirty()
            val text = withContext(Dispatchers.IO) {
                runCatching { git.diffFile(repo, change) }.getOrElse { "Could not load diff: ${it.message}" }
            }
            diffView = DiffView(change.path, text, if (change.staged) "Staged changes" else "Unstaged changes")
        }
    }

    fun showCommit(c: CommitInfo) {
        val repo = currentRepo ?: return
        if (c.fullId.isEmpty()) return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { git.commitDiff(repo, c.fullId) }.getOrElse { "Could not load commit: ${it.message}" }
            }
            diffView = DiffView(c.message, text, "${c.id} · ${c.author}")
        }
    }

    fun closeDiff() {
        diffView = null
    }

    // ---------- Merge conflicts ----------

    fun openConflict(path: String) {
        val repo = currentRepo ?: return
        val f = File(repo, path)
        viewModelScope.launch {
            saveIfDirty()
            val text = withContext(Dispatchers.IO) { runCatching { f.readText() }.getOrNull() }
            if (text == null) { message = "Cannot read $path"; return@launch }
            val segs = parseConflicts(text)
            if (conflictCount(segs) == 0) {
                message = "No conflict markers in $path. Stage it to mark it resolved."
                return@launch
            }
            conflictFile = f
            conflictSegments = segs
        }
    }

    fun closeConflict() {
        conflictFile = null
        conflictSegments = emptyList()
    }

    fun applyConflict(choices: List<ConflictChoice>) {
        val f = conflictFile ?: return
        val repo = currentRepo ?: return
        val text = resolveConflicts(conflictSegments, choices)
        closeConflict()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    f.writeText(text)
                    git.stage(repo, listOf(f.relativeTo(repo).path)) // staging marks the conflict resolved
                }
                message = "Resolved ${f.name}"
            } catch (e: Exception) {
                message = "Could not save: ${e.message}"
            }
            refreshGit()
            refreshEntries()
            if (f == openFile) reloadOpenFile()
        }
    }

    fun push() {
        val repo = currentRepo ?: return
        viewModelScope.launch {
            saveIfDirty()
            runBusy(onDone = { refreshGit() }) { git.push(repo, credentials) }
        }
    }

    /** One tap: save the open file, commit every change, then push to GitHub. */
    fun commitAndPush(msg: String) {
        val repo = currentRepo ?: return
        if (msg.isBlank()) { message = "Commit message required"; return }
        viewModelScope.launch {
            saveIfDirty()
            val onlyStaged = hasStaged()
            runBusy(onDone = { refreshGit(); refreshEntries() }) {
                val committed = git.commit(repo, msg.trim(), credentials, onlyStaged)
                val result = git.push(repo, credentials)
                if (committed) result else "Nothing new to commit. $result"
            }
        }
    }

    fun pull() {
        val repo = currentRepo ?: return
        viewModelScope.launch {
            saveIfDirty()
            runBusy(onDone = { refreshEntries(); refreshGit(); reloadOpenFile() }) {
                git.pull(repo, credentials)
            }
        }
    }

    fun checkout(branch: String) {
        val repo = currentRepo ?: return
        viewModelScope.launch {
            saveIfDirty()
            runBusy(onDone = { refreshEntries(); refreshGit(); reloadOpenFile() }) {
                git.checkout(repo, branch)
                "Switched to $branch"
            }
        }
    }

    fun createBranch(name: String) {
        val repo = currentRepo ?: return
        val n = name.trim()
        if (n.isBlank() || n.contains(' ')) { message = "Invalid branch name"; return }
        runBusy(onDone = { refreshGit() }) {
            git.createBranch(repo, n)
            "Branch $n created"
        }
    }

    /** Runs [block] on IO with the busy flag set; its returned string becomes the snackbar message. */
    private fun runBusy(onDone: () -> Unit = {}, block: () -> String?): Job =
        viewModelScope.launch {
            busy = true
            try {
                val msg = withContext(Dispatchers.IO) { block() }
                if (msg != null) message = msg
                onDone()
            } catch (e: Exception) {
                val m = e.message ?: e.javaClass.simpleName
                message = if (
                    m.contains("not authorized", ignoreCase = true) ||
                    m.contains("authentication", ignoreCase = true) ||
                    m.contains("not permitted", ignoreCase = true) ||
                    m.contains("401") || m.contains("403")
                ) {
                    "GitHub refused access. Check username and token in Settings (token needs 'repo' scope)."
                } else {
                    m
                }
            } finally {
                busy = false
            }
        }

    private companion object {
        const val MAX_FILE_BYTES = 2_000_000L
        const val MAX_HITS = 300
    }
}
