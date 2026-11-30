package com.divyalokk.gitstack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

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

private fun highlightNative(src: String, lang: String): AnnotatedString = buildAnnotatedString {
    append(src)
    if (src.length > 60_000) return@buildAnnotatedString
    fun paint(r: IntRange, c: Color) = addStyle(SpanStyle(color = c), r.first, r.last + 1)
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

/** The app's code editor: syntax highlighting, auto-indent/brackets and a suggestion bar. */
@Composable
fun CodeEditor(
    file: File,
    text: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = languageFor(file)
    var tfv by remember(file.absolutePath, text) { mutableStateOf(TextFieldValue(text)) }
    val highlighter = remember(lang) {
        VisualTransformation { t -> TransformedText(highlightNative(t.text, lang), OffsetMapping.Identity) }
    }
    // Suggestions are recomputed only when the text or caret moves
    val suggestions = remember(tfv.text, tfv.selection, lang) {
        if (tfv.selection.collapsed) CodeAssist.suggestions(tfv.text, tfv.selection.start, lang) else emptyList()
    }
    Column(modifier.background(Color.White)) {
        BasicTextField(
            value = tfv,
            onValueChange = { nv ->
                val textChanged = nv.text != tfv.text
                tfv = if (textChanged) CodeAssist.autoEdit(tfv, nv, lang) else nv
                if (textChanged) onChange(tfv.text)
            },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = Color(0xFF1E293B)),
            cursorBrush = SolidColor(Color(0xFF0F172A)),
            visualTransformation = highlighter,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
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
                                tfv = nv
                                onChange(nv.text)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
