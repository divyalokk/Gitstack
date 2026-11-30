package com.divyalokk.gitstack

import android.app.Application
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

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val git = GitManager()
    private val settings = AppSettings(app)
    private val state = app.getSharedPreferences("gitstack_state", 0)
    private val root = File(app.filesDir, "repos").apply { mkdirs() }

    var credentials by mutableStateOf(settings.load())
        private set
    var themeMode by mutableStateOf(settings.loadTheme())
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
    }

    // ---------- UI helpers ----------

    fun clearMessage() {
        message = null
    }

    fun toggleSearch() {
        searchVisible = !searchVisible
        if (!searchVisible) searchQuery = ""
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
        clearEditor()
        searchQuery = ""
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
        if (!clean.startsWith("https://")) {
            message = "Use an HTTPS URL (https://github.com/user/repo.git)"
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

    fun deleteEntry(file: File) {
        file.deleteRecursively()
        val open = openFile
        if (open != null && (open == file || open.absolutePath.startsWith(file.absolutePath + File.separator))) {
            clearEditor()
        }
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
                    onOpened()
                }
            }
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
        val f = openFile ?: return
        if (f.exists()) open(f) else clearEditor()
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

    fun commit(msg: String) {
        val repo = currentRepo ?: return
        if (msg.isBlank()) { message = "Commit message required"; return }
        viewModelScope.launch {
            saveIfDirty()
            runBusy(onDone = { refreshGit(); refreshEntries() }) {
                if (git.commit(repo, msg.trim(), credentials)) "Committed" else "Nothing to commit"
            }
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
            runBusy(onDone = { refreshGit(); refreshEntries() }) {
                val committed = git.commit(repo, msg.trim(), credentials)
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
    }
}
