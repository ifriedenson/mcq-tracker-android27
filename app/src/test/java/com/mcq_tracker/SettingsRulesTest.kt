package com.mcq_tracker

import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.SettingsRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsRulesTest {
    @Test
    fun intervalsKeepOnlyPositiveNumbersAndRejectAnEmptyField() {
        assertEquals(listOf(1, 3, 7), SettingsRules.parseIntervals("1, 3, 7"))
        assertEquals(listOf(2, 5), SettingsRules.parseIntervals("2, x, 5, 0, -1"))
        assertNull(SettingsRules.parseIntervals(""))
        assertNull(SettingsRules.parseIntervals("0, -3"))
    }

    @Test
    fun confidenceLabelsNeedExactlyThree() {
        assertEquals(listOf("Low", "Mid", "High"), SettingsRules.parseLabels("Low, Mid, High"))
        assertNull(SettingsRules.parseLabels("Low, Mid"))
        assertNull(SettingsRules.parseLabels("Low, Mid, High, Extra"))
        assertNull(SettingsRules.parseLabels(""))
    }

    @Test
    fun dailyCapIsClampedToThePluginRange() {
        assertEquals(0, SettingsRules.parseCap("0"))
        assertEquals(120, SettingsRules.parseCap("120"))
        assertEquals(500, SettingsRules.parseCap("999"))
        assertEquals(0, SettingsRules.parseCap("-4"))
        assertEquals(0, SettingsRules.parseCap("nonsense"))
    }

    @Test
    fun targetSecondsIsWholeAndBounded() {
        assertEquals(90, SettingsRules.parseTarget("90"))
        assertEquals(0, SettingsRules.parseTarget(""))
        assertEquals(3600, SettingsRules.parseTarget("7200"))
    }

    @Test
    fun dailyStudyGoalIsClampedAndDefaultsToAnHour() {
        assertEquals(5, SettingsRules.parseGoal("1"))
        assertEquals(480, SettingsRules.parseGoal("999"))
        assertEquals(60, SettingsRules.parseGoal(""))
        assertEquals(90, SettingsRules.parseGoal("90"))
    }

    @Test
    fun storedValuesFallBackPerField() {
        val settings = AppSettings.fromStored("2,4", "A, B, C", 700, -5)
        assertEquals(listOf(2, 4), settings.intervals)
        assertEquals(listOf("A", "B", "C"), settings.confidenceLabels)
        assertEquals(500, settings.dailyCap)
        assertEquals(0, settings.targetSeconds)
        assertEquals(60, settings.dailyGoalMinutes)
        assertEquals("", settings.lastCourse)

        val broken = AppSettings.fromStored(null, "only one", 3, 30)
        assertEquals(AppSettings.DEFAULT_INTERVALS, broken.intervals)
        assertEquals(AppSettings.DEFAULT_LABELS, broken.confidenceLabels)
        assertEquals(3, broken.dailyCap)
        assertEquals(30, broken.targetSeconds)
    }
}
