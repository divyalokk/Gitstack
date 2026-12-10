package com.divyalokk.gitstack

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

private val HTML_EXT = setOf("html", "htm")

/** Picks the page to preview: the open HTML file, else index.html nearby, else any HTML file in the repo. */
fun findPreviewEntry(repo: File, open: File?, currentDir: File?): File? {
    if (open != null && open.exists() && open.extension.lowercase() in HTML_EXT) return open
    val dir = open?.parentFile ?: currentDir ?: repo
    listOf(File(dir, "index.html"), File(repo, "index.html")).firstOrNull { it.isFile }?.let { return it }
    dir.listFiles { f -> f.isFile && f.extension.lowercase() in HTML_EXT }?.minByOrNull { it.name }?.let { return it }
    return repo.walkTopDown()
        .onEnter { it.name != ".git" }
        .firstOrNull { it.isFile && it.extension.lowercase() in HTML_EXT }
}

private fun isRemote(ref: String) =
    ref.startsWith("http://") || ref.startsWith("https://") || ref.startsWith("//") ||
        ref.startsWith("data:") || ref.startsWith("#")

private fun resolveLocal(ref: String, entry: File, repo: File): File? {
    val clean = ref.substringBefore('?').substringBefore('#')
    if (clean.isBlank() || isRemote(ref)) return null
    val f = if (clean.startsWith("/")) File(repo, clean.trimStart('/')) else File(entry.parentFile, clean)
    val canonical = runCatching { f.canonicalFile }.getOrNull() ?: return null
    val root = runCatching { repo.canonicalFile }.getOrNull() ?: return null
    return if (canonical.isFile && canonical.path.startsWith(root.path)) canonical else null
}

private fun attr(tag: String, name: String): String? =
    Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
        .find(tag)?.groupValues?.let { g -> g[2].ifEmpty { g[3].ifEmpty { g[4] } } }

/**
 * Combines an HTML file with the local CSS and JS it links to into ONE self-contained page,
 * so the preview shows HTML + CSS + JS working together.
 */
fun buildPreviewHtml(entry: File, repo: File): String {
    var html = entry.readText()

    // <link rel="stylesheet" href="style.css">  ->  <style>…</style>
    html = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE).replace(html) { m ->
        val tag = m.value
        val rel = attr(tag, "rel")?.lowercase().orEmpty()
        val href = attr(tag, "href")
        val file = if (rel.contains("stylesheet") && href != null) resolveLocal(href, entry, repo) else null
        if (file == null) tag
        else "<style>\n${file.readText().replace("</style", "<\\/style")}\n</style>"
    }

    // <script src="script.js"></script>  ->  <script>…</script>
    html = Regex("""<script\b([^>]*)>\s*</script\s*>""", RegexOption.IGNORE_CASE).replace(html) { m ->
        val attrs = m.groupValues[1]
        val src = attr(attrs, "src")
        val file = if (src != null) resolveLocal(src, entry, repo) else null
        if (file == null) m.value
        else {
            val rest = attrs.replace(Regex("""\bsrc\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE), "").trim()
            val open = if (rest.isEmpty()) "<script>" else "<script $rest>"
            "$open\n${file.readText().replace("</script", "<\\/script")}\n</script>"
        }
    }
    return html
}

/** One line printed by the page through console.log / warn / error (or an uncaught JS error). */
private data class ConsoleLine(val level: ConsoleMessage.MessageLevel, val text: String)

/**
 * A pending alert(), confirm() or prompt() from the page. The WebView blocks the page's JavaScript until
 * the result is answered, so every path (OK, Cancel, dismiss, page reload) must end in confirm() or cancel().
 */
private sealed class JsDialog(val message: String) {
    abstract fun confirm(input: String)
    abstract fun cancel()

    class Alert(message: String, private val result: JsResult) : JsDialog(message) {
        override fun confirm(input: String) = result.confirm()
        override fun cancel() = result.confirm()
    }

    class Confirm(message: String, private val result: JsResult) : JsDialog(message) {
        override fun confirm(input: String) = result.confirm()
        override fun cancel() = result.cancel()
    }

    class Prompt(message: String, val default: String, private val result: JsPromptResult) : JsDialog(message) {
        override fun confirm(input: String) = result.confirm(input)
        override fun cancel() = result.cancel()
    }
}

@Composable
private fun JsDialogHost(d: JsDialog, onDone: () -> Unit) {
    var text by remember(d) { mutableStateOf((d as? JsDialog.Prompt)?.default ?: "") }
    val cancel = {
        d.cancel()
        onDone()
    }
    val dismiss: (@Composable () -> Unit)? =
        if (d is JsDialog.Alert) null else { { TextButton(onClick = cancel) { Text("Cancel") } } }
    AlertDialog(
        onDismissRequest = cancel,
        title = {
            Text(
                when (d) {
                    is JsDialog.Alert -> "Alert"
                    is JsDialog.Confirm -> "Confirm"
                    is JsDialog.Prompt -> "Prompt"
                }
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 320.dp)) {
                Text(d.message, style = MaterialTheme.typography.bodyMedium)
                if (d is JsDialog.Prompt) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                d.confirm(text)
                onDone()
            }) { Text("OK") }
        },
        dismissButton = dismiss
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewDialog(
    title: String,
    html: String,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var jsDialog by remember { mutableStateOf<JsDialog?>(null) }
    var showConsole by remember { mutableStateOf(false) }
    val consoleLines = remember { mutableStateListOf<ConsoleLine>() }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Preview · $title",
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { showConsole = !showConsole }) {
                        Text(if (consoleLines.isEmpty()) "Console" else "Console (${consoleLines.size})")
                    }
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    // A new load starts fresh: drop old log lines and answer any dialog still waiting.
                                    consoleLines.clear()
                                    jsDialog?.cancel()
                                    jsDialog = null
                                }
                            }
                            // Without a WebChromeClient the WebView silently ignores alert(), confirm(),
                            // prompt() and console.*, so all four are handled here.
                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(m: ConsoleMessage?): Boolean {
                                    if (m == null) return false
                                    val where = if (m.lineNumber() > 0) "  (line ${m.lineNumber()})" else ""
                                    consoleLines.add(ConsoleLine(m.messageLevel(), m.message() + where))
                                    if (consoleLines.size > 300) consoleLines.removeRange(0, consoleLines.size - 300)
                                    return true
                                }

                                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    if (result == null) return false
                                    jsDialog?.cancel()
                                    jsDialog = JsDialog.Alert(message.orEmpty(), result)
                                    return true
                                }

                                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    if (result == null) return false
                                    jsDialog?.cancel()
                                    jsDialog = JsDialog.Confirm(message.orEmpty(), result)
                                    return true
                                }

                                override fun onJsPrompt(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    defaultValue: String?,
                                    result: JsPromptResult?
                                ): Boolean {
                                    if (result == null) return false
                                    jsDialog?.cancel()
                                    jsDialog = JsDialog.Prompt(message.orEmpty(), defaultValue.orEmpty(), result)
                                    return true
                                }
                            }
                        }
                    },
                    update = { view ->
                        webView = view
                        if (view.tag != html) {
                            view.tag = html
                            view.loadDataWithBaseURL("https://preview.gitstack.local/", html, "text/html", "utf-8", null)
                        }
                    }
                )
                if (showConsole) {
                    ConsolePanel(consoleLines, onClear = { consoleLines.clear() })
                }
            }
        }
    }

    jsDialog?.let { d -> JsDialogHost(d, onDone = { jsDialog = null }) }

    DisposableEffect(Unit) {
        onDispose {
            // Never leave the page blocked on a dialog nobody will answer.
            jsDialog?.cancel()
            webView?.destroy()
        }
    }
}

@Composable
private fun ConsolePanel(lines: List<ConsoleLine>, onClear: () -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size) { scroll.animateScrollTo(scroll.maxValue) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Console",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge
                )
                TextButton(onClick = onClear) { Text("Clear") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp)) {
                if (lines.isEmpty()) {
                    Text(
                        "console.log, warn and error output (and JS errors) shows up here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                lines.forEach { line ->
                    val color = when (line.level) {
                        ConsoleMessage.MessageLevel.ERROR -> MaterialTheme.colorScheme.error
                        ConsoleMessage.MessageLevel.WARNING -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Text(
                        line.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = color,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}
