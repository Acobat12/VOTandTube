package org.schabi.newpipe.vot

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class VotOAuthSession(
    val clientId: String,
    val redirectUri: String,
    val verifier: String = randomString(),
    val state: String = randomString()
) {
    val challenge: String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    val authorizationUrl: String
        get() = "https://oauth.yandex.ru/authorize?" + form(
            mapOf(
                "response_type" to "code",
                "client_id" to clientId,
                "redirect_uri" to redirectUri,
                "force_confirm" to "yes",
                "state" to state,
                "code_challenge" to challenge,
                "code_challenge_method" to "S256"
            )
        )

    fun isCallback(url: String): Boolean = runCatching {
        val actual = URI(url)
        val expected = URI(redirectUri)
        actual.scheme == expected.scheme && actual.host == expected.host &&
            actual.port == expected.port && actual.path == expected.path && actual.userInfo == null
    }.getOrDefault(false)

    fun callbackCode(url: String): String {
        require(isCallback(url)) { "Unexpected OAuth redirect" }
        val params = URI(url).rawQuery.orEmpty().split('&').filter { it.contains('=') }.map {
            val pair = it.split('=', limit = 2)
            URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair[1], "UTF-8")
        }
        require(params.map { it.first }.distinct().size == params.size) { "Duplicate OAuth parameters" }
        val values = params.toMap()
        require(MessageDigest.isEqual(state.toByteArray(), values["state"].orEmpty().toByteArray())) { "OAuth state mismatch" }
        check(values["error"] == null) {
            val reason = values["error"]?.takeIf { it.matches(Regex("[a-z_]{1,64}")) } ?: "unknown_error"
            "Yandex OAuth: $reason"
        }
        return checkNotNull(values["code"]) { "OAuth code was not received" }
            .also { require(it.isNotBlank() && it.length <= 2048) }
    }

    fun exchangeBody(code: String): String = form(
        mapOf(
            "grant_type" to "authorization_code",
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "code" to code,
            "code_verifier" to verifier
        )
    )

    fun manualCode(value: String): String {
        val text = value.trim()
        if (isCallback(text)) return callbackCode(text)
        require(text.matches(Regex("[A-Za-z0-9_-]{6,2048}"))) { "Enter the Yandex OAuth code, not a password or another page URL" }
        return text
    }

    fun sharedCallbackUrl(text: String): String {
        require(text.length <= 16384) { "Shared text is too large" }
        val callbacks = Regex("https://[^\\s<>\"]+").findAll(text).map { it.value }
            .filter { isCallback(it) }.distinct().toList()
        require(callbacks.size == 1) { "Share the complete Yandex authorization page URL" }
        return callbacks.single().also { callbackCode(it) }
    }

    companion object {
        private val loginDomains = listOf("yandex.ru", "yandex.com", "yandex.com.tr", "yandex.kz", "yandex.by", "yandex.uz", "ya.ru")

        fun androidRedirectUri(clientId: String): String {
            require(clientId.matches(Regex("[0-9a-f]{32}"))) { "Invalid public Android client ID" }
            return "https://yx$clientId.oauth.yandex.ru/auth/finish?platform=android"
        }

        fun androidBrowserRedirectUri(clientId: String): String {
            require(clientId.matches(Regex("[0-9a-f]{32}"))) { "Invalid public Android client ID" }
            return "yx$clientId:///auth/finish?platform=android"
        }

        fun isLoginUrl(url: String): Boolean = runCatching {
            val uri = URI(url)
            val host = uri.host.orEmpty().lowercase(java.util.Locale.ROOT)
            uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443) &&
                loginDomains.any { host == it || host.endsWith(".$it") }
        }.getOrDefault(false)

        private fun randomString(): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(48).also { SecureRandom().nextBytes(it) })

        fun form(values: Map<String, String>): String = values.entries.joinToString("&") {
            "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
    }
}
