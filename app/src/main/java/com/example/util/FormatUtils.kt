package com.example.util

import java.util.Locale

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSignedDelta(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "−"
        return "$sign${formatDuration(kotlin.math.abs(deltaMs))}"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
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

    fun formatSpeed(speed: Float): String {
        val clean = if (speed % 1f == 0f) {
            speed.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
        }
        return "${clean}×"
    }

    fun detectPlatform(url: String): String {
        val lower = url.lowercase(Locale.US)
        return when {
            "facebook.com" in lower || "fb.watch" in lower || "fb.gg" in lower || "m.facebook" in lower -> "Facebook"
            "tiktok.com" in lower || "vm.tiktok" in lower || "vt.tiktok" in lower -> "TikTok"
            "instagram.com" in lower -> "Instagram"
            "youtube.com" in lower || "youtu.be" in lower -> "YouTube"
            else -> "Web"
        }
    }

    fun extractFirstUrl(rawText: String): String? {
        val regex = Regex("""https?://[^\s"'<>]+""")
        return regex.find(rawText)?.value?.trimEnd('.', ',', ')', ']')
    }

    fun cleanTitleFromFileName(name: String?): String {
        if (name.isNullOrBlank()) return "Untitled Video"
        return name
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { "Untitled Video" }
    }
}
