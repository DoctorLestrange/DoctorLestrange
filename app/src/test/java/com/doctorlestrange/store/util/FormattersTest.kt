package com.doctorlestrange.store.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    @Test
    fun formatDateShortParsesBothIsoFormatsAndCachesResult() {
        val sec = Formatters.formatDateShort("2025-07-04T12:30:00Z")
        val ms = Formatters.formatDateShort("2025-07-04T12:30:00.456Z")
        assertTrue(sec.contains("2025"))
        assertEquals(sec, ms)
        // Second call exercises memoized cache path
        assertEquals(sec, Formatters.formatDateShort("2025-07-04T12:30:00Z"))
        assertEquals("", Formatters.formatDateShort("not-a-date"))
        assertEquals("", Formatters.formatDateShort(null))
        assertEquals(sec, Formatters.formatDateShort("2025-07-04T12:30:00+00:00"))
    }

    @Test
    fun formatRelativeTimeHandlesInvalidAndValidDates() {
        assertEquals("—", Formatters.formatRelativeTime(null))
        assertEquals("—", Formatters.formatRelativeTime(""))
        assertEquals("—", Formatters.formatRelativeTime("invalid"))
        assertEquals("Never", Formatters.formatRelativeMillis(0L))
        assertEquals("Just now", Formatters.formatRelativeMillis(System.currentTimeMillis() + 120_000L))
    }

    @Test
    fun formatBytesAndCountsScaleProperly() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("512 B", Formatters.formatBytes(512L))
        assertEquals("2 KB", Formatters.formatBytes(2048L))
        assertEquals("1.5 MB", Formatters.formatBytes(1_572_864L))
        assertEquals("42", Formatters.formatCount(42))
        assertEquals("1.5k", Formatters.formatCount(1500))
        assertEquals("2.0M", Formatters.formatCount(2_000_000))
    }
}
