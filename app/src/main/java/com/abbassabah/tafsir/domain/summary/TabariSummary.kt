package com.abbassabah.tafsir.domain.summary

/**
 * Offline, extractive summary for Tabari passages.
 *
 * The summarizer does not generate or paraphrase religious content. It removes
 * explicit transmission chains, ranks explanatory sentences, preserves source
 * order, and enforces a strict 300-word ceiling.
 */
object TabariSummary {
    const val MAX_WORDS = 300

    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val transmissionStart = Regex(
        "^(?:و)?(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|نا|سمعت|سألت)\\b"
    )
    private val narratorPhrase = Regex(
        "(?:عن|من رواية)\\s+(?:ابن|أبي|أبو|أم|عبد|عمر|علي|عثمان|أنس|جابر|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)\\b"
    )
    private val explanatoryTerms = listOf(
        "يعني", "أي", "معناه", "والمراد", "يريد", "يدل", "بيان", "تفسير",
        "في قوله", "قوله تعالى", "المعنى", "ذكر الله", "أمر الله", "نهى الله",
        "فإن معنى", "تأويل قوله", "معنى ذلك"
    )

    fun summarize(source: String, maxWords: Int = MAX_WORDS): String {
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 300 words." }
        val normalized = source
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), " ")
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[\\t\\u00A0 ]+"), " ")
            .trim()
        if (normalized.isBlank()) return ""

        val candidates = normalized.split(sentenceSplit)
            .mapNotNull(::removeTransmissionMaterial)
            .map { it.trim().trim(' ', '،', ';', '؛', ':', '-') }
            .filter { it.length >= 24 }
            .distinct()
        if (candidates.isEmpty()) return ""

        val ranked = candidates.withIndex()
            .map { indexed ->
                val score = explanatoryTerms.count { term -> indexed.value.contains(term) }
                indexed to score
            }
            .sortedWith(compareByDescending<Pair<IndexedValue<String>, Int>> { it.second }
                .thenBy { it.first.index })

        val keepCount = maxOf(1, kotlin.math.ceil(candidates.size * 0.60).toInt())
        val chosenIndexes = ranked.take(keepCount).map { it.first.index }.toSet()
        val chosen = candidates.filterIndexed { index, _ -> index in chosenIndexes }

        val output = StringBuilder()
        var count = 0
        for (sentence in chosen) {
            val tokens = sentence.split(Regex("\\s+")).filter(String::isNotBlank)
            if (tokens.isEmpty()) continue
            val remaining = maxWords - count
            if (remaining <= 0) break
            val piece = if (tokens.size <= remaining) sentence
                else tokens.take(remaining).joinToString(" ") + "…"
            if (output.isNotEmpty()) output.append(' ')
            output.append(piece)
            count += minOf(tokens.size, remaining)
        }
        return output.toString().trim()
    }

    /**
     * Removes an explicit isnad and its transmitter attribution while retaining
     * the explanatory clause following a narrator's "قال:". If the sentence is
     * only a transmission record, it is discarded completely.
     */
    private fun removeTransmissionMaterial(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null

        if (transmissionStart.containsMatchIn(text)) {
            val reportEnd = Regex("\\bقال\\s*[:：،]?\\s*").findAll(text).lastOrNull()
            if (reportEnd != null && reportEnd.range.last < text.lastIndex) {
                text = text.substring(reportEnd.range.last + 1).trim()
            } else {
                return null
            }
        }

        // A sentence that is itself only an attribution or report is not useful
        // as a summary. Do not remove ordinary explanatory uses of "قال".
        if (transmissionStart.containsMatchIn(text) || narratorPhrase.containsMatchIn(text)) return null
        if (Regex("^قال\\s+(?:أبو جعفر|ابن جرير|ابن عباس|مجاهد|قتادة|عكرمة|الحسن|السدي|الضحاك)\\s*[:：،]").containsMatchIn(text)) {
            text = text.replaceFirst(Regex("^قال\\s+[^:：،]+[:：،]\\s*"), "").trim()
        }
        if (text.isBlank()) return null
        return text
    }

    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
}
