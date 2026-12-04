package com.musichub.integrations.spotify

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** OAuth 2.0 PKCE: permette il login senza mettere un Client Secret nell'app. */
object Pkce {
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    fun randomString(bytes: Int = 64): String =
        encoder.encodeToString(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    fun challenge(verifier: String): String =
        encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}
