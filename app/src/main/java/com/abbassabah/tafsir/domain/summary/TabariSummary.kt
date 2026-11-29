package com.abbassabah.tafsir.domain.summary

/**
 * Conservative offline extractive digest of the bundled Tabari passage.
 *
 * This is deliberately not described as an AI paraphrase: it selects source
 * sentences, removes recognizable transmission scaffolding, and preserves
 * source order. It never introduces a claim that is absent from the source.
 */
object TabariSummary {
    const val MAX_WORDS = 500

    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val whitespace = Regex("\\s+")
    private val transmissionLead = Regex(
        "^(?:و)?(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|نا|سمعت|سألت|روى|روي|رُوي)\\s+"
    )
    private val narratorAttribution = Regex(
        "^(?:و)?(?:قال|وقال)\\s+(?:أبو جعفر|ابن جرير|ابن عباس|ابن مسعود|ابن عمر|أبو هريرة|أم سلمة|علي بن أبي طالب|مجاهد|قتادة|عكرمة|الحسن البصري|السدي|الضحاك|الشعبي)\\s*[:：،]\\s*"
    )
    private val chainMarker = Regex(
        "(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|سمعت|سألت|من رواية|(?:رُوي|روي|روى|يُروى)\\s+عن)\\s*"
    )
    // Catch unfamiliar narrator names after the isnad preposition, not only
    // the small set of famous transmitters. Common non-person objects are
    // excluded so explanatory phrases such as "عن معنى الآية" survive.
    private val genericNarratorAfterAn = Regex(
        "(?:^|[،؛: ]+)عن\\s+(?!(?:الله|الآية|الآيات|ذلك|هذا|هذه|معنى|تأويل|قوله|القول|القرآن|رسول الله|النبي|موسى|فرعون|إبراهيم|نوح|لوط|يوسف|يعقوب|داود|سليمان|آدم|عيسى|محمد|هارون|إسماعيل|إسحاق|يونس|أيوب|شعيب|صالح|هود|إلياس|اليسع|زكريا|يحيى|لقمان|طالوت|جالوت|قارون|قوم|أصحاب|الناس|المؤمنين|الكافرين)\\b)" +
            "[\\u0621-\\u064A]{2,}(?:\\s+(?:(?:بن|ابن|أبي|أبو|عبد|بنت|أم)\\s+)?[\\u0621-\\u064A]{2,}){0,3}"
    )
    private val narratorAfterAn = Regex(
        "(?:^|[،؛: ]+)عن\\s+(?:ابن|أبي|أبو|أم|عبد الله|عمر بن|علي بن|عثمان بن|أنس بن|جابر بن|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)\\b"
    )
    private val explanatoryTerms = listOf(
        "يعني", "أي", "معناه", "والمراد", "والمقصود", "بيان", "خبر", "يريد بقوله", "يدل على",
        "في قوله", "قوله تعالى", "المعنى", "تأويل قوله", "معنى ذلك",
        "فإن معنى", "بيان ذلك", "ذكر الله", "أمر الله", "نهى الله"
    )

    fun summarize(source: String, maxWords: Int = MAX_WORDS): String {
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 500 words." }
        val normalized = source
            // Footnotes contain editor/narrator names and bibliographic notes,
            // not the direct explanation intended for this in-app digest.
            .replace(Regex("(?is)<div[^>]*class=[\\\"'][^\\\"']*foot-notes[^\\\"']*[\\\"'][^>]*>.*?</div>"), " ")
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\\n")
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?m)^\\s*[٠-٩0-9]+\\s*[-–—].*$"), " ")
            .replace(Regex("[\\t\\u00A0 ]+"), " ")
            .trim()
        if (normalized.isBlank()) return ""

        val candidates = normalized.split(sentenceSplit)
            .mapNotNull(::cleanTransmission)
            .map(::normalizeSentence)
            .filter { it.length >= 24 }
            .distinctBy { it.replace(Regex("[\\p{Punct}،؛؟\\s]"), "") }
        if (candidates.isEmpty()) return ""

        // Select meaningful explanatory sentences, then restore source order.
        // Unlike the previous implementation, the score now actually affects
        // selection instead of being converted to a Set and ignored.
        val scored = candidates.mapIndexed { index, sentence ->
            val explanationScore = explanatoryTerms.count(sentence::contains)
            val hasInterpretiveCue = explanationScore > 0
            val score = explanationScore * 3 +
                (if (hasInterpretiveCue) 2 else 0) +
                (if (index == 0) 1 else 0)
            ScoredSentence(index, sentence, score)
        }
        val target = minOf(maxWords, 500)
        val selected = linkedSetOf<Int>()
        // Keep a source-opening sentence as context only when it is not an
        // attribution and it has some explanatory value.
        scored.firstOrNull { it.index == 0 && it.score > 0 }?.let { selected.add(it.index) }
        scored.sortedWith(compareByDescending<ScoredSentence> { it.score }.thenBy { it.index })
            .forEach { candidate ->
                if (candidate.score > 0) selected.add(candidate.index)
            }

        val output = StringBuilder()
        var count = 0
        for (candidate in scored.filter { it.index in selected }.sortedBy { it.index }) {
            val words = wordCount(candidate.text)
            if (words == 0 || count + words > target) continue
            if (output.isNotEmpty()) output.append(" ")
            output.append(candidate.text)
            count += words
        }
        return output.toString().trim()
    }

    private data class ScoredSentence(val index: Int, val text: String, val score: Int)

    /**
     * Remove explicit isnad material. A sentence containing a transmission
     * marker is discarded in full so a narrator's quotation is never presented
     * as the exegete's own conclusion.
     */
    private fun cleanTransmission(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null

        // Never keep a sentence that contains an isnad/transmission marker.
        // Keeping text after the last "قال" can accidentally retain a narrator's
        // quoted report and make it look like the exegete's own conclusion.
        if (transmissionLead.containsMatchIn(text) || chainMarker.containsMatchIn(text) ||
            narratorAfterAn.containsMatchIn(text) || genericNarratorAfterAn.containsMatchIn(text)) return null

        // Strip the exegete's own recurring attribution label, then discard
        // other named-speaker attributions. Names in the body (prophets,
        // historical subjects) remain untouched.
        text = narratorAttribution.replace(text, "")
        val genericNamedAttribution = Regex(
            "^(?:و)?(?:قال|ذكر|روي|رُوي|روى)\\s+(?!(?:الله|تعالى|في|إن|أن|معنى|تأويل|ذلك|هذا)\\b)" +
                "(?:(?:ابن|أبو|أبي|أم|عبد)\\s+)?[\\u0621-\\u064A]{2,}" +
                "(?:\\s+[\\u0621-\\u064A]{2,}){0,3}\\s*[:：،]"
        )
        if (genericNamedAttribution.containsMatchIn(text)) return null
        if (text.isBlank()) return null
        return text
    }

    private fun normalizeSentence(value: String): String =
        value.trim().trim(' ', '،', ';', '؛', ':', '-').replace(whitespace, " ")

    fun wordCount(text: String): Int =
        text.trim().split(whitespace).count { it.isNotBlank() }
}
