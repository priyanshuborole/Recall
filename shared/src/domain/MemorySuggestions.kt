package com.zerotwodev.recall.domain

/** Ideas from the phone's model. Each is only shown; nothing changes until the person taps Use. */
data class MemorySuggestions(
    val tidiedText: String? = null,
    val mood: Mood? = null,
    val title: String? = null,
) {
    val isEmpty: Boolean get() = tidiedText == null && mood == null && title == null
}

/** Notes longer than this are skipped, so the small model stays quick and inside its limits. */
const val MAX_SUGGEST_CHARS = 2_500

object SuggestionPrompt {
    fun build(text: String, fromVoice: Boolean): String = buildString {
        appendLine("You help someone keep a private diary.")
        if (fromVoice) {
            appendLine("Below is a note they spoke aloud. Speech-to-text may have misheard words and missed punctuation.")
        } else {
            appendLine("Below is a note they wrote.")
        }
        appendLine("Reply with exactly these three lines and nothing else:")
        if (fromVoice) {
            appendLine("TEXT: the note with spelling, punctuation and misheard words fixed. Keep their own words, language and meaning. Add nothing.")
        } else {
            appendLine("TEXT: same")
        }
        appendLine("MOOD: one word from happy, calm, proud, grateful, sad, anxious, or none")
        appendLine("TITLE: a short title of 2 to 6 words, in their language")
        appendLine()
        appendLine("Note:")
        appendLine("\"\"\"")
        appendLine(text.trim())
        append("\"\"\"")
    }

    /** Reads the model's reply. Anything odd is dropped rather than shown. */
    fun parse(reply: String, original: String): MemorySuggestions {
        val fields = mutableMapOf<String, StringBuilder>()
        var current: String? = null
        reply.lines().forEach { raw ->
            val line = raw.trim().removePrefix("**").replace("**", "")
            val key = listOf("TEXT", "MOOD", "TITLE").firstOrNull { line.startsWith("$it:", ignoreCase = true) }
            if (key != null) {
                current = key
                fields[key] = StringBuilder(line.substring(key.length + 1).trim())
            } else if (current == "TEXT" && line.isNotEmpty()) {
                fields.getValue("TEXT").append(' ').append(line)
            }
        }
        return MemorySuggestions(
            tidiedText = fields["TEXT"]?.toString()?.let { tidied(it, original) },
            mood = fields["MOOD"]?.toString()?.let(::mood),
            title = fields["TITLE"]?.toString()?.let(::title),
        )
    }

    private fun tidied(text: String, original: String): String? {
        val cleaned = text.trim().removeSurrounding("\"").trim()
        if (cleaned.isEmpty() || cleaned.equals("same", ignoreCase = true)) return null
        if (squash(cleaned) == squash(original)) return null
        // A small model sometimes rewrites or adds a lot. Only offer it when it stays close to what was said.
        val ratio = cleaned.length.toDouble() / original.trim().length.coerceAtLeast(1)
        if (ratio < 0.7 || ratio > 1.4) return null
        return cleaned
    }

    private fun squash(text: String) = text.trim().replace(Regex("\\s+"), " ")

    private fun mood(text: String): Mood? {
        val word = text.trim().trim('.', '"', '*').lowercase()
        return Mood.entries.firstOrNull { it.name.lowercase() == word }
    }

    private fun title(text: String): String? {
        val cleaned = text.trim().trim('"', '*', '\'').trimEnd('.').trim()
        if (cleaned.isEmpty() || cleaned.length > 60 || cleaned.equals("none", ignoreCase = true)) return null
        return cleaned
    }
}
