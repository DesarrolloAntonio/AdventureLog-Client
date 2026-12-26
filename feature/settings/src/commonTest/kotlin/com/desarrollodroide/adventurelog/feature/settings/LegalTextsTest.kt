package com.desarrollodroide.adventurelog.feature.settings

import com.desarrollodroide.adventurelog.feature.settings.ui.components.IosPrivacyPolicy
import com.desarrollodroide.adventurelog.feature.settings.ui.components.IosTermsOfUse
import com.desarrollodroide.adventurelog.feature.settings.ui.components.PrivacyPolicy
import com.desarrollodroide.adventurelog.feature.settings.ui.components.TermsOfUse
import com.desarrollodroide.adventurelog.feature.settings.ui.components.plainText
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * QA #4: the terms were another app's ("Shiori", under Apache 2.0) and the privacy policy read
 * "Effective as of [Insert Date Here]" - a store reviewer reads both.
 */
class LegalTextsTest {

    private val terms = TermsOfUse.plainText()
    private val privacy = PrivacyPolicy.plainText()
    private val iosTerms = IosTermsOfUse.plainText()
    private val iosPrivacy = IosPrivacyPolicy.plainText()

    @Test
    fun `neither text names another app or leaves a placeholder`() {
        listOf(terms, privacy, iosTerms, iosPrivacy).forEach { text ->
            assertFalse("Shiori" in text, "names another app")
            assertFalse("[Insert" in text || "Insert Date" in text, "a placeholder is left")
        }
    }

    @Test
    fun `the terms name this app's licence and say it is an independent client`() {
        assertTrue("MIT License" in terms)
        assertFalse("Apache" in terms)
        assertTrue("not affiliated" in terms)
    }

    @Test
    fun `the policy names every service the app talks to`() {
        listOf("AdventureLog server", "Google Maps", "Wikipedia").forEach { assertTrue(it in privacy, it) }
        assertTrue("Effective 7 December 2026." in privacy)
    }

    @Test
    fun `the Android policy names the map services MapLibre draws with`() {
        // The F-Droid build has no Google Maps, and the Play build falls back to MapLibre without Play services.
        listOf("OpenFreeMap", "OpenStreetMap", "OpenTopoMap", "Esri", "USGS").forEach { assertTrue(it in privacy, it) }
        assertFalse("OpenFreeMap" in iosPrivacy)
    }

    @Test
    fun `both policies say a provider sign-in goes through the provider`() {
        listOf(privacy, iosPrivacy).forEach { assertTrue("sign-in provider you choose" in it) }
    }

    @Test
    fun `the iOS texts describe the iPhone app and not the Android one`() {
        assertTrue("AdventureLog for iOS" in iosTerms)
        listOf("Android", "Google Maps", "storage").forEach { assertFalse(it in iosPrivacy, it) }
        assertTrue("Apple Maps" in iosPrivacy)
        assertTrue("keychain for this device only" in iosPrivacy)
    }

    @Test
    fun `the iOS policy names what the iPhone app now does`() {
        // The iPhone app writes descriptions from Wikipedia and takes photos with the camera.
        assertTrue("Wikipedia" in iosPrivacy)
        assertTrue("Camera - only when you choose to take a photo" in iosPrivacy)
        assertFalse("asks for no permissions" in iosPrivacy)
    }

    @Test
    fun `each policy says what its app does with your location`() {
        // Only the iPhone's maps have a location button; the Android app has no location permission.
        assertTrue("It does not read your location" in privacy)
        assertFalse("It does not read your location" in iosPrivacy)
        assertTrue("Location - asked for only when you tap the location button" in iosPrivacy)
        assertTrue("Effective 26 December 2026." in iosPrivacy)
    }

    @Test
    fun `the Android policy names the permission a server on the local network needs`() {
        // Android 17 asks for it under "Nearby devices"; the iPhone app declares no such thing.
        assertTrue("Nearby devices" in privacy)
        assertFalse("Nearby devices" in iosPrivacy)
    }
}
