package com.desarrollodroide.adventurelog.feature.ui.network

import kotlin.test.Test
import kotlin.test.assertEquals

/** Asking the user for the local network: one question on screen, every asker hears the answer. */
class LocalNetworkAccessTest {

    private var granted = false
    private var questionsShown = 0
    private val access = LocalNetworkAccess { granted }.apply { launch = { questionsShown++ } }

    @Test
    fun `nothing is asked once the permission is there`() {
        granted = true
        val heard = mutableListOf<Boolean>()

        access.request { heard += it }

        assertEquals(listOf(true), heard)
        assertEquals(0, questionsShown)
    }

    @Test
    fun `the asker hears the user's answer`() {
        val heard = mutableListOf<Boolean>()

        access.request { heard += it }
        assertEquals(emptyList(), heard)
        access.answered(false)

        assertEquals(listOf(false), heard)
        assertEquals(1, questionsShown)
    }

    @Test
    fun `a second request while the question is on screen joins it`() {
        // The typed-address check and Sign in can both ask within a second of each other. A second
        // launch would be answered "no" at once and take the first asker's answer with it.
        val heard = mutableListOf<String>()

        access.request { heard += "typed address: $it" }
        access.request { heard += "sign in: $it" }
        access.answered(true)

        assertEquals(1, questionsShown)
        assertEquals(listOf("typed address: true", "sign in: true"), heard)
    }

    @Test
    fun `a later request asks again`() {
        access.request {}
        access.answered(false)
        access.request {}

        assertEquals(2, questionsShown)
    }
}
