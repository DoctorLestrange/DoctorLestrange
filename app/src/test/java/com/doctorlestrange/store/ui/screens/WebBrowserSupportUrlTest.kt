package com.doctorlestrange.store.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebBrowserSupportUrlTest {

    @Test
    fun validatesHttpsWebAppUrls() {
        assertTrue(isSafeHttpsUrl("https://doctorlestrange.github.io/HexyWeb/"))
        assertTrue(isSafeHttpsUrl("  https://example.com/app?x=1  "))
        assertFalse(isSafeHttpsUrl("http://doctorlestrange.github.io/HexyWeb/"))
        assertFalse(isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(isSafeHttpsUrl("file:///etc/hosts"))
        assertFalse(isSafeHttpsUrl("https://"))
        assertFalse(isSafeHttpsUrl(""))
        assertFalse(isSafeHttpsUrl("https://user:pass@example.com/app"))
        assertFalse(isSafeHttpsUrl("https://example.com\r\nInjected: true"))
    }

    @Test
    fun sanitizesExportFileNamesSafely() {
        assertEquals("report.csv", sanitizeFileName("../dir/report.csv", "text/csv"))
        assertEquals("htaccess", sanitizeFileName(".htaccess", "application/octet-stream"))
        assertEquals("a_b_c_.txt", sanitizeFileName("a*b:c?.txt", "text/plain"))
        val longName = "a".repeat(200) + ".apk"
        val sanitized = sanitizeFileName(longName, "application/vnd.android.package-archive")
        assertTrue(sanitized.length <= 120)
        assertTrue(sanitized.endsWith(".apk"))
    }

    @Test
    fun validatesSafeExternalSchemesAndLinks() {
        assertTrue(isSafeExternalScheme("mailto"))
        assertTrue(isSafeExternalScheme("TEL"))
        assertTrue(isSafeExternalScheme("geo"))
        assertTrue(isSafeExternalScheme("sms"))
        assertFalse(isSafeExternalScheme("file"))
        assertFalse(isSafeExternalScheme("content"))
        assertFalse(isSafeExternalScheme("javascript"))
        assertFalse(isSafeExternalScheme("intent"))
        assertFalse(isSafeExternalScheme(null))

        assertTrue(isSafeOpenLinkUrl("https://github.com/DoctorLestrange"))
        assertTrue(isSafeOpenLinkUrl("http://example.org"))
        assertTrue(isSafeOpenLinkUrl("mailto:dev@example.com"))
        assertFalse(isSafeOpenLinkUrl("https://"))
        assertFalse(isSafeOpenLinkUrl("mailto:"))
        assertFalse(isSafeOpenLinkUrl("javascript:void(0)"))
        assertFalse(isSafeOpenLinkUrl("file:///sdcard/a.apk"))
        assertFalse(isSafeOpenLinkUrl("https://example.com\nX-Test: 1"))
    }
}
