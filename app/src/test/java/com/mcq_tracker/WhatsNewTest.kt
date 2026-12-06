package com.mcq_tracker

import com.mcq_tracker.domain.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    @Test
    fun `the latest release is this version and every entry has readable bullets`() {
        val latest = WhatsNew.latest()!!
        assertEquals("0.41.0", latest.version)
        assertTrue(latest.bullets.isNotEmpty())
        assertTrue(WhatsNew.RELEASES.all { it.bullets.isNotEmpty() && it.title.isNotBlank() && it.date.isNotBlank() })
    }

    @Test
    fun `versions are compared without a leading v`() {
        assertEquals("1.2.3", WhatsNew.cleanVersion(" v1.2.3 "))
        assertEquals("0.13.0", WhatsNew.cleanVersion("V0.13.0"))
        assertEquals("0.24.0", WhatsNew.releaseFor("v0.24.0")?.version)
        assertNull(WhatsNew.releaseFor("9.9.9"))
    }

    @Test
    fun `a first install does not show release notes`() {
        assertFalse(WhatsNew.shouldShow("", "0.24.0", loading = false))
    }

    @Test
    fun `an update shows once and the same version never shows again`() {
        assertTrue(WhatsNew.shouldShow("0.19.0", "0.24.0", loading = false))
        assertTrue(WhatsNew.shouldShow("v0.19.0", "v0.24.0", loading = false))
        assertFalse(WhatsNew.shouldShow("0.24.0", "0.24.0", loading = false))
        assertFalse(WhatsNew.shouldShow("0.19.0", "0.24.0", loading = true))
    }

    @Test
    fun `an unknown version has no page and marking it seen stores the clean version`() {
        assertFalse(WhatsNew.shouldShow("0.18.0", "9.9.9", loading = false))
        assertEquals(WhatsNew.State("0.24.0", "now"), WhatsNew.markSeen("v0.24.0", "now"))
        assertEquals(WhatsNew.State(), WhatsNew.markSeen("", "now"))
    }
}
