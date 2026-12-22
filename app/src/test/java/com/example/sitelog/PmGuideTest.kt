package com.example.sitelog

import com.example.sitelog.data.PmGuide
import org.junit.Assert.*
import org.junit.Test

class PmGuideTest {
    private val all = PmGuide.INTRO + PmGuide.topics.joinToString(" ") { "${it.title} ${it.idea} ${it.inApp} ${it.tip}" }

    @Test fun hasTenBasicsAndThreeTools() {
        assertEquals(13, PmGuide.topics.size)
        PmGuide.topics.forEach { assertTrue(it.title.isNotBlank() && it.idea.isNotBlank() && it.inApp.isNotBlank() && it.tip.isNotBlank()) }
        assertEquals(13, PmGuide.topics.map { it.title }.toSet().size)
    }

    /** Registered names of professional bodies and their certifications must not appear in the app text. */
    @Test fun usesNoTrademarkedNames() {
        listOf("PMI", "PMP", "PMBOK", "Project Management Institute", "Body of Knowledge", "CAPM").forEach {
            assertFalse("guide text mentions $it", Regex("\\b${Regex.escape(it)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(all))
        }
    }
}
