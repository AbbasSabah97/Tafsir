package com.abbassabah.tafsir.domain.summary

/**
 * Conservative offline extractive digest of the bundled Tabari passage.
 * It preserves source order and nearby grammatical continuations; it does not
 * invent or paraphrase religious claims. This is not a scholarly verification engine.
 */
object TabariSummary {
    const val MAX_WORDS = 500
    private val sentenceSplit = Regex("(?<=[.!؟؛])\\s+|[\\r\\n]+")
    private val whitespace = Regex("\\s+")
    private val transmissionLead = Regex("^(?:و)?(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|نا|سمعت|سألت|روى|روي|رُوي)\\s+")
    private val chainMarker = Regex("(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|نبأنا|ثنا|سمعت|سألت|من رواية|(?:رُوي|روي|روى|يُروى)\\s+عن)")
    private val narratorAfterAn = Regex("""(?:^|[،؛: ]+)عن\s+(?:ابن|أبي|أبو|أم|عبد الله|عمر بن|علي بن|عثمان بن|أنس بن|جابر بن|عائشة|الحسن|قتادة|مجاهد|السدي|عكرمة|الضحاك|الشعبي)(?=\s|$|[،؛:])""")
    private val genericNarratorAfterAn = Regex("""(?:^|[،؛: ]+)عن\s+(?!(?:الله|الآية|الآيات|ذلك|هذا|هذه|معنى|تأويل|قوله|القول|القرآن|رسول الله|النبي|موسى|فرعون|إبراهيم|نوح|لوط|يوسف|يعقوب|داود|سليمان|آدم|عيسى|محمد|هارون|إسماعيل|إسحاق|يونس|أيوب|شعيب|صالح|هود|إلياس|اليسع|زكريا|يحيى|لقمان|طالوت|جالوت|قارون|قوم|أصحاب|الناس|المؤمنين|الكافرين)(?=\s|$|[،؛:]))[\u0621-\u064A]{2,}(?:\s+(?:(?:بن|ابن|أبي|أبو|عبد|بنت|أم)\s+)?[\u0621-\u064A]{2,}){0,3}""")
    // Conservative guard for narrator attributions embedded inside an otherwise explanatory sentence.\n    // If a likely personal attribution cannot be separated safely, discard that sentence.\n    private val embeddedNarratorAttribution = Regex("""(?:^|[،؛: ]+)(?:قال|وقال|ذكر|وذكر|روى|وروى|يقول|ويقول|عند|قول|من طريق|برواية|رواية)\\s+(?!(?:الله|تعالى|في|إن|أن|معنى|تأويل|ذلك|هذا|النبي|رسول الله|موسى|فرعون|إبراهيم|نوح|لوط|يوسف|يعقوب|داود|سليمان|آدم|عيسى|محمد|هارون|إسماعيل|إسحاق|يونس|أيوب|شعيب|صالح|هود|إلياس|اليسع|زكريا|يحيى|لقمان|طالوت|جالوت|قارون|قوم|أصحاب|الناس|المؤمنين|الكافرين)(?=\\s|$|[،؛:]))(?:(?:ابن|أبو|أبي|أم|عبد|بنت)\\s+)?[\\u0621-\\u064A]{2,}(?:\\s+(?:(?:بن|ابن|أبي|أبو|عبد|بنت|أم)\\s+)?[\\u0621-\\u064A]{2,}){0,3}""")\n    private val explanatoryTerms = listOf("يعني", "أي", "معناه", "والمراد", "والمقصود", "بيان", "يريد بقوله", "يدل على", "في قوله", "قوله تعالى", "المعنى", "معنى الآية", "تأويل قوله", "معنى ذلك", "فإن معنى", "بيان ذلك", "ذكر الله", "أمر الله", "نهى الله")
    // These openings normally continue the preceding explanation. Keep them only
    // when they are immediately adjacent to a selected explanatory sentence.
    private val continuationLead = Regex("""^(?:وهو|وهي|فإن|لأن|كما|وبذلك|وعليه|ومن هنا|وفي ذلك|إذ|حيث|كذلك|أيضا)(?:\s|$)""")

    fun summarize(source: String, maxWords: Int = MAX_WORDS): String {
        require(maxWords in 1..MAX_WORDS) { "Summary limit must be between 1 and 500 words." }
        val normalized = source
            .replace(Regex("""(?is)<div[^>]*class=["'][^"']*foot-notes[^"']*["'][^>]*>.*?</div>"""), " ")
            .replace(Regex("""(?is)<(script|style)[^>]*>.*?</\1>"""), " ")
            .replace(Regex("""(?i)<br\s*/?>|</p>|</div>|</li>"""), "\n")
            .replace(Regex("""<[^>]*>"""), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""(?m)^\s*[٠-٩0-9]+\s*[-–—].*$"""), " ")
            .replace(Regex("""[\t\u00A0 ]+"""), " ").trim()
        if (normalized.isBlank()) return ""

        val candidates = normalized.split(sentenceSplit)
            .mapNotNull(::cleanTransmission)
            .map(::normalizeSentence)
            .filter { it.length >= 24 }
            .distinctBy { it.replace(Regex("""[\p{Punct}،؛؟\s]"""), "") }
        if (candidates.isEmpty()) return ""

        val scored = candidates.mapIndexed { index, sentence ->
            val cues = explanatoryTerms.count(sentence::contains)
            ScoredSentence(index, sentence, cues * 3 + if (cues > 0) 2 else 0)
        }

        // Select explanatory sentences, then retain only immediately adjacent
        // connective sentences. This avoids disconnected fragments while
        // preventing unrelated paragraphs from being swept into the digest.
        val chosen = linkedSetOf<Int>()
        scored.filter { it.score > 0 }.forEach { chosen.add(it.index) }
        var changed: Boolean
        do {
            changed = false
            scored.forEach { item ->
                if (item.index in chosen || !continuationLead.containsMatchIn(item.text)) return@forEach
                if (item.index - 1 in chosen || item.index + 1 in chosen) {
                    chosen.add(item.index)
                    changed = true
                }
            }
        } while (changed)

        val output = StringBuilder()
        var count = 0
        for (item in scored.filter { it.index in chosen }.sortedBy { it.index }) {
            val words = wordCount(item.text)
            if (words == 0) continue
            // Stop at the first overflow rather than skipping a sentence and
            // joining later text across a gap, which would damage coherence.
            if (count + words > maxWords) break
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
                if (explanatoryTerms.none(text::contains)) return null
            } else {
                return null
            }
        }

        if (narratorAfterAn.containsMatchIn(text) || genericNarratorAfterAn.containsMatchIn(text)) return null\n        if (embeddedNarratorAttribution.containsMatchIn(text)) return null
        text = Regex("^(?:و)?قال\\s+(?:أبو جعفر|ابن جرير)\\s*[:：،]\\s*").replace(text, "")
        val namedNarrator = Regex("""^(?:و)?(?:قال|ذكر|روي|رُوي|روى)\s+(?!(?:الله|تعالى|في|إن|أن|معنى|تأويل|ذلك|هذا)(?=\s|$|[،؛:]))(?:(?:ابن|أبو|أبي|أم|عبد)\s+)?[\u0621-\u064A]{2,}(?:\s+[\u0621-\u064A]{2,}){0,3}\s*[:：،]""")
        if (namedNarrator.containsMatchIn(text)) return null
        return text.takeIf { it.isNotBlank() }
    }

    private fun normalizeSentence(value: String): String =
        value.trim().trim(' ', '،', ';', '؛', ':', '-').replace(whitespace, " ")

    fun wordCount(text: String): Int =
        text.trim().split(whitespace).count { it.isNotBlank() }
}

    @Test fun removesNarratorNameFromSameSentenceAsAnExplanation() {
        val source = "ورد في الخبر عن زيد بن ثابت: والمقصود بيان معنى الآية على وجهها. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("زيد بن ثابت"))
        assertFalse(summary.contains("ورد في الخبر"))
        assertTrue(summary.contains("رحمة الله"))
    }
