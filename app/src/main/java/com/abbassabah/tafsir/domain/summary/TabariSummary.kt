package com.abbassabah.tafsir.domain.summary

/**
 * Conservative offline extractive digest of the bundled Tabari passage.
 * Selects source sentences; it does not invent or paraphrase religious claims.
 */
object TabariSummary {
    const val MAX_WORDS = 500
    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val whitespace = Regex("\\s+")
    private val transmissionLead = Regex("^(?:و)?(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|نا|سمعت|سألت|روى|روي|رُوي)\\s+")
    private val chainMarker = Regex("(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|سمعت|سألت|من رواية|(?:رُوي|روي|روى|يُروى)\\s+عن)")
    private val narratorAfterAn = Regex("(?:^|[،؛: ]+)عن\\s+(?:ابن|أبي|أبو|أم|عبد الله|عمر بن|علي بن|عثمان بن|أنس بن|جابر بن|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)\\b")
    private val genericNarratorAfterAn = Regex("(?:^|[،؛: ]+)عن\\s+(?!(?:الله|الآية|الآيات|ذلك|هذا|هذه|معنى|تأويل|قوله|القول|القرآن|رسول الله|النبي|موسى|فرعون|إبراهيم|نوح|لوط|يوسف|يعقوب|داود|سليمان|آدم|عيسى|محمد|هارون|إسماعيل|إسحاق|يونس|أيوب|شعيب|صالح|هود|إلياس|اليسع|زكريا|يحيى|لقمان|طالوت|جالوت|قارون|قوم|أصحاب|الناس|المؤمنين|الكافرين)\\b)[\\u0621-\\u064A]{2,}(?:\\s+(?:(?:بن|ابن|أبي|أبو|عبد|بنت|أم)\\s+)?[\\u0621-\\u064A]{2,}){0,3}")
    private val explanatoryTerms = listOf("يعني", "أي", "معناه", "والمراد", "والمقصود", "بيان", "خبر", "يريد بقوله", "يدل على", "في قوله", "قوله تعالى", "المعنى", "معنى الآية", "تأويل قوله", "معنى ذلك", "فإن معنى", "بيان ذلك", "ذكر الله", "أمر الله", "نهى الله")

    fun summarize(source: String, maxWords: Int = MAX_WORDS): String {
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 500 words." }
        val normalized = source
            .replace(Regex("(?is)<div[^>]*class=[\\\"'][^\\\"']*foot-notes[^\\\"']*[\\\"'][^>]*>.*?</div>"), " ")
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\\n")
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?m)^\\s*[٠-٩0-9]+\\s*[-–—].*$"), " ")
            .replace(Regex("[\\t\\u00A0 ]+"), " ").trim()
        if (normalized.isBlank()) return ""

        val candidates = normalized.split(sentenceSplit)
            .mapNotNull(::cleanTransmission)
            .map(::normalizeSentence)
            .filter { it.length >= 24 }
            .distinctBy { it.replace(Regex("[\\p{Punct}،؛؟\\s]"), "") }
        if (candidates.isEmpty()) return ""

        val scored = candidates.mapIndexed { index, sentence ->
            val cues = explanatoryTerms.count(sentence::contains)
            ScoredSentence(index, sentence, cues * 3 + if (cues > 0) 2 else 0)
        }
        val selected = scored.filter { it.score > 0 }.sortedWith(
            compareByDescending<ScoredSentence> { it.score }.thenBy { it.index }
        )
        val chosen = linkedSetOf<Int>()
        selected.forEach { chosen.add(it.index) }
        val output = StringBuilder()
        var count = 0
        for (item in scored.filter { it.index in chosen }.sortedBy { it.index }) {
            val words = wordCount(item.text)
            if (words == 0 || count + words > maxWords) continue
            if (output.isNotEmpty()) output.append(" ")
            output.append(item.text)
            count += words
        }
        return output.toString().trim()
    }

    private data class ScoredSentence(val index: Int, val text: String, val score: Int)

    /**
     * Remove transmission chains without losing the explanatory matn after
     * the chain's final "قال:". Narrator names and the chain itself are omitted.
     * A bare chain without a clear report boundary is discarded conservatively.
     */
    private fun cleanTransmission(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null

        if (transmissionLead.containsMatchIn(text) || chainMarker.containsMatchIn(text)) {
            val reportBoundary = Regex("(?:قال|وقال)\\s*[:：،]").findAll(text).lastOrNull()
            if (reportBoundary != null) {
                text = text.substring(reportBoundary.range.last + 1).trim()
                // Keep the post-chain text only when it is clearly an
                // explanatory statement, not an unqualified quoted report.
                if (explanatoryTerms.none(text::contains)) return null
            } else {
                return null
            }
        }

        // Known and unfamiliar narrator chains introduced by "عن" are removed,
        // while clear narrative subjects (e.g. prophets) remain.
        if (narratorAfterAn.containsMatchIn(text) || genericNarratorAfterAn.containsMatchIn(text)) return null

        // Do not retain a narrator's standalone attribution as if it were the
        // exegete's own voice. "قال أبو جعفر: ..." is an editorial label, not
        // a transmission chain; remove the label but keep its explanation.
        text = Regex("^(?:و)?قال\\s+(?:أبو جعفر|ابن جرير)\\s*[:：،]\\s*").replace(text, "")
        val namedNarrator = Regex("^(?:و)?(?:قال|ذكر|روي|رُوي|روى)\\s+(?!(?:الله|تعالى|في|إن|أن|معنى|تأويل|ذلك|هذا)\\b)(?:(?:ابن|أبو|أبي|أم|عبد)\\s+)?[\\u0621-\\u064A]{2,}(?:\\s+[\\u0621-\\u064A]{2,}){0,3}\\s*[:：،]")
        if (namedNarrator.containsMatchIn(text)) return null
        return text.takeIf { it.isNotBlank() }
    }

    private fun normalizeSentence(value: String): String =
        value.trim().trim(' ', '،', ';', '؛', ':', '-').replace(whitespace, " ")

    fun wordCount(text: String): Int =
        text.trim().split(whitespace).count { it.isNotBlank() }
}
