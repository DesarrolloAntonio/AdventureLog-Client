package com.desarrollodroide.adventurelog.feature.login

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The server address on the sign-in form. Only iOS: Android's check needs android.net.Uri. */
class UrlValidatorTest {

    @Test
    fun aWebAddressIsAccepted() {
        listOf("https://trips.example.com", "http://192.168.1.10:8015", "https://trips.example.com/log/", "Https://trips.example.com")
            .forEach { assertTrue(isValidUrl(it), it) }
    }

    @Test
    fun anAddressThatIsNotWebIsRefused() {
        listOf("ftp://trips.example.com", "file://trips/log", "htps://trips.example.com", "adventurelog://auth")
            .forEach { assertFalse(isValidUrl(it), it) }
    }

    @Test
    fun anAddressWithoutAHostOrASchemeIsRefused() {
        listOf("", "  ", "trips.example.com", "https://", "https:trips").forEach { assertFalse(isValidUrl(it), it) }
    }
}
