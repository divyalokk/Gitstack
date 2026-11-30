package com.divyalokk.gitstack

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** One tappable completion: replace [replaceLen] chars before the caret with [insert]. */
data class Suggestion(val label: String, val insert: String, val caretBack: Int, val replaceLen: Int)

/** Offline autocomplete + typing helpers for HTML, CSS and JS (used by the native editor). */
object CodeAssist {

    private val VOID = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr"
    )
    private val BOOL_ATTRS = setOf("disabled", "checked", "required", "readonly", "hidden", "autofocus")

    private val HTML_TAGS = (
        "a abbr article aside audio b body br button canvas code div footer form h1 h2 h3 h4 h5 h6 head " +
            "header hr html i iframe img input label li link main meta nav ol option p pre script section " +
            "select small span strong style svg table tbody td textarea tfoot th thead title tr ul video"
        ).split(' ')

    private val HTML_ATTRS = (
        "class id style href src alt title type name value placeholder rel charset content width height " +
            "target action method for onclick oninput onchange disabled checked required readonly hidden " +
            "lang data- aria-label tabindex autofocus maxlength min max step role"
        ).split(' ')

    private val CSS_PROPS = (
        "align-items align-self animation background background-color background-image background-position " +
            "background-repeat background-size border border-bottom border-color border-left border-radius " +
            "border-right border-top bottom box-shadow box-sizing color column-gap content cursor display " +
            "filter flex flex-direction flex-grow flex-shrink flex-wrap float font font-family font-size " +
            "font-style font-weight gap grid grid-template-areas grid-template-columns grid-template-rows " +
            "height justify-content justify-items left letter-spacing line-height list-style margin " +
            "margin-bottom margin-left margin-right margin-top max-height max-width min-height min-width " +
            "object-fit opacity order outline overflow overflow-x overflow-y padding padding-bottom " +
            "padding-left padding-right padding-top pointer-events position resize right row-gap text-align " +
            "text-decoration text-overflow text-transform top transform transition user-select " +
            "vertical-align visibility white-space width word-break z-index"
        ).split(' ')

    private val CSS_VALUES = (
        "absolute auto block bold border-box center column contain cover dashed dotted fixed flex grid " +
            "hidden inherit initial inline inline-block inline-flex italic left none normal nowrap pointer " +
            "relative repeat right row scroll solid space-around space-between space-evenly sticky stretch " +
            "transparent underline visible wrap white black red green blue gray rgba( rgb( var( calc( " +
            "linear-gradient( 100% 1fr 0"
        ).split(' ')

    private val JS_WORDS = (
        "async await break case catch class const console.log console.error continue default " +
            "document.addEventListener document.createElement document.getElementById document.querySelector " +
            "document.querySelectorAll else export extends false fetch finally for function if import let " +
            "localStorage Math.floor Math.max Math.min Math.random new null return setInterval setTimeout " +
            "switch this throw true try typeof undefined var while window JSON.parse JSON.stringify " +
            "Array.isArray Object.keys Object.values Object.entries addEventListener classList.add " +
            "classList.remove classList.toggle innerHTML textContent appendChild removeChild getAttribute " +
            "setAttribute parseInt parseFloat Promise"
        ).split(' ')

    private val TAG_RE = Regex("""<(/?)([\w-]*)$""")
    private val CLOSE_RE = Regex("""<([a-zA-Z][\w-]*)(?:\s[^<>]*)?>$""")
    private val WORD_RE = Regex("""[A-Za-z_${'$'}][\w${'$'}]{3,}""")

    private const val MAX_SCAN = 100_000

    /** Name of the tag to close when the user has just typed ">" (null for void/self-closing tags). */
    fun closingTag(before: String): String? {
        val m = CLOSE_RE.find(before) ?: return null
        if (before.endsWith("/>")) return null
        val name = m.groupValues[1]
        return if (name.lowercase() in VOID) null else name
    }

    fun suggestions(text: String, pos: Int, lang: String): List<Suggestion> {
        if (text.length > MAX_SCAN || pos < 0 || pos > text.length) return emptyList()
        val before = text.substring(0, pos)
        return when (lang) {
            "html", "xml" -> html(text, before, lang)
            "css" -> css(before)
            "javascript", "typescript", "java", "kotlin", "json" -> js(text, before)
            else -> emptyList()
        }
    }

    private fun trailing(before: String, chars: (Char) -> Boolean): String {
        var i = before.length
        while (i > 0 && chars(before[i - 1])) i--
        return before.substring(i)
    }

    private fun filter(list: List<String>, pref: String): List<String> =
        list.filter { it.startsWith(pref, ignoreCase = true) && it != pref }.take(12)

    private fun plain(words: List<String>, pref: String) =
        filter(words, pref).map { Suggestion(it, it, 0, pref.length) }

    private fun css(before: String): List<Suggestion> {
        val depth = before.count { it == '{' } - before.count { it == '}' }
        if (depth <= 0) return emptyList()
        val seg = before.substring(
            maxOf(before.lastIndexOf('{'), before.lastIndexOf(';'), before.lastIndexOf('}')) + 1
        )
        val pref = trailing(before) { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (pref.isEmpty()) return emptyList()
        return if (seg.contains(':')) plain(CSS_VALUES, pref)
        else filter(CSS_PROPS, pref).map { Suggestion(it, "$it: ;", 1, pref.length) }
    }

    private fun js(text: String, before: String): List<Suggestion> {
        val pref = trailing(before) { it.isLetterOrDigit() || it == '_' || it == '$' || it == '.' }
        if (pref.length < 2) return emptyList()
        val words = LinkedHashSet<String>(JS_WORDS)
        var count = 0
        for (m in WORD_RE.findAll(text)) {
            if (count >= 300) break
            if (words.add(m.value)) count++
        }
        return plain(words.toList(), pref)
    }

    private fun html(text: String, before: String, lang: String): List<Suggestion> {
        if (lang == "html") {
            val low = before.lowercase()
            if (low.lastIndexOf("<style") > low.lastIndexOf("</style")) return css(before)
            if (low.lastIndexOf("<script") > low.lastIndexOf("</script")) return js(text, before)
        }
        TAG_RE.find(before)?.let { m ->
            val closing = m.groupValues[1].isNotEmpty()
            val pref = m.groupValues[2]
            return filter(HTML_TAGS, pref).map { w ->
                when {
                    closing -> Suggestion(w, "$w>", 0, pref.length)
                    w in VOID -> Suggestion(w, "$w>", 0, pref.length)
                    else -> Suggestion(w, "$w></$w>", w.length + 3, pref.length)
                }
            }
        }
        val lt = before.lastIndexOf('<')
        val gt = before.lastIndexOf('>')
        if (lt > gt && before.substring(lt).count { it == '"' } % 2 == 0) {
            val pref = trailing(before) { it.isLetterOrDigit() || it == '-' }
            if (pref.isEmpty()) return emptyList()
            return filter(HTML_ATTRS, pref).map { w ->
                if (w in BOOL_ATTRS) Suggestion(w, w, 0, pref.length)
                else Suggestion(w, "$w=\"\"", 1, pref.length)
            }
        }
        return emptyList()
    }

    fun apply(value: TextFieldValue, s: Suggestion): TextFieldValue {
        val t = value.text
        val p = value.selection.start
        val start = (p - s.replaceLen).coerceAtLeast(0)
        val nt = t.substring(0, start) + s.insert + t.substring(p)
        return TextFieldValue(nt, TextRange(start + s.insert.length - s.caretBack))
    }

    /**
     * Reacts to a single typed character: auto-closes brackets/quotes/tags, types over an
     * auto-inserted closer and keeps indentation on Enter.
     */
    fun autoEdit(old: TextFieldValue, new: TextFieldValue, lang: String): TextFieldValue {
        val t = new.text
        if (t.length != old.text.length + 1 || !new.selection.collapsed) return new
        val p = new.selection.start
        if (p < 1 || p > t.length) return new
        if (t.substring(0, p - 1) != old.text.substring(0, p - 1)) return new
        val ch = t[p - 1]

        fun withText(nt: String, caret: Int) = TextFieldValue(nt, TextRange(caret))

        if (ch in ")]}\"'`" && p < t.length && t[p] == ch) {
            return withText(t.removeRange(p, p + 1), p)            // type over the closer
        }
        val pairs = mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'', '`' to '`')
        pairs[ch]?.let { closer ->
            if ((ch == '"' || ch == '\'' || ch == '`') && p >= 2 && t[p - 2].isLetterOrDigit()) return new
            return withText(t.substring(0, p) + closer + t.substring(p), p)
        }
        if (ch == '>' && lang == "html") {
            closingTag(t.substring(0, p))?.let { name ->
                return withText(t.substring(0, p) + "</$name>" + t.substring(p), p)
            }
        }
        if (ch == '\n') {
            val start = t.lastIndexOf('\n', p - 2) + 1
            val line = t.substring(start, p - 1)
            val indent = line.takeWhile { it == ' ' || it == '\t' }
            val trimmed = line.trimEnd()
            val extra = when {
                trimmed.endsWith("{") || trimmed.endsWith("(") || trimmed.endsWith("[") -> "  "
                lang == "html" && closingTag(trimmed) != null -> "  "
                else -> ""
            }
            if (extra.isNotEmpty() && p < t.length && t[p] in "})]") {
                val ins = indent + extra + "\n" + indent
                return withText(t.substring(0, p) + ins + t.substring(p), p + indent.length + extra.length)
            }
            if (indent.isNotEmpty() || extra.isNotEmpty()) {
                val ins = indent + extra
                return withText(t.substring(0, p) + ins + t.substring(p), p + ins.length)
            }
        }
        return new
    }
}
