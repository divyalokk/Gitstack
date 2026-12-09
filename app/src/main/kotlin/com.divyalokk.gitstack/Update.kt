package com.divyalokk.gitstack

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A newer GitHub release than the installed app. [version] has no leading "v". */
data class UpdateInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    /** Size of the APK asset in bytes (0 when GitHub did not say). */
    val apkSize: Long = 0,
    /** The release's ".sha256" asset, used to verify the download when present. */
    val shaUrl: String? = null
)

/** Where the in-app update currently stands; shown in Settings and in the start-up dialog. */
sealed interface UpdateStatus {
    object Idle : UpdateStatus
    object Checking : UpdateStatus
    object UpToDate : UpdateStatus
    data class Available(val info: UpdateInfo) : UpdateStatus
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateStatus
    data class Ready(val info: UpdateInfo, val file: File) : UpdateStatus
    data class Failed(val message: String, val info: UpdateInfo? = null) : UpdateStatus
}

/** Looks up the newest published GitHub release. Everything here is blocking: call from Dispatchers.IO. */
object UpdateChecker {
    private const val LATEST_URL = "https://api.github.com/repos/divyalokk/Gitstack/releases/latest"
    private const val RELEASES_URL = "https://github.com/divyalokk/Gitstack/releases"

    /** Returns the latest release, or null when offline, rate limited or the response is unreadable. */
    fun fetchLatest(): UpdateInfo? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Gitstack-Android")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            if (tag.isBlank()) return null
            var apk: String? = null
            var apkSize = 0L
            var sha: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    val url = a.optString("browser_download_url").ifBlank { null }
                    if (apk == null && name.endsWith(".apk", ignoreCase = true)) {
                        apk = url
                        apkSize = a.optLong("size", 0L)
                    } else if (sha == null && name.endsWith(".apk.sha256", ignoreCase = true)) {
                        sha = url
                    }
                }
            }
            UpdateInfo(
                tag = tag,
                version = tag.removePrefix("v").removePrefix("V"),
                notes = json.optString("body").trim(),
                pageUrl = json.optString("html_url").ifBlank { RELEASES_URL },
                apkUrl = apk,
                apkSize = apkSize,
                shaUrl = sha
            )
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** True when [latest] is a higher dotted version than [current] (1.0.10 > 1.0.9; "-beta" suffixes ignored). */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').substringBefore('+')
            .split('.').map { it.trim().toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Version name of the installed app, e.g. "1.0.7". */
    fun installedVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}

enum class InstallResult { STARTED, NEEDS_PERMISSION, FAILED }

/** Downloads a release APK into the app's cache and hands it to Android's package installer. */
object UpdateInstaller {
    private fun updatesDir(context: Context) = File(context.cacheDir, "updates")

    /** Removes APKs left over from earlier downloads. Blocking. */
    fun cleanup(context: Context) {
        updatesDir(context).listFiles()?.forEach { it.delete() }
    }

    /**
     * Downloads [info]'s APK and returns the verified file. Blocking: call from Dispatchers.IO.
     * [onProgress] gets (bytes done, bytes total or 0 if unknown), about once per percent.
     * Throws with a readable message when the download fails or the file is not a Gitstack APK.
     */
    fun download(context: Context, info: UpdateInfo, onProgress: (Long, Long) -> Unit): File {
        val url = info.apkUrl ?: throw IllegalStateException("This release has no APK file.")
        val dir = updatesDir(context).apply { mkdirs() }
        cleanup(context)
        val target = File(dir, "Gitstack-${info.version}.apk")
        val part = File(dir, target.name + ".part")
        val digest = MessageDigest.getInstance("SHA-256")

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Gitstack-Android")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Download failed (HTTP ${conn.responseCode}).")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSize
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else done.toInt() / (512 * 1024)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(done, total)
                        }
                    }
                }
            }
            if (total > 0 && done != total) {
                part.delete()
                throw IllegalStateException("Download was cut off. Try again.")
            }
            onProgress(done, total)
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            conn.disconnect()
        }

        // The release ships "<apk>.sha256"; when it is there the file must match it.
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        val expected = info.shaUrl?.let { fetchText(it) }?.trim()?.substringBefore(' ')?.lowercase()
        if (expected != null && expected.length == 64 && expected != actual) {
            part.delete()
            throw IllegalStateException("Checksum mismatch: the download is corrupted. Try again.")
        }

        val pkg = context.packageManager.getPackageArchiveInfo(part.absolutePath, 0)
        if (pkg == null || pkg.packageName != context.packageName) {
            part.delete()
            throw IllegalStateException("The downloaded file is not a Gitstack APK.")
        }
        if (!part.renameTo(target)) {
            part.delete()
            throw IllegalStateException("Could not save the downloaded APK.")
        }
        return target
    }

    private fun fetchText(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Gitstack-Android")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Opens Android's installer for [file]. When "Install unknown apps" is not yet allowed for Gitstack,
     * opens that settings page instead and returns [InstallResult.NEEDS_PERMISSION].
     */
    fun install(context: Context, file: File): InstallResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            return try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                InstallResult.NEEDS_PERMISSION
            } catch (e: Exception) {
                InstallResult.FAILED
            }
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            InstallResult.STARTED
        } catch (e: Exception) {
            InstallResult.FAILED
        }
    }
}

private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)

private fun installHint(result: InstallResult): String? = when (result) {
    InstallResult.STARTED -> null
    InstallResult.NEEDS_PERMISSION ->
        "Allow \"Install unknown apps\" for Gitstack on the page that just opened, come back and tap Install again."
    InstallResult.FAILED -> "Couldn't open the Android installer."
}

/** Status line plus a progress bar while downloading. */
@Composable
private fun UpdateStatusBlock(status: UpdateStatus) {
    val text = when (status) {
        UpdateStatus.Idle -> "Check GitHub for a newer version of Gitstack."
        UpdateStatus.Checking -> "Checking for updates…"
        UpdateStatus.UpToDate -> "You're on the latest version."
        is UpdateStatus.Available -> "Gitstack ${status.info.version} is available."
        is UpdateStatus.Downloading -> {
            val pct = if (status.total > 0) " ${(status.done * 100 / status.total).toInt()}%" else ""
            val size = if (status.total > 0) " (${megabytes(status.done)} of ${megabytes(status.total)})"
            else " (${megabytes(status.done)})"
            "Downloading ${status.info.version}…$pct$size"
        }
        is UpdateStatus.Ready -> "Gitstack ${status.info.version} is downloaded and ready to install."
        is UpdateStatus.Failed -> status.message
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (status is UpdateStatus.Failed) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (status is UpdateStatus.Downloading) {
            if (status.total > 0) {
                LinearProgressIndicator(
                    progress = { (status.done.toFloat() / status.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * The one button that fits the current [status]: check, download, install or retry.
 * [onHint] receives a short instruction when the installer needs something from the user.
 */
@Composable
private fun UpdateActionButton(
    status: UpdateStatus,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onHint: (String?) -> Unit,
    compact: Boolean = false
) {
    val context = LocalContext.current
    val label: String
    val enabled: Boolean
    val action: () -> Unit
    when (status) {
        UpdateStatus.Checking -> {
            label = "Checking…"; enabled = false; action = {}
        }
        is UpdateStatus.Downloading -> {
            label = "Downloading…"; enabled = false; action = {}
        }
        is UpdateStatus.Available -> {
            label = "Download & install"; enabled = true
            action = { onHint(null); onDownload() }
        }
        is UpdateStatus.Ready -> {
            label = "Install"; enabled = true
            action = { onHint(installHint(UpdateInstaller.install(context, status.file))) }
        }
        is UpdateStatus.Failed -> {
            if (status.info != null) {
                label = "Retry download"; enabled = true
                action = { onHint(null); onDownload() }
            } else {
                label = "Check again"; enabled = true
                action = { onHint(null); onCheck() }
            }
        }
        else -> {
            label = "Check for updates"; enabled = true
            action = { onHint(null); onCheck() }
        }
    }
    if (compact) TextButton(onClick = action, enabled = enabled) { Text(label) }
    else Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

/** Body of the "App update" card in Settings. */
@Composable
fun UpdateSectionContent(
    status: UpdateStatus,
    currentVersion: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit
) {
    val context = LocalContext.current
    var hint by remember { mutableStateOf<String?>(null) }
    val failedInfo = (status as? UpdateStatus.Failed)?.info
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Installed version", style = MaterialTheme.typography.bodyMedium)
            Text(
                currentVersion,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        UpdateStatusBlock(status)
        hint?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        UpdateActionButton(status, onCheck, onDownload, onHint = { hint = it })
        if (failedInfo != null && failedInfo.apkUrl == null) {
            OutlinedButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(failedInfo.pageUrl)))
                    } catch (e: Exception) {
                        // No browser installed: nothing more we can do here.
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open release page") }
        }
    }
}

/** Shown once at app start when GitHub has a newer release; downloads and installs it without leaving the app. */
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    status: UpdateStatus,
    currentVersion: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    var hint by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update available") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Gitstack ${info.version} is out. You have $currentVersion.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                if (status is UpdateStatus.Downloading || status is UpdateStatus.Ready || status is UpdateStatus.Failed) {
                    UpdateStatusBlock(status)
                }
                hint?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (info.notes.isNotBlank()) {
                    Text(
                        info.notes.take(1200),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            UpdateActionButton(status, onCheck = {}, onDownload = onDownload, onHint = { hint = it }, compact = true)
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } }
    )
}
