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

    @Test fun blankInputProducesBlankSummary() {
        assertEquals("", TabariSummary.summarize("   "))
    }
}
