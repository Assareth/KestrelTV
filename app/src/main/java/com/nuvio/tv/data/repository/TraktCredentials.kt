package com.nuvio.tv.data.repository

class TraktCredentials(
    val clientId: String,
    val clientSecret: String,
    val redirectUri: String,
) {
    override fun toString(): String = "TraktCredentials(clientId=$clientId, clientSecret=<redacted>, redirectUri=$redirectUri)"
}
