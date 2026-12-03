package com.divyalokk.gitstack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

fun languageFor(file: File): String = when (file.extension.lowercase()) {
    "kt", "kts" -> "kotlin"
    "java" -> "java"
    "js", "mjs", "jsx" -> "javascript"
    "ts", "tsx" -> "typescript"
    "py" -> "python"
    "json" -> "json"
    "html", "htm" -> "html"
    "css" -> "css"
    "md" -> "markdown"
    "xml" -> "xml"
    "yml", "yaml" -> "yaml"
    "sh" -> "shell"
    "c", "h" -> "c"
    "cpp", "cc", "hpp" -> "cpp"
    "go" -> "go"
    "rs" -> "rust"
    "sql" -> "sql"
    "gradle" -> "groovy"
    "php" -> "php"
    "rb" -> "ruby"
    "swift" -> "swift"
    else -> "plaintext"
}

private val C_COMMENT = Color(0xFF008000)
private val C_STRING = Color(0xFFA31515)
private val C_NUMBER = Color(0xFF098658)
private val C_KEYWORD = Color(0xFF0000FF)
private val C_TAG = Color(0xFF800000)
private val C_ATTR = Color(0xFFE50000)
private val C_AT = Color(0xFFAF00DB)
private val C_MARK = Color(0xFFFDE68A)
private val C_MARK_CURRENT = Color(0xFFFB923C)
private val C_FLASH = Color(0xFFBFDBFE)

private val CODE_RE = Regex(
    """(//[^\n]*|/\*[\s\S]*?(?:\*/|$))|("(?:\\.|[^"\\\n])*"?|'(?:\\.|[^'\\\n])*'?|`(?:\\.|[^`\\])*`?)|(\b0x[0-9a-fA-F]+\b|\b\d[\d_.]*\b)|(\b[A-Za-z_${'$'}][\w${'$'}]*\b)"""
)
private val HTML_RE = Regex(
    """(<!--[\s\S]*?(?:-->|$))|(</?[A-Za-z][\w:-]*)|("[^"]*"|'[^']*')|([\w:-]+(?==))|(/?>)"""
)
private val CSS_RE = Regex(
    """(/\*[\s\S]*?(?:\*/|$))|("(?:\\.|[^"\\\n])*"?|'(?:\\.|[^'\\\n])*'?)|(@[\w-]+)|(#[0-9a-fA-F]{3,8}\b|-?\d*\.?\d+(?:px|em|rem|%|vh|vw|s|ms|deg|fr)?)|([A-Za-z-][\w-]*(?=\s*:))"""
)
private val KEYWORDS = setOf(
    "abstract", "async", "await", "boolean", "break", "case", "catch", "class", "const", "continue",
    "default", "do", "double", "else", "enum", "export", "extends", "false", "final", "finally", "float",
    "for", "fun", "function", "if", "implements", "import", "in", "instanceof", "int", "interface", "let",
    "long", "new", "null", "object", "of", "override", "package", "private", "protected", "public",
    "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "undefined", "val",
    "var", "void", "while", "with", "yield"
)

/** Syntax colours plus find-match backgrounds ([marks] are start offsets, each [markLen] long). */
private fun highlightNative(
    src: String,
    lang: String,
    marks: List<Int> = emptyList(),
    markLen: Int = 0,
    current: Int = -1,
    flash: IntRange? = null
): AnnotatedString = buildAnnotatedString {
    append(src)
    fun paint(r: IntRange, c: Color) = addStyle(SpanStyle(color = c), r.first, r.last + 1)
    if (src.length <= 60_000) {
        when (lang) {
            "html", "xml" -> for (m in HTML_RE.findAll(src)) {
                val g = m.groups
                when {
                    g[1] != null -> paint(m.range, C_COMMENT)
                    g[2] != null -> paint(m.range, C_TAG)
                    g[3] != null -> paint(m.range, C_KEYWORD)
                    g[4] != null -> paint(m.range, C_ATTR)
                    g[5] != null -> paint(m.range, C_TAG)
                }
            }
            "css" -> for (m in CSS_RE.findAll(src)) {
                val g = m.groups
                when {
                    g[1] != null -> paint(m.range, C_COMMENT)
                    g[2] != null -> paint(m.range, C_STRING)
                    g[3] != null -> paint(m.range, C_AT)
                    g[4] != null -> paint(m.range, C_NUMBER)
                    g[5] != null -> paint(m.range, C_ATTR)
                }
            }
            "plaintext", "markdown", "yaml", "shell", "python", "sql", "ruby", "groovy" -> Unit
            else -> for (m in CODE_RE.findAll(src)) {
                val g = m.groups
                when {
                    g[1] != null -> paint(m.range, C_COMMENT)
                    g[2] != null -> paint(m.range, C_STRING)
                    g[3] != null -> paint(m.range, C_NUMBER)
                    g[4] != null && m.value in KEYWORDS -> paint(m.range, C_KEYWORD)
                }
            }
        }
    }
    if (flash != null) {
        val s = flash.first.coerceIn(0, src.length)
        val e = (flash.last + 1).coerceIn(s, src.length)
        if (e > s) addStyle(SpanStyle(background = C_FLASH), s, e)
    }
    marks.forEachIndexed { i, s ->
        val e = (s + markLen).coerceAtMost(src.length)
        if (s in 0 until e) {
            addStyle(SpanStyle(background = if (i == current) C_MARK_CURRENT else C_MARK), s, e)
        }
    }
}

private fun findAll(text: String, query: String, matchCase: Boolean): List<Int> {
    if (query.isEmpty()) return emptyList()
    val out = ArrayList<Int>()
    var i = text.indexOf(query, 0, ignoreCase = !matchCase)
    while (i >= 0 && out.size < 5000) {
        out.add(i)
        i = text.indexOf(query, i + query.length, ignoreCase = !matchCase)
    }
    return out
}

private val SYMBOLS = listOf(
    "Tab", "{", "}", "(", ")", "[", "]", "<", ">", ";", ":", "\"", "'", "=", "+", "-", "*", "/", "\\",
    "&", "|", "!", "_", "#", "$", "%", "?", ",", "."
)

@Composable
private fun FindField(value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(Color.White, RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (value.isEmpty()) Text(hint, fontSize = 13.sp, color = Color(0xFF94A3B8))
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF0F172A)),
            cursorBrush = SolidColor(Color(0xFF0F172A)),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ToolIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) Color(0xFF334155) else Color(0xFFCBD5E1),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * The app's code editor: syntax highlighting, auto-indent/brackets, a suggestion bar, undo/redo,
 * find & replace and a symbols row above the keyboard.
 */
@Composable
fun CodeEditor(
    file: File,
    text: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    jumpToLine: Int? = null,
    onJumpConsumed: () -> Unit = {}
) {
    val lang = languageFor(file)
    val scope = rememberCoroutineScope()
    var tfv by remember(file.absolutePath, text) { mutableStateOf(TextFieldValue(text)) }
    val undo = remember(file.absolutePath, text) { ArrayList<TextFieldValue>() }
    val redo = remember(file.absolutePath, text) { ArrayList<TextFieldValue>() }
    var lastPush by remember(file.absolutePath, text) { mutableStateOf(0L) }
    var canUndo by remember(file.absolutePath, text) { mutableStateOf(false) }
    var canRedo by remember(file.absolutePath, text) { mutableStateOf(false) }
    var layout by remember(file.absolutePath, text) { mutableStateOf<TextLayoutResult?>(null) }
    var flash by remember(file.absolutePath, text) { mutableStateOf<IntRange?>(null) }
    var focused by remember { mutableStateOf(false) }
    val vScroll = rememberScrollState()

    var findOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(0) }

    val matches = remember(tfv.text, query, matchCase, findOpen) {
        if (findOpen) findAll(tfv.text, query, matchCase) else emptyList()
    }
    val cur = if (matches.isEmpty()) -1 else current.coerceIn(0, matches.lastIndex)

    /** Applies a new editor value; text changes are recorded for undo (typing bursts are merged). */
    fun update(nv: TextFieldValue, record: Boolean = true) {
        val changed = nv.text != tfv.text
        if (changed && record) {
            val now = System.currentTimeMillis()
            val small = abs(nv.text.length - tfv.text.length) <= 1
            if (!(small && undo.isNotEmpty() && now - lastPush < 700)) {
                undo.add(tfv)
                if (undo.size > 200) undo.removeAt(0)
            }
            lastPush = now
            redo.clear()
        }
        tfv = nv
        if (changed) {
            flash = null
            onChange(nv.text)
        }
        canUndo = undo.isNotEmpty()
        canRedo = redo.isNotEmpty()
    }

    fun doUndo() {
        if (undo.isEmpty()) return
        val prev = undo.removeAt(undo.lastIndex)
        redo.add(tfv)
        tfv = prev
        onChange(prev.text)
        canUndo = undo.isNotEmpty()
        canRedo = true
    }

    fun doRedo() {
        if (redo.isEmpty()) return
        val next = redo.removeAt(redo.lastIndex)
        undo.add(tfv)
        tfv = next
        onChange(next.text)
        canUndo = true
        canRedo = redo.isNotEmpty()
    }

    fun scrollToOffset(off: Int) {
        val l = layout ?: return
        val line = l.getLineForOffset(off.coerceIn(0, tfv.text.length))
        val top = l.getLineTop(line).toInt()
        scope.launch { vScroll.animateScrollTo((top - 120).coerceAtLeast(0)) }
    }

    fun goToMatch(idx: Int) {
        if (matches.isEmpty()) return
        val i = ((idx % matches.size) + matches.size) % matches.size
        current = i
        val s = matches[i]
        tfv = tfv.copy(selection = TextRange(s, s + query.length))
        scrollToOffset(s)
    }

    // A new search term jumps to the first match at or after the caret
    LaunchedEffect(query, matchCase, findOpen) {
        if (findOpen && matches.isNotEmpty()) {
            val caret = tfv.selection.start
            val first = matches.indexOfFirst { it >= caret }.let { if (it < 0) 0 else it }
            goToMatch(first)
        }
    }

    // Jump requested from a search result: select the line, scroll to it and flash it briefly
    LaunchedEffect(jumpToLine, layout) {
        val ln = jumpToLine
        if (ln != null && layout != null) {
            val t = tfv.text
            var off = 0
            var i = 1
            while (i < ln) {
                val nl = t.indexOf('\n', off)
                if (nl < 0) break
                off = nl + 1
                i++
            }
            val end = t.indexOf('\n', off).let { if (it < 0) t.length else it }
            tfv = tfv.copy(selection = TextRange(off, end))
            flash = off until end
            scrollToOffset(off)
            onJumpConsumed()
            delay(2500)
            flash = null
        }
    }

    val highlighter = remember(lang, matches, cur, query.length, flash) {
        VisualTransformation { t ->
            TransformedText(
                highlightNative(t.text, lang, matches, query.length, cur, flash),
                OffsetMapping.Identity
            )
        }
    }
    // Suggestions are recomputed only when the text or caret moves
    val suggestions = remember(tfv.text, tfv.selection, lang) {
        if (tfv.selection.collapsed) CodeAssist.suggestions(tfv.text, tfv.selection.start, lang) else emptyList()
    }

    fun insertSymbol(s: String) {
        val sel = tfv.selection
        val ins = if (s == "Tab") "  " else s
        val nt = tfv.text.replaceRange(sel.min, sel.max, ins)
        val nv = TextFieldValue(nt, TextRange(sel.min + ins.length))
        update(CodeAssist.autoEdit(tfv, nv, lang))
    }

    fun moveCaret(delta: Int) {
        val pos = (tfv.selection.end + delta).coerceIn(0, tfv.text.length)
        update(tfv.copy(selection = TextRange(pos)), record = false)
    }

    Column(modifier.background(Color.White)) {
        // Undo / redo / find toolbar
        Row(
            Modifier.fillMaxWidth().background(Color(0xFFF8FAFC)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolIcon(Icons.Outlined.Undo, "Undo", canUndo) { doUndo() }
            ToolIcon(Icons.Outlined.Redo, "Redo", canRedo) { doRedo() }
            ToolIcon(Icons.Outlined.FindReplace, "Find and replace") { findOpen = !findOpen }
            Spacer(Modifier.weight(1f))
            val line = remember(tfv.text, tfv.selection) {
                tfv.text.substring(0, tfv.selection.start.coerceIn(0, tfv.text.length)).count { it == '\n' } + 1
            }
            Text(
                "Ln $line",
                modifier = Modifier.padding(end = 10.dp),
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
        }

        if (findOpen) {
            Column(
                Modifier.fillMaxWidth().background(Color(0xFFF1F5F9)).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FindField(query, { query = it; current = 0 }, "Find", Modifier.weight(1f))
                    Text(
                        if (query.isEmpty()) "" else if (matches.isEmpty()) "0" else "${cur + 1}/${matches.size}",
                        modifier = Modifier.padding(horizontal = 8.dp),
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    ToolIcon(Icons.Outlined.KeyboardArrowUp, "Previous match", matches.isNotEmpty()) { goToMatch(cur - 1) }
                    ToolIcon(Icons.Outlined.KeyboardArrowDown, "Next match", matches.isNotEmpty()) { goToMatch(cur + 1) }
                    Text(
                        "Aa",
                        modifier = Modifier
                            .clickable { matchCase = !matchCase }
                            .background(if (matchCase) Color(0xFFBFDBFE) else Color.Transparent, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        fontSize = 13.sp,
                        color = Color(0xFF334155)
                    )
                    ToolIcon(Icons.Outlined.Close, "Close find") { findOpen = false }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FindField(replacement, { replacement = it }, "Replace with", Modifier.weight(1f))
                    Spacer(Modifier.width(4.dp))
                    TextButton(
                        enabled = cur >= 0,
                        onClick = {
                            val s = matches[cur]
                            val nt = tfv.text.replaceRange(s, s + query.length, replacement)
                            update(TextFieldValue(nt, TextRange(s + replacement.length)))
                        }
                    ) { Text("Replace") }
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val nt = tfv.text.replace(query, replacement, ignoreCase = !matchCase)
                            update(TextFieldValue(nt, TextRange(0)))
                        }
                    ) { Text("All") }
                }
            }
        }

        BasicTextField(
            value = tfv,
            onValueChange = { nv ->
                val textChanged = nv.text != tfv.text
                update(if (textChanged) CodeAssist.autoEdit(tfv, nv, lang) else nv)
            },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = Color(0xFF1E293B)),
            cursorBrush = SolidColor(Color(0xFF0F172A)),
            visualTransformation = highlighter,
            onTextLayout = { layout = it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
                .padding(10.dp)
                .onFocusChanged { focused = it.isFocused }
        )
        // Suggestion bar sits right above the keyboard
        if (suggestions.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF1F5F9))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestions.forEach { s ->
                    Text(
                        s.label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = Color(0xFF0F172A),
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(6.dp))
                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(6.dp))
                            .clickable {
                                val nv = CodeAssist.apply(tfv, s)
                                update(nv)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
        // Symbols row: the keys that are slow to reach on a phone keyboard
        if (focused) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFE2E8F0))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf("←", "→").forEachIndexed { i, label ->
                    SymbolKey(label) { moveCaret(if (i == 0) -1 else 1) }
                }
                SYMBOLS.forEach { s -> SymbolKey(s) { insertSymbol(s) } }
            }
        }
    }
}

@Composable
private fun SymbolKey(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontFamily = FontFamily.Monospace,
        fontSize = 15.sp,
        color = Color(0xFF0F172A),
        modifier = Modifier
            .background(Color.White, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}
