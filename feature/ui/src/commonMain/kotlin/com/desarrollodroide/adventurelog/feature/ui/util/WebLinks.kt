package com.desarrollodroide.adventurelog.feature.ui.util

/**
 * Whether a link that came from the server (a place's website, a trail, a link in a note) is a web
 * page, the only kind the apps hand to the system. The server stores whatever was typed: an
 * `intent://` could start another app, a `content://` or `file://` reach into this one's files.
 */
fun isWebLink(url: String): Boolean {
    val link = url.trim()
    val scheme = link.substringBefore("://", "").lowercase()
    return (scheme == "http" || scheme == "https") && link.length > scheme.length + 3
}
