package com.abbassabah.tafsir.domain.summary

/**
 * Offline extractive summary for Tabari passages.
 *
 * This is deliberately conservative: it never invents religious explanations.
 * It removes obvious transmission formulas, ranks explanatory sentences,
 * preserves their source order, and enforces a strict 300-word ceiling.
 */
object TabariSummary {
    const val MAX_WORDS = 300

    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val narratorLead = Regex(
        "^(?:(?:و)?(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|نا|سمعت|سألت|ذكر|روى|يروي)\\b)" +
            "|^(?:و)?عن\\s+(?:ابن|أبي|أبو|أم|عبد|عمر|علي|عثمان|أنس|جابر|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)\\b"
    )
    private val attribution = Regex(
        "(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|سمعت|سألت|\\bروى\\b|\\bيروي\\b|" +
            "عن\\s+(?:ابن|أبي|أبو|أم|عبد|عمر|علي|عثمان|أنس|جابر|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)\\b|" +
            "قال\\s+(?:أبو جعفر|ابن جرير|ابن عباس|مجاهد|قتادة|عكرمة|الحسن|السدي|الضحاك))"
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
            .map { it.trim().trim(' ', '،', ';', '؛', ':', '-') }
            .filter { it.length >= 24 }
            .filterNot { narratorLead.containsMatchIn(it) }
            .filterNot { attribution.containsMatchIn(it) }
            .distinct()
        if (candidates.isEmpty()) return ""

        val ranked = candidates.withIndex()
            .map { indexed ->
                val score = explanatoryTerms.count { term -> indexed.value.contains(term) }
                indexed to score
            }
            .sortedWith(compareByDescending<Pair<IndexedValue<String>, Int>> { it.second }
                .thenBy { it.first.index })

        // Keep the strongest explanatory material rather than returning every
        // source sentence unchanged. At least one sentence survives when any
        // candidate exists; ties retain the original order.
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

    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
}
