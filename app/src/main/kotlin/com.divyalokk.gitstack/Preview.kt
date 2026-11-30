package com.divyalokk.gitstack

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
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
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView?.destroy() }
    }
}
