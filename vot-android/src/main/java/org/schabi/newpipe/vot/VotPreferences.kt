package org.schabi.newpipe.vot

import android.content.Context
import org.json.JSONObject

data class VotOptions(
    val sourceLanguage: String = "auto",
    val targetLanguage: String = "ru",
    val lively: Boolean = false,
    val originalPercent: Int = 15,
    val translationPercent: Int = 100,
    val bypassCache: Boolean = false,
    val useProxy: Boolean = false
)

class VotPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("vot-options", Context.MODE_PRIVATE)

    fun read() = VotOptions(
        preferences.getString("source", "auto") ?: "auto",
        preferences.getString("target", "ru") ?: "ru",
        preferences.getBoolean("lively", false),
        preferences.getInt("original", 15).coerceIn(0, 100),
        preferences.getInt("translation", 100).coerceIn(0, 100),
        useProxy = preferences.getBoolean("proxy", false)
    )

    fun save(options: VotOptions) {
        preferences.edit().putString("source", options.sourceLanguage)
            .putString("target", options.targetLanguage).putBoolean("lively", options.lively)
            .putInt("original", options.originalPercent).putInt("translation", options.translationPercent)
            .putBoolean("proxy", options.useProxy).apply()
    }
}

class VotCatalog(context: Context) {
    private val data = JSONObject(context.assets.open("vot/catalog.json").bufferedReader().use { it.readText() })
    val sourceLanguages = data.getJSONArray("sourceLanguages").let { array -> List(array.length()) { array.getString(it) } }
    val targetLanguages = data.getJSONArray("targetLanguages").let { array -> List(array.length()) { array.getString(it) } }
    val clientId: String = data.getString("oauthClientId")
    val redirectUri: String = data.getString("oauthRedirectUri")
}
