package com.desarrollodroide.adventurelog.feature.ui.util

import androidx.compose.ui.platform.UriHandler

/**
 * Opens [uri] with whatever the device has for it, or returns false when nothing can. The platform
 * handler throws instead: a place's `ftp://` link, which the server accepts, crashed the app (measured).
 */
fun UriHandler.tryOpenUri(uri: String): Boolean = try {
    openUri(uri)
    true
} catch (e: IllegalArgumentException) {
    false
}

/**
 * Opens a link that came from the server, but only a web page ([isWebLink]): the server keeps
 * whatever was typed, and an `intent://` or `content://` handed to the system could start another
 * app or reach into this one's files. False when it is not one, or nothing can open it.
 */
fun UriHandler.tryOpenWebLink(url: String): Boolean = isWebLink(url) && tryOpenUri(url.trim())

const val CANNOT_OPEN_LINK = "Nothing on this device can open this link."
