package com.desarrollodroide.adventurelog.feature.ui.util

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A link that came from the server (a place's website, a trail, a link in a note) is opened by the
 * system only when it is a web page. Any other scheme could start another app or reach into this
 * one's files.
 */
class WebLinksTest {

    @Test
    fun webPagesOpen() {
        assertTrue(isWebLink("https://example.com/trail"))
        assertTrue(isWebLink("http://192.168.1.68:8015/"))
        assertTrue(isWebLink("HTTPS://Example.com"))
        assertTrue(isWebLink("  https://example.com  "))
    }

    @Test
    fun otherSchemesDoNot() {
        assertFalse(isWebLink("intent://scan/#Intent;scheme=zxing;package=com.example;end"))
        assertFalse(isWebLink("content://com.desarrollodroide.adventurelog.provider/files/x"))
        assertFalse(isWebLink("javascript://%0Aalert(1)"))
        assertFalse(isWebLink("javascript:alert(1)"))
        assertFalse(isWebLink("file:///data/data/com.desarrollodroide.adventurelog/x"))
        assertFalse(isWebLink("ftp://example.com"))
        assertFalse(isWebLink("tel:+34600000000"))
    }

    @Test
    fun halfALinkDoesNot() {
        assertFalse(isWebLink(""))
        assertFalse(isWebLink("https:"))
        assertFalse(isWebLink("https://"))
        assertFalse(isWebLink("example.com"))
    }
}
