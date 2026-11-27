package org.schabi.newpipe.vot

import java.net.URI
import java.net.URLDecoder

enum class VotOAuthReturn {
    PKCE,
    SDK,
    REJECTED;

    companion object {
        fun classify(url: String, clientId: String): VotOAuthReturn = runCatching {
            require(url.length <= 16384)
            val actual = URI(url)
            val expected = listOf(VotOAuthSession.androidRedirectUri(clientId), VotOAuthSession.androidBrowserRedirectUri(clientId)).map(::URI)
            require(
                actual.userInfo == null && expected.any {
                    actual.scheme == it.scheme && actual.host == it.host && actual.port == it.port && actual.rawPath == it.rawPath
                }
            )
            val query = parameters(actual.rawQuery)
            val fragment = parameters(actual.rawFragment)
            when {
                fragment.isEmpty() && !query.containsKey("access_token") && validResult(query, "code") -> PKCE

                query.keys.none { it in setOf("code", "error", "state", "access_token") } &&
                    !fragment.containsKey("code") && validResult(fragment, "access_token") -> SDK

                else -> REJECTED
            }
        }.getOrDefault(REJECTED)

        private fun validResult(values: Map<String, String>, result: String): Boolean = !values["state"].isNullOrBlank() &&
            ((!values[result].isNullOrBlank()) xor (!values["error"].isNullOrBlank()))

        private fun parameters(value: String?): Map<String, String> {
            if (value.isNullOrEmpty()) return emptyMap()
            val pairs = value.split('&').map {
                val pair = it.split('=', limit = 2)
                require(pair.size == 2)
                URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair[1], "UTF-8")
            }
            require(pairs.map { it.first }.distinct().size == pairs.size)
            return pairs.toMap()
        }
    }
}
