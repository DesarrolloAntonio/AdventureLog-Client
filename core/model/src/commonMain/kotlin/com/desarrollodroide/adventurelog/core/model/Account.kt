package com.desarrollodroide.adventurelog.core.model

/**
 * The account "Remember me" brings back to the sign-in form: who signed in, and where. Never the
 * password, which the app does not keep.
 */
class Account(
    val id: Int = -1,
    val userName: String,
    val serverUrl: String,
)
