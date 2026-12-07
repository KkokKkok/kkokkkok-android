package com.kkokkkok.android.snscheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualCaptureNeedsTest {
    @Test
    fun asksForAddressOnlyWithoutExifOrManualLocation() {
        assertTrue(SnsPostPreview(id = "a", locationStatus = "unavailable").needsManualLocation)
        assertFalse(SnsPostPreview(id = "a", locationStatus = "available").needsManualLocation)
        assertFalse(SnsPostPreview(id = "a", locationStatus = "manual").needsManualLocation)
    }

    @Test
    fun asksForDateOnlyWhenNoCaptureDateIsKnown() {
        assertTrue(SnsPostPreview(id = "a", capturedAt = "").needsManualDate)
        // A date entered before comes back from the server as that day's midnight.
        assertFalse(SnsPostPreview(id = "a", capturedAt = "2026-10-05T00:00:00").needsManualDate)
        assertTrue(SnsPostPreview(id = "a", capturedAt = "not-a-date").needsManualDate)
    }

    @Test
    fun readsTheCaptureDayToPrefillTheDateField() {
        assertEquals(java.time.LocalDate.of(2026, 10, 5), SnsPostPreview(id = "a", capturedAt = "2026-10-05T14:22:11").capturedDate)
        assertNull(SnsPostPreview(id = "a", capturedAt = "").capturedDate)
    }
}
