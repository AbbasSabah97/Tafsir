package com.abbassabah.tafsir.domain.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabariSummaryTest {
    @Test fun removesNarrationChainButKeepsExplanationAfterQala() {
        val source = "حدثنا فلان عن ابن عباس قال: معنى الآية هو إخلاص العبادة لله تعالى. " +
            "والمراد أن يخص الإنسان ربه بالدعاء والطاعة."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("حدثنا"))
        assertFalse(summary.contains("ابن عباس"))
        assertTrue(summary.contains("إخلاص العبادة"))
        assertTrue(summary.contains("الدعاء والطاعة"))
    }

    @Test fun removesNamedAuthorAttributionAndNarratorChain() {
        val source = "قال أبو جعفر: حدثني فلان عن مجاهد في معنى الآية. " +
            "يعني بذلك توحيد الله وإفراده بالعبادة."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("أبو جعفر"))
        assertFalse(summary.contains("مجاهد"))
        assertFalse(summary.contains("حدثني"))
        assertTrue(summary.contains("توحيد الله"))
    }

    @Test fun keepsProphetNamesWhenTheyArePartOfTheInterpretation() {
        val source = "يعني بذلك خبر موسى عليه السلام مع فرعون. " +
            "والمقصود بيان ما جرى بين إبراهيم وقومه."
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("موسى"))
        assertTrue(summary.contains("إبراهيم"))
    }

    @Test fun prefersExplanatorySentencesAndPreservesTheirSourceOrder() {
        val source = "يعني بذلك إخلاص العبادة لله وحده. " +
            "وهذا كلام تمهيدي طويل لا يشرح المقصود مباشرة ولا يبين المراد من الآية. " +
            "والمراد أن يخص الإنسان ربه بالدعاء والطاعة."
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("إخلاص العبادة"))
        assertTrue(summary.contains("الدعاء والطاعة"))
        assertTrue(summary.indexOf("إخلاص العبادة") < summary.indexOf("الدعاء والطاعة"))
        assertFalse(summary.contains("كلام تمهيدي"))
    }

    @Test fun includesGrammaticalContinuationBesideMeaningSentence() {
        val source = "يعني بذلك إخلاص العبادة لله وحده. " +
            "وهو صرف الدعاء والطاعة لله تعالى دون سواه. " +
            "ثم ينتقل النص إلى خبر تاريخي لا يتصل بالشرح."
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("إخلاص العبادة"))
        assertTrue(summary.contains("صرف الدعاء والطاعة"))
        assertFalse(summary.contains("خبر تاريخي"))
    }

    @Test fun neverExceedsFiveHundredWords() {
        val source = (1..900).joinToString(" ") { index ->
            "يعني بيان المعنى المقصود من الآية رقم $index الكريمة."
        }
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.isNotBlank())
        assertTrue(TabariSummary.wordCount(summary) <= 500)
    }

    @Test fun customLimitIsRespectedAndCannotExceedFiveHundred() {
        val source = (1..40).joinToString(" ") { "يعني بيان المعنى المقصود من الآية الكريمة." }
        val summary = TabariSummary.summarize(source, 25)
        assertTrue(TabariSummary.wordCount(summary) <= 25)
        try {
            TabariSummary.summarize(source, 501)
            throw AssertionError("Expected max word validation")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun returnsEmptyWhenSourceContainsOnlyNarrationChain() {
        val source = "حدثنا فلان عن ابن عباس قال حدثنا راو آخر عن مجاهد."
        assertTrue(TabariSummary.summarize(source).isEmpty())
    }

    @Test fun dropsEntireNarrationSentenceInsteadOfKeepingQuotedReport() {
        val source = "حدثنا راو مجهول عن شيخ آخر قال: هذا الخبر منقول بسنده. " +
            "يعني أن المقصود بالآية إخلاص العبادة لله وحده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("راو مجهول"))
        assertFalse(summary.contains("هذا الخبر منقول"))
        assertTrue(summary.contains("إخلاص العبادة"))
    }

    @Test fun dropsUnknownNamedNarratorAttributionAtSentenceStart() {
        val source = "قال زيد بن أسلم: المراد بهذا اللفظ معنى منقول. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("زيد بن أسلم"))
        assertFalse(summary.contains("معنى منقول"))
        assertTrue(summary.contains("رحمة الله"))
    }

    @Test fun removesUnfamiliarNarratorNamesAfterAn() {
        val source = "ورد في الخبر عن زيد بن ثابت عن رجل من أهل المدينة. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("زيد بن ثابت"))
        assertFalse(summary.contains("رجل من أهل المدينة"))
        assertTrue(summary.contains("رحمة الله"))
    }


    @Test fun removesNarratorNameFromSameSentenceAsAnExplanation() {
        val source = "ورد في الخبر عن زيد بن ثابت: والمقصود بيان معنى الآية على وجهها. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("زيد بن ثابت"))
        assertFalse(summary.contains("ورد في الخبر"))
        assertTrue(summary.contains("رحمة الله"))
    }

    @Test fun keepsExplanatoryPhraseAfterAnWhenItIsNotAnIsnad() {
        val source = "والمراد عن معنى الآية بيان التوحيد وإخلاص العبادة لله تعالى."
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("معنى الآية"))
        assertTrue(summary.contains("التوحيد"))
    }

    @Test fun removesEditorialFootnotesFromHtml() {
        val source = "<p>يعني بذلك توحيد الله وإفراده بالعبادة.</p>" +
            "<div class='foot-notes'>قال المحقق: راجع الجزء الأول، صفحة 20.</div>"
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("توحيد الله"))
        assertFalse(summary.contains("المحقق"))
        assertFalse(summary.contains("صفحة 20"))
    }

    @Test fun keepsProphetAndNarrativeSubjectsAfterAn() {
        val source = "يعني خبراً عن موسى عليه السلام مع فرعون وما جرى بينهما. " +
            "والمقصود بيان ما جرى بين إبراهيم وقومه."
        val summary = TabariSummary.summarize(source)
        assertTrue(summary.contains("موسى"))
        assertTrue(summary.contains("فرعون"))
        assertTrue(summary.contains("إبراهيم"))
    }

    @Test fun removesNarrationIntroducedByRawaa() {
        val source = "روى زيد بن ثابت: هذا خبر منقول لا يشرح معنى الآية. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("زيد بن ثابت"))
        assertFalse(summary.contains("خبر منقول"))
        assertTrue(summary.contains("رحمة الله"))
    }

    @Test fun dropsNarratorAttributionEmbeddedAfterExplanatoryLead() {
        val source = "والمعنى الذي ذكره ابن عباس في هذه الآية هو إخلاص العبادة لله تعالى. " +
            "والمقصود بيان رحمة الله بعباده."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("ابن عباس"))
        assertFalse(summary.contains("ذكره"))
        assertTrue(summary.contains("رحمة الله"))
    }

    @Test fun dropsNarratorAttributionIntroducedByQawlOrTareeq() {
        val source = "وهذا قول قتادة في تأويل الآية ومعناها. " +
            "ومن طريق زيد بن أسلم ورد خبر لا يشرح المراد. " +
            "والمقصود بيان التوحيد وإخلاص العبادة لله."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("قتادة"))
        assertFalse(summary.contains("زيد بن أسلم"))
        assertFalse(summary.contains("من طريق"))
        assertTrue(summary.contains("التوحيد"))
    }

    @Test fun blankInputProducesBlankSummary() {
        assertEquals("", TabariSummary.summarize("   "))
    }
}
