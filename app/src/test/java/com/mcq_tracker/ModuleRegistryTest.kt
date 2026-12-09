package com.mcq_tracker

import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.ModulePresets
import com.mcq_tracker.domain.SettingsBackup
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The module registry: six switches, seven presets and their stored keys. */
class ModuleRegistryTest {
    @Test
    fun `a preset sets exactly the switches it names`() {
        val sat = ModulePresets.presetFlags("sat")!!
        assertTrue(ModulePresets.on(sat, "mcq"))
        assertFalse(ModulePresets.on(sat, "cards"))
        assertFalse(ModulePresets.on(sat, "calendar"))
        assertTrue(ModulePresets.on(sat, "assignments"))
        assertFalse(ModulePresets.on(sat, "ai"))
        assertFalse(ModulePresets.on(sat, "reference"))
        // Against everything off, exactly these two move.
        assertEquals(
            listOf("mcq", "assignments"),
            ModulePresets.changed(ModulePresets.presetFlags("off")!!, sat)
        )
    }

    @Test
    fun `every preset the registry lists can be applied`() {
        for (preset in ModulePresets.PRESETS) {
            assertEquals(preset.id, ModulePresets.presetFlags(preset.id)!!, ModulePresets.apply(preset))
        }
    }

    @Test
    fun `an unknown preset id changes nothing`() {
        assertNull(ModulePresets.presetFlags("missing"))
        val before = ModulePresets.Flags()
        assertEquals(before, ModulePresets.with(before, "missing", false))
        assertEquals(emptyList<String>(), ModulePresets.changed(before, ModulePresets.with(before, "unknown", true)))
        assertFalse(ModulePresets.on(before, "unknown"))
    }

    @Test
    fun `a stored value round-trips through fromStored`() {
        val flags = ModulePresets.with(ModulePresets.Flags(), "ai", true)
        val settings = AppSettings.fromStored(null, null, 0, 0, modules = flags)
        assertEquals(flags, settings.modules)
        assertTrue(ModulePresets.on(settings.modules, "ai"))
    }

    @Test
    fun `turning one module off keeps the other five`() {
        val before = ModulePresets.Flags()
        val after = ModulePresets.with(before, "calendar", false)
        assertEquals(listOf("calendar"), ModulePresets.changed(before, after))
        assertTrue(ModulePresets.on(after, "mcq"))
        assertTrue(ModulePresets.on(after, "cards"))
        assertTrue(ModulePresets.on(after, "reference"))
        assertFalse(ModulePresets.on(after, "calendar"))
    }

    @Test
    fun `the six stored keys are stable and read back`() {
        assertEquals(6, ModulePresets.IDS.size)
        assertEquals("module.cards", ModulePresets.storedKey("cards"))
        val flags = ModulePresets.Flags()
        assertEquals(6, ModulePresets.storedValues(flags).size)
        val read = ModulePresets.fromStored(mapOf("cards" to false, "ai" to true))
        assertFalse(ModulePresets.on(read, "cards"))
        assertTrue(ModulePresets.on(read, "ai"))
        // A switch the file does not name keeps the registry default.
        assertTrue(ModulePresets.on(read, "mcq"))
    }

    @Test
    fun `a settings backup keeps the module switches`() {
        val settings = AppSettings(modules = ModulePresets.presetFlags("language")!!)
        val text = SettingsBackup.export(settings, "2026-12-09")
        val parsed = SettingsBackup.parse(text)
        assertTrue(parsed.ok)
        assertEquals(settings.modules, parsed.settings!!.modules)
        // An older file with no modules object keeps the registry defaults.
        val older = JSONObject(text).apply { remove("modules") }.toString()
        val olderResult = SettingsBackup.parse(older)
        assertTrue(olderResult.ok)
        assertEquals(ModulePresets.Flags(), olderResult.settings!!.modules)
    }
}
