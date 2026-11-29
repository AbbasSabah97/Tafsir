package com.abbassabah.tafsir.domain.summary

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabariSummaryTest {
    @Test fun removesNarrationChainsAndTransmitterNames() {
        val source = "حدثنا فلان عن ابن عباس قال: معنى الآية هو إخلاص العبادة لله تعالى. " +
            "والمراد أن يخص الإنسان ربه بالدعاء والطاعة."
        val summary = TabariSummary.summarize(source)
        assertFalse(summary.contains("حدثنا"))
        assertFalse(summary.contains("ابن عباس"))
        assertTrue(summary.contains("إخلاص العبادة"))
        assertTrue(summary.contains("الدعاء والطاعة"))
    }

    @Test fun neverExceedsThreeHundredWords() {
        val source = (1..500).joinToString(" ") {
            "المعنى المقصود من هذه العبارة بيان الهداية والعمل الصالح."
        }
        val summary = TabariSummary.summarize(source)
        assertTrue(TabariSummary.wordCount(summary) <= 300)
    }

    @Test fun returnsEmptyWhenSourceContainsOnlyNarrationChain() {
        val source = "حدثنا فلان عن ابن عباس قال حدثنا راو آخر عن مجاهد."
        assertTrue(TabariSummary.summarize(source).isEmpty())
    }

    @Test fun blankInputProducesBlankSummary() {
        assertTrue(TabariSummary.summarize("   ").isEmpty())
    }
}
