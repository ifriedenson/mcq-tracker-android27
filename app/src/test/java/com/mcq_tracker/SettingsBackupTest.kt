package com.mcq_tracker

import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupTest {
    private val custom = AppSettings(
        intervals = listOf(2, 5, 9),
        confidenceLabels = listOf("Low", "Mid", "High"),
        dailyCap = 120,
        targetSeconds = 90,
        dailyGoalMinutes = 45,
        lastCourse = "Biology",
        reminder = Reminder.Model(
            enabled = true,
            osNotifications = true,
            hour = 7,
            lastShown = "2026-12-01",
            dismissed = "2026-12-02"
        )
    )

    @Test
    fun exportThenParseKeepsEverySetting() {
        val text = SettingsBackup.export(custom, "2026-12-09")
        val result = SettingsBackup.parse(text)

        assertTrue(result.ok)
        assertNotNull(result.settings)
        assertEquals(custom, result.settings)
        assertEquals("2026-12-09", result.payload?.exportedAt)
        assertEquals(SettingsBackup.APP, result.payload?.app)
        assertEquals(SettingsBackup.SCHEMA, result.payload?.schema)
    }

    @Test
    fun aMinimalFileFallsBackToTheDefaults() {
        val result = SettingsBackup.parse("""{"app":"${SettingsBackup.APP}","schema":1}""")

        assertTrue(result.ok)
        assertEquals(AppSettings(), result.settings)
    }

    @Test
    fun aFileFromAnotherAppIsRefused() {
        val result = SettingsBackup.parse("""{"app":"obsidian-mcq","schema":1}""")

        assertFalse(result.ok)
        assertEquals("That file was not written by MCQ Tracker.", result.message)
    }

    @Test
    fun aNewerSchemaIsRefused() {
        val result = SettingsBackup.parse("""{"app":"${SettingsBackup.APP}","schema":99}""")

        assertFalse(result.ok)
        assertTrue(result.message.contains("newer app version"))
    }

    @Test
    fun junkTextAndAnEmptyFileAreRefused() {
        assertFalse(SettingsBackup.parse("not json at all").ok)
        assertFalse(SettingsBackup.parse("").ok)
        assertFalse(SettingsBackup.parse("[1,2,3]").ok)
    }

    @Test
    fun handEditedValuesAreClampedAndBadLabelsFallBack() {
        val result = SettingsBackup.parse(
            """{"app":"${SettingsBackup.APP}","schema":1,"dailyCap":999,"targetSeconds":7200,"confidenceLabels":["Low","Mid"]}"""
        )

        assertTrue(result.ok)
        assertEquals(500, result.settings?.dailyCap)
        assertEquals(3600, result.settings?.targetSeconds)
        assertEquals(AppSettings.DEFAULT_LABELS, result.settings?.labels)
    }

    @Test
    fun theBackupFileNameIsDatedAndSafe() {
        assertEquals("mcq-settings-2026-12-09.json", SettingsBackup.fileName("2026-12-09"))
        assertTrue(SettingsBackup.fileName("not a date").startsWith("mcq-settings-"))
    }
}
