package com.divyalokk.gitstack

/** One piece of a file that may contain merge-conflict markers. Lines carry no trailing newline. */
sealed interface Segment

class TextSeg(val lines: List<String>) : Segment

class ConflictSeg(
    val ours: List<String>,
    val theirs: List<String>,
    val oursLabel: String,
    val theirsLabel: String
) : Segment

enum class ConflictChoice { OURS, THEIRS, BOTH }

/** Splits [src] into plain text and conflict hunks (<<<<<<< / ======= / >>>>>>>, diff3 base is ignored). */
fun parseConflicts(src: String): List<Segment> {
    val out = mutableListOf<Segment>()
    val text = mutableListOf<String>()
    var mode = 0 // 0 text, 1 ours, 2 diff3 base, 3 theirs
    var ours = mutableListOf<String>()
    var theirs = mutableListOf<String>()
    var oursLabel = ""
    for (line in src.split("\n")) {
        when {
            mode == 0 && line.startsWith("<<<<<<<") -> {
                if (text.isNotEmpty()) {
                    out += TextSeg(text.toList())
                    text.clear()
                }
                ours = mutableListOf()
                theirs = mutableListOf()
                oursLabel = line.removePrefix("<<<<<<<").trim()
                mode = 1
            }
            mode == 1 && line.startsWith("|||||||") -> mode = 2
            (mode == 1 || mode == 2) && line.startsWith("=======") -> mode = 3
            mode == 3 && line.startsWith(">>>>>>>") -> {
                out += ConflictSeg(ours, theirs, oursLabel, line.removePrefix(">>>>>>>").trim())
                mode = 0
            }
            mode == 1 -> ours += line
            mode == 3 -> theirs += line
            mode == 2 -> Unit
            else -> text += line
        }
    }
    // A hunk that never closed means the markers are malformed: leave the file untouched.
    if (mode != 0) return listOf(TextSeg(src.split("\n")))
    if (text.isNotEmpty()) out += TextSeg(text.toList())
    return out
}

fun conflictCount(segs: List<Segment>): Int = segs.count { it is ConflictSeg }

/** Rebuilds the file, taking [choices] (one per conflict hunk, in order) for each hunk. */
fun resolveConflicts(segs: List<Segment>, choices: List<ConflictChoice>): String {
    val lines = mutableListOf<String>()
    var i = 0
    for (s in segs) {
        when (s) {
            is TextSeg -> lines += s.lines
            is ConflictSeg -> {
                when (choices.getOrElse(i) { ConflictChoice.OURS }) {
                    ConflictChoice.OURS -> lines += s.ours
                    ConflictChoice.THEIRS -> lines += s.theirs
                    ConflictChoice.BOTH -> {
                        lines += s.ours
                        lines += s.theirs
                    }
                }
                i++
            }
        }
    }
    return lines.joinToString("\n")
}
