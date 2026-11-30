package com.divyalokk.gitstack

import org.eclipse.jgit.api.CreateBranchCommand
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ListBranchCommand
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.RefSpec
import org.eclipse.jgit.transport.RemoteRefUpdate
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import java.io.File

data class FileChange(val path: String, val kind: String)
data class CommitInfo(val id: String, val message: String, val author: String, val time: Long)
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

/** Thin wrapper over JGit. Every function is blocking: call from Dispatchers.IO. */
class GitManager {

    private fun provider(c: GitCredentials): CredentialsProvider? =
        if (c.token.isBlank()) null
        else UsernamePasswordCredentialsProvider(c.username.ifBlank { "x-access-token" }, c.token)

    fun init(dir: File) {
        dir.mkdirs()
        Git.init().setDirectory(dir).call().close()
    }

    fun clone(url: String, dir: File, c: GitCredentials) {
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
        val changes = buildList {
            st.added.forEach { add(FileChange(it, "Added")) }
            st.changed.forEach { add(FileChange(it, "Staged")) }
            st.modified.forEach { add(FileChange(it, "Modified")) }
            st.untracked.forEach { add(FileChange(it, "New")) }
            st.missing.forEach { add(FileChange(it, "Deleted")) }
            st.removed.forEach { add(FileChange(it, "Removed")) }
            st.conflicting.forEach { add(FileChange(it, "Conflict")) }
        }

        // log() throws on a repo with no commits yet
        val commits = try {
            git.log().setMaxCount(30).call().map {
                CommitInfo(
                    id = it.name.take(7),
                    message = it.shortMessage,
                    author = it.authorIdent.name,
                    time = it.commitTime * 1000L
                )
            }
        } catch (e: Exception) {
            emptyList()
        }

        GitInfo(branch, branches, changes, commits)
    }

    /** Stages everything (including deletions) and commits. Returns false if nothing to commit. */
    fun commit(dir: File, message: String, c: GitCredentials): Boolean = Git.open(dir).use { git ->
        git.add().addFilepattern(".").call()
        git.add().setUpdate(true).addFilepattern(".").call()
        if (git.status().call().isClean) return@use false

        val who = PersonIdent(
            c.authorName.ifBlank { "Gitstack" },
            c.authorEmail.ifBlank { "gitstack@localhost" }
        )
        git.commit().setMessage(message).setAuthor(who).setCommitter(who).call()
        true
    }

    /** Pushes the current branch to origin and returns a message describing what really happened. */
    fun push(dir: File, c: GitCredentials): String = Git.open(dir).use { git ->
        if (git.repository.config.getString("remote", "origin", "url").isNullOrBlank()) {
            error("No remote 'origin'. Clone the repository from GitHub, or add a remote first.")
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
        val r = git.pull().setCredentialsProvider(provider(c)).call()
        if (r.isSuccessful) "Pull complete" else "Pull finished with conflicts"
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
