package com.divyalokk.gitstack

import org.eclipse.jgit.api.CheckoutCommand
import org.eclipse.jgit.api.CreateBranchCommand
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ListBranchCommand
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.RefSpec
import org.eclipse.jgit.transport.RemoteRefUpdate
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.EmptyTreeIterator
import org.eclipse.jgit.treewalk.filter.PathFilter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.URI

/** [staged] is true when the change is already in the index (will be part of the next commit). */
data class FileChange(val path: String, val kind: String, val staged: Boolean = false)
data class CommitInfo(
    val id: String,
    val message: String,
    val author: String,
    val time: Long,
    val fullId: String = ""
)
data class GitInfo(
    val branch: String,
    val branches: List<String>,
    val changes: List<FileChange>,
    val commits: List<CommitInfo>
)

/** Closes the repository after [block], like kotlin's use, for JGit's AutoCloseable Git. */
private inline fun <T> Git.use(block: (Git) -> T): T {
    try {
        return block(this)
    } finally {
        close()
    }
}

private const val MAX_DIFF_CHARS = 400_000

/** Stops JGit output once the UI-sized diff limit is reached, avoiding large in-memory diffs. */
private class CappedOutputStream(private val limit: Int) : OutputStream() {
    private val bytes = ByteArrayOutputStream(limit)
    var truncated = false
        private set

    override fun write(b: Int) {
        if (bytes.size() >= limit) truncated = true
        else bytes.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        val remaining = limit - bytes.size()
        if (remaining <= 0) {
            truncated = true
            return
        }
        if (len > remaining) truncated = true
        bytes.write(b, off, minOf(len, remaining))
    }

    fun toUtf8Text(): String = runCatching { bytes.toString("UTF-8") }.getOrDefault("")
}

/** Thin wrapper over JGit. Every function is blocking: call from Dispatchers.IO. */
class GitManager {

    companion object {
        fun isGitHubHttpsUrl(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) &&
                uri.host?.equals("github.com", ignoreCase = true) == true &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443)
        }
    }

    private fun provider(c: GitCredentials): CredentialsProvider? =
        if (c.token.isBlank()) null
        else UsernamePasswordCredentialsProvider(c.username.ifBlank { "x-access-token" }, c.token)

    fun init(dir: File) {
        dir.mkdirs()
        Git.init().setDirectory(dir).call().close()
    }

    fun clone(url: String, dir: File, c: GitCredentials) {
        if (!isGitHubHttpsUrl(url)) error("Only HTTPS repositories hosted on github.com are allowed.")
        Git.cloneRepository()
            .setURI(url)
            .setDirectory(dir)
            .setCredentialsProvider(provider(c))
            .call()
            .close()
    }

    fun info(dir: File): GitInfo = Git.open(dir).use { git ->
        val branch = git.repository.branch ?: "HEAD"

        val branches = git.branchList()
            .setListMode(ListBranchCommand.ListMode.ALL)
            .call()
            .map { Repository.shortenRefName(it.name) }
            .filter { !it.endsWith("/HEAD") }

        val st = git.status().call()
        val conflicts = st.conflicting
        val changes = buildList {
            st.added.forEach { add(FileChange(it, "Added", staged = true)) }
            st.changed.forEach { add(FileChange(it, "Modified", staged = true)) }
            st.removed.forEach { add(FileChange(it, "Deleted", staged = true)) }
            conflicts.forEach { add(FileChange(it, "Conflict")) }
            st.modified.filter { it !in conflicts }.forEach { add(FileChange(it, "Modified")) }
            st.untracked.forEach { add(FileChange(it, "New")) }
            st.missing.filter { it !in conflicts }.forEach { add(FileChange(it, "Deleted")) }
        }

        val commits = try {
            git.log().setMaxCount(30).call().map {
                CommitInfo(
                    id = it.name.take(7),
                    message = it.shortMessage,
                    author = it.authorIdent.name,
                    time = it.commitTime * 1000L,
                    fullId = it.name
                )
            }
        } catch (e: Exception) {
            emptyList()
        }

        GitInfo(branch, branches, changes, commits)
    }

    fun stage(dir: File, paths: List<String>) {
        Git.open(dir).use { git ->
            paths.forEach { p ->
                if (File(dir, p).exists()) git.add().addFilepattern(p).call()
                else git.rm().addFilepattern(p).call()
            }
        }
    }

    fun stageAll(dir: File) {
        Git.open(dir).use { git ->
            git.add().addFilepattern(".").call()
            git.add().setUpdate(true).addFilepattern(".").call()
        }
    }

    fun unstage(dir: File, paths: List<String>) {
        Git.open(dir).use { git ->
            val hasHead = git.repository.resolve("HEAD") != null
            paths.forEach { p ->
                if (hasHead) git.reset().addPath(p).call()
                else git.rm().setCached(true).addFilepattern(p).call()
            }
        }
    }

    fun unstageAll(dir: File) {
        Git.open(dir).use { git ->
            if (git.repository.resolve("HEAD") != null) git.reset().call()
            else git.rm().setCached(true).addFilepattern(".").call()
        }
    }

    fun discard(dir: File, change: FileChange) {
        Git.open(dir).use { git ->
            val p = change.path
            val hasHead = git.repository.resolve("HEAD") != null
            when {
                change.kind == "Conflict" ->
                    git.checkout().setStage(CheckoutCommand.Stage.OURS).addPath(p).call()
                change.kind == "New" -> File(dir, p).delete()
                change.kind == "Added" -> {
                    git.rm().setCached(true).addFilepattern(p).call()
                    File(dir, p).delete()
                }
                change.staged -> if (hasHead) git.checkout().setStartPoint("HEAD").addPath(p).call()
                else -> git.checkout().addPath(p).call()
            }
        }
    }

    private fun newFileDiff(path: String, f: File): String {
        if (!f.isFile) return "File not found"
        if (f.length() > 500_000) return "New file is too large to preview"
        val text = runCatching { f.readText() }.getOrNull() ?: return "Cannot read file"
        if (text.contains('\u0000')) return "Binary file"
        val lines = text.split("\n").let { if (it.last().isEmpty()) it.dropLast(1) else it }
        return buildString {
            append("diff --git a/$path b/$path\n")
            append("new file\n")
            append("--- /dev/null\n")
            append("+++ b/$path\n")
            append("@@ -0,0 +1,${lines.size} @@\n")
            lines.forEach { append('+').append(it).append('\n') }
        }.take(MAX_DIFF_CHARS)
    }

    fun diffFile(dir: File, change: FileChange): String = Git.open(dir).use { git ->
        val p = change.path
        if (change.kind == "New") return@use newFileDiff(p, File(dir, p))
        val out = CappedOutputStream(MAX_DIFF_CHARS)
        try {
            git.diff()
                .setOutputStream(out)
                .setPathFilter(PathFilter.create(p))
                .setCached(change.staged)
                .call()
        } catch (e: Exception) {
            if (change.kind == "Added") return@use newFileDiff(p, File(dir, p))
            throw e
        }
        val s = out.toUtf8Text()
        val suffix = if (out.truncated) "\n…diff truncated…" else ""
        if (s.isBlank()) "No textual changes" else s + suffix
    }

    fun commitDiff(dir: File, id: String): String = Git.open(dir).use { git ->
        val repo = git.repository
        val walk = RevWalk(repo)
        val reader = repo.newObjectReader()
        val out = CappedOutputStream(MAX_DIFF_CHARS)
        val df = DiffFormatter(out)
        try {
            val commit = walk.parseCommit(repo.resolve(id))
            val newIter = CanonicalTreeParser().also { it.reset(reader, commit.tree) }
            val parent = commit.parents.firstOrNull()
            val oldIter = if (parent == null) EmptyTreeIterator()
            else CanonicalTreeParser().also { it.reset(reader, walk.parseCommit(parent.id).tree) }
            df.setRepository(repo)
            df.isDetectRenames = true
            df.format(df.scan(oldIter, newIter))
            df.flush()
        } finally {
            df.release()
            reader.release()
            walk.release()
        }
        val s = out.toUtf8Text()
        val suffix = if (out.truncated) "\n…diff truncated…" else ""
        if (s.isBlank()) "No file changes in this commit" else s + suffix
    }

    fun commit(dir: File, message: String, c: GitCredentials, onlyStaged: Boolean = false): Boolean =
        Git.open(dir).use { git ->
            if (git.status().call().conflicting.isNotEmpty()) {
                error("Resolve the merge conflicts first (Git tab > Resolve).")
            }
            if (!onlyStaged) {
                git.add().addFilepattern(".").call()
                git.add().setUpdate(true).addFilepattern(".").call()
            }
            val st = git.status().call()
            val hasStaged = st.added.isNotEmpty() || st.changed.isNotEmpty() || st.removed.isNotEmpty()
            if (!hasStaged) return@use false

            val who = PersonIdent(
                c.authorName.ifBlank { "Gitstack" },
                c.authorEmail.ifBlank { "gitstack@localhost" }
            )
            git.commit().setMessage(message).setAuthor(who).setCommitter(who).call()
            true
        }

    fun push(dir: File, c: GitCredentials): String = Git.open(dir).use { git ->
        val remoteUrl = git.repository.config.getString("remote", "origin", "url")
        if (remoteUrl.isNullOrBlank()) {
            error("No remote 'origin'. Clone the repository from GitHub, or add a remote first.")
        }
        if (!isGitHubHttpsUrl(remoteUrl)) {
            error("Credentials are only sent to HTTPS repositories hosted on github.com.")
        }
        val branch = git.repository.branch
        if (git.repository.resolve("HEAD") == null) error("Nothing to push yet. Commit your changes first.")
        if (git.repository.fullBranch?.startsWith("refs/heads/") != true) {
            error("Detached HEAD. Switch to a branch before pushing.")
        }
        if (c.token.isBlank()) error("Add your GitHub username and token in Settings first.")

        val results = git.push()
            .setRemote("origin")
            .setRefSpecs(RefSpec("refs/heads/$branch:refs/heads/$branch"))
            .setCredentialsProvider(provider(c))
            .call()

        var pushed = false
        results.forEach { r ->
            r.remoteUpdates.forEach { u ->
                when (u.status) {
                    RemoteRefUpdate.Status.OK -> pushed = true
                    RemoteRefUpdate.Status.UP_TO_DATE -> Unit
                    RemoteRefUpdate.Status.REJECTED_NONFASTFORWARD ->
                        error("GitHub has newer commits on '$branch'. Pull first, then push again.")
                    RemoteRefUpdate.Status.REJECTED_OTHER_REASON ->
                        error("GitHub rejected the push: ${u.message ?: "branch may be protected"}")
                    else -> error("Push failed: ${u.status} ${u.message ?: ""}".trim())
                }
            }
        }
        if (pushed) "Pushed to GitHub ($branch)" else "Already up to date. Commit changes first to push them."
    }

    fun pull(dir: File, c: GitCredentials): String = Git.open(dir).use { git ->
        val remoteUrl = git.repository.config.getString("remote", "origin", "url")
        val credentialsProvider = if (remoteUrl != null && isGitHubHttpsUrl(remoteUrl)) provider(c) else null
        val r = git.pull().setCredentialsProvider(credentialsProvider).call()
        if (r.isSuccessful) "Pull complete" else "Pull finished with conflicts. Open the Git tab to resolve them."
    }

    fun checkout(dir: File, name: String) {
        Git.open(dir).use { git ->
            if (name.startsWith("origin/")) {
                val local = name.removePrefix("origin/")
                val exists = git.branchList().call().any { it.name == "refs/heads/$local" }
                val cmd = git.checkout().setName(local).setCreateBranch(!exists)
                if (!exists) {
                    cmd.setStartPoint(name)
                    cmd.setUpstreamMode(CreateBranchCommand.SetupUpstreamMode.TRACK)
                }
                cmd.call()
            } else {
                git.checkout().setName(name).call()
            }
        }
    }

    fun createBranch(dir: File, name: String) {
        Git.open(dir).use { git ->
            git.checkout().setCreateBranch(true).setName(name).call()
        }
    }
}
