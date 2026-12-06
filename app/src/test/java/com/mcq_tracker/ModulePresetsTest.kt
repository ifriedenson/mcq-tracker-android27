package com.mcq_tracker

import com.mcq_tracker.domain.ModulePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulePresetsTest {
    @Test
    fun `all seven presets keep the plugin order and labels`() {
        assertEquals(
            listOf("ap", "sat", "university", "language", "stem", "flashcards", "off"),
            ModulePresets.PRESETS.map { it.id }
        )
        assertEquals(
            listOf(
                "AP courses",
                "SAT prep",
                "University courses",
                "Language learning",
                "STEM problem sets",
                "Just flashcards",
                "Everything off"
            ),
            ModulePresets.PRESETS.map { it.label }
        )
        assertEquals(6, ModulePresets.MODULES.size)
        assertEquals("MCQ Tracker", ModulePresets.MODULES.first().label)
    }

    @Test
    fun `AP and SAT carry the plugin module flags`() {
        val ap = ModulePresets.byId("ap")!!
        assertEquals(
            ModulePresets.Flags(mcq = true, cards = true, calendar = true, assignments = true, ai = false, reference = true),
            ap.modules
        )
        val sat = ModulePresets.byId("sat")!!
        assertEquals(
            ModulePresets.Flags(mcq = true, cards = false, calendar = false, assignments = true, ai = false, reference = false),
            sat.modules
        )
        assertTrue(ap.description.startsWith("Questions, cards, the exam calendar"))
    }

    @Test
    fun `language, flashcards and everything off keep their exact switches`() {
        val language = ModulePresets.byId("language")!!
        assertTrue(language.modules.mcq)
        assertTrue(language.modules.cards)
        assertFalse(language.modules.calendar)
        assertFalse(language.modules.assignments)

        val cards = ModulePresets.byId("flashcards")!!
        assertFalse(cards.modules.mcq)
        assertTrue(cards.modules.cards)
        assertFalse(cards.modules.reference)
        assertEquals("Flashcards only. Questions, calendar, AI and Reference stay off.", cards.description)

        val off = ModulePresets.byId("off")!!
        assertEquals(ModulePresets.Flags(false, false, false, false, false, false), off.modules)
    }

    @Test
    fun `apply adds the plugin adaptive switches without changing module flags`() {
        val ap = ModulePresets.apply(ModulePresets.byId("ap")!!)
        assertTrue(ap.quickAdaptive)
        assertTrue(ap.cardsAdaptiveFrequency)
        assertTrue(ap.cards)
        assertTrue(ap.reference)

        val sat = ModulePresets.apply(ModulePresets.byId("sat")!!)
        assertTrue(sat.quickAdaptive)
        assertFalse(sat.cardsAdaptiveFrequency)
        assertFalse(sat.cards)

        val language = ModulePresets.apply(ModulePresets.byId("language")!!)
        assertFalse(language.quickAdaptive)
        assertTrue(language.cardsAdaptiveFrequency)

        val off = ModulePresets.apply(ModulePresets.byId("off")!!)
        assertFalse(off.quickAdaptive)
        assertFalse(off.cardsAdaptiveFrequency)
        assertNull(ModulePresets.byId("missing"))
    }
}
