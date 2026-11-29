package com.abbassabah.tafsir.domain.summary

/**
 * Offline, extractive condensation of the imported Tabari passage.
 *
 * It does not generate new religious claims: it selects explanatory sentences
 * from the source, omits narration-chain sentences, preserves source order,
 * and enforces a hard word limit.
 */
object TabariSummary {
    const val MAX_WORDS = 300

    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val chainMarkers = Regex(
        "(حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|ثنا|سمعت|سألت|\\bروى\\b|\\bيروي\\b|" +
            "عن\\s+(ابن|أبي|أبو|أم|عبد|عمر|علي|عثمان|أنس|جابر|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)|" +
            "قال\\s+(أبو جعفر|ابن جرير|ابن عباس|مجاهد|قتادة|عكرمة|الحسن|السدي|الضحاك))"
    )

    private val explanatoryTerms = listOf(
        "يعني", "أي", "معناه", "والمراد", "يريد", "يدل", "بيان", "تفسير",
        "في قوله", "قوله تعالى", "المعنى", "ذكر الله", "أمر الله", "نهى الله"
    )

    fun summarize(source: String, maxWords: Int = MAX_WORDS): String {
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 300 words." }
        val normalized = source
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[\\t\\u00A0 ]+"), " ")
            .trim()
        if (normalized.isBlank()) return ""

        val withoutLeadingIsnad = normalized.replace(
            Regex("(حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|ثنا|سمعت|سألت|عن\\\\s+(ابن|أبي|أبو|أم|عبد|عمر|علي|عثمان|أنس|جابر|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي))[^.!؟؛]{0,220}?(قال|يقول)[:：]?\\\\s*"),
            ""
        )
        val candidates = withoutLeadingIsnad.split(sentenceSplit)
            .map { it.trim().trim(' ', '،', ';', '؛', ':', '-') }
            .filter { it.length >= 24 }
            .filterNot { chainMarkers.containsMatchIn(it) }
            .distinct()

        if (candidates.isEmpty()) return ""

        // Prefer explanatory statements over transmission/formulaic material,
        // while retaining their original order in the final summary.
        val selected = candidates.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<String>> { item ->
                    explanatoryTerms.count { term -> item.value.contains(term) }
                }.thenBy { it.index }
            )
            .map { it.index }
            .toSet()

        val ordered = candidates.filterIndexed { index, _ -> index in selected }
        val result = StringBuilder()
        var words = 0
        for (sentence in ordered) {
            val sentenceWords = sentence.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (sentenceWords.isEmpty()) continue
            val remaining = maxWords - words
            if (remaining <= 0) break
            val piece = if (sentenceWords.size <= remaining) {
                sentence
            } else {
                sentenceWords.take(remaining).joinToString(" ") + "…"
            }
            if (result.isNotEmpty()) result.append(' ')
            result.append(piece)
            words += minOf(sentenceWords.size, remaining)
            if (words >= maxWords) break
        }
        return result.toString().trim()
    }

    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
}
