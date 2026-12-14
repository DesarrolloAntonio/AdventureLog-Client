package com.desarrollodroide.adventurelog.feature.login

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The sign-in form says so when the address it is given would send the password in clear text. */
class ConnectionSecurityTest {

    @Test
    fun aPlainHttpAddressIsUnencrypted() {
        assertTrue(isUnencrypted("http://192.168.1.68:8015"))
        assertTrue(isUnencrypted("  HTTP://adventurelog.local  "))
    }

    @Test
    fun httpsIsNot() {
        assertFalse(isUnencrypted("https://ds224.example.ts.net:3447"))
        assertFalse(isUnencrypted("HTTPS://example.com"))
    }

    @Test
    fun anAddressNotYetTypedIsNot() {
        assertFalse(isUnencrypted(""))
        assertFalse(isUnencrypted("http"))
        assertFalse(isUnencrypted("example.com"))
    }
}
