package com.doctorlestrange.store.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object Formatters {
    private val isoUtcSeconds = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    private val isoUtcMillis = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    private val shortDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM d, yyyy", Locale.US)
    }

    // Simple bounded cache so repeated LazyColumn recompositions parse each timestamp once.
    private val isoCache = ConcurrentHashMap<String, Long>()
    private const val MAX_CACHE_SIZE = 512

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatRepoSizeKb(sizeKb: Int): String = formatBytes(sizeKb.toLong() * 1024L)

    fun formatRelativeTime(isoString: String?): String {
        val millis = parseIsoToMillis(isoString) ?: return "—"
        return formatRelativeMillis(millis)
    }

    fun formatRelativeMillis(millis: Long): String {
        if (millis <= 0L) return "Never"
        val diff = System.currentTimeMillis() - millis
        if (diff < 0L) return "Just now"
        val absDiff = abs(diff)
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour
        val week = 7 * day
        val month = 30 * day
        val year = 365 * day
        return when {
            absDiff < minute -> "Just now"
            absDiff < hour -> "${absDiff / minute}m ago"
            absDiff < day -> "${absDiff / hour}h ago"
            absDiff < week -> "${absDiff / day}d ago"
            absDiff < month -> "${absDiff / week}w ago"
            absDiff < year -> "${absDiff / month}mo ago"
            else -> "${absDiff / year}y ago"
        }
    }

    fun formatDateShort(isoString: String?): String {
        val millis = parseIsoToMillis(isoString) ?: return ""
        return shortDateFormat.get()?.format(Date(millis)).orEmpty()
    }

    fun formatResetCountdown(resetEpochSeconds: Long): String {
        if (resetEpochSeconds <= 0L) return "soon"
        val diffSec = (resetEpochSeconds - System.currentTimeMillis() / 1000L).coerceAtLeast(0L)
        val mins = diffSec / 60L
        val secs = diffSec % 60L
        return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }

    fun formatCount(value: Int): String {
        return when {
            value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
            value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0)
            else -> value.toString()
        }
    }

    private fun parseIsoToMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        isoCache[iso]?.let { return it }

        val normalized = if (iso.endsWith("+00:00")) {
            iso.removeSuffix("+00:00") + "Z"
        } else {
            iso
        }
        val parsed = runCatching { isoUtcSeconds.get()?.parse(normalized)?.time }.getOrNull()
            ?: runCatching { isoUtcMillis.get()?.parse(normalized)?.time }.getOrNull()
            ?: return null

        if (isoCache.size >= MAX_CACHE_SIZE) {
            isoCache.clear()
        }
        isoCache[iso] = parsed
        return parsed
    }
}
