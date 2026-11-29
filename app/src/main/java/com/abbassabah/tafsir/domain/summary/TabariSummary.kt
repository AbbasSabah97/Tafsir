package com.abbassabah.tafsir.domain.summary

/**
 * Offline, extractive summary for Tabari passages.
 *
 * The summarizer does not generate or paraphrase religious content. It removes
 * explicit transmission chains, ranks explanatory sentences, preserves source
 * order, and enforces a strict 500-word ceiling.
 */
object TabariSummary {
    const val MAX_WORDS = 500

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
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 500 words." }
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

        // Prefer explanatory sentences, but preserve their original order.
        // This keeps the result readable instead of presenting a ranked keyword list.
        val rankedIndexes = candidates.withIndex()
            .sortedWith(compareByDescending<IndexedValue<String>> { indexed ->
                explanatoryTerms.count { term -> indexed.value.contains(term) }
            }.thenBy { it.index })
            .map { it.index }
            .toSet()

        val selected = candidates.filterIndexed { index, _ -> index in rankedIndexes }
        val output = StringBuilder()
        var count = 0
        for (sentence in selected) {
            val words = wordCount(sentence)
            if (words == 0 || count + words > maxWords) continue
            if (output.isNotEmpty()) output.append(" ")
            output.append(sentence)
            count += words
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
