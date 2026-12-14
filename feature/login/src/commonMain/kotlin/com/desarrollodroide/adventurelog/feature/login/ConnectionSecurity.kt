package com.desarrollodroide.adventurelog.feature.login

/**
 * Whether [serverUrl] would send the password and everything after it in clear text. Plain http
 * stays allowed (a server at home, on the local network); the form only says what it means.
 */
fun isUnencrypted(serverUrl: String): Boolean = serverUrl.trim().lowercase().startsWith("http://")

/** What the form says under an http:// address. */
const val UNENCRYPTED_CONNECTION =
    "This connection is not encrypted: anyone on the network can read your password. Use https unless the server is on your own network."
