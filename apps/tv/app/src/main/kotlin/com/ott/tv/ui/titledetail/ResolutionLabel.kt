package com.ott.tv.ui.titledetail

import java.net.URLDecoder

private val RESOLUTION_TAG = Regex(
    "(?i)(?<![a-z0-9])(2160p|4k|uhd|1080p|1080i|fhd|720p|576p|480p|360p|sdtv|dvdrip|dvd)(?![a-z0-9])",
)

/** Higher is better; the index into this list is the rank of each label. */
private val LABELS_LOW_TO_HIGH = listOf("SD", "720p", "1080p", "4K")

private fun labelFor(tag: String): String = when (tag.lowercase()) {
    "2160p", "4k", "uhd" -> "4K"
    "1080p", "1080i", "fhd" -> "1080p"
    "720p" -> "720p"
    else -> "SD"
}

/**
 * The resolution a release's own file name claims — "4K", "1080p", "720p" or "SD" — or null when
 * the name carries no tag. It reads the name, it does not measure the stream, so it is only as
 * truthful as the release. Stream paths arrive both plain and URL-encoded, so the path is decoded
 * first; only the file name is searched, so a folder called "4K Collection" counts for nothing.
 * When a name carries several tags the highest wins.
 */
fun resolutionLabel(streamPath: String?): String? {
    if (streamPath.isNullOrBlank()) return null
    // "+" is a literal in a path, but URLDecoder would turn it into a space.
    val decoded = try {
        URLDecoder.decode(streamPath.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        streamPath
    }
    val fileName = decoded.substringAfterLast('/')
    return RESOLUTION_TAG.findAll(fileName)
        .map { labelFor(it.value) }
        .maxByOrNull { LABELS_LOW_TO_HIGH.indexOf(it) }
}
