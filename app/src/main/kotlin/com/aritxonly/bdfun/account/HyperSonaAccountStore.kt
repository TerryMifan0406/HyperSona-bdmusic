package com.aritxonly.bdfun.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** HyperSona 风格的本地多账号槽位；凭据只用于账号管理，不再接入 B 站请求。 */
data class HyperSonaAccount(
    val id: String,
    val provider: String,
    val displayName: String,
    val credential: String,
    val active: Boolean,
)

data class HyperSonaProviderProfile(
    val displayName: String? = null,
    val avatarUrl: String? = null,
)

class HyperSonaAccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("hypersona_accounts", Context.MODE_PRIVATE)

    fun activeProvider(): HyperSonaProvider = when (prefs.getString(KEY_ACTIVE_PROVIDER, HyperSonaProvider.KUGOU.name)) {
        HyperSonaProvider.NETEASE.name -> HyperSonaProvider.NETEASE
        HyperSonaProvider.QQ.name -> HyperSonaProvider.QQ
        else -> HyperSonaProvider.KUGOU
    }

    fun activateProvider(provider: HyperSonaProvider) {
        prefs.edit().putString(KEY_ACTIVE_PROVIDER, provider.name).apply()
    }

    fun saveProviderProfile(provider: HyperSonaProvider, displayName: String?, avatarUrl: String?) {
        prefs.edit().apply {
            if (!displayName.isNullOrBlank()) putString(profileKey(provider, "display_name"), displayName)
            if (!avatarUrl.isNullOrBlank()) putString(profileKey(provider, "avatar_url"), avatarUrl)
        }.apply()
    }

    fun providerProfile(provider: HyperSonaProvider): HyperSonaProviderProfile = HyperSonaProviderProfile(
        displayName = prefs.getString(profileKey(provider, "display_name"), null),
        avatarUrl = prefs.getString(profileKey(provider, "avatar_url"), null),
    )

    fun clearProviderProfile(provider: HyperSonaProvider) {
        prefs.edit()
            .remove(profileKey(provider, "display_name"))
            .remove(profileKey(provider, "avatar_url"))
            .apply()
    }

    fun accounts(): List<HyperSonaAccount> {
        val active = prefs.getString(KEY_ACTIVE, "").orEmpty()
        val rows = runCatching { JSONArray(prefs.getString(KEY_ROWS, "[]")) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val id = row.optString("id").takeIf(String::isNotBlank) ?: continue
                add(
                    HyperSonaAccount(
                        id = id,
                        provider = row.optString("provider", "HyperSona"),
                        displayName = row.optString("displayName", "未命名账号"),
                        credential = row.optString("credential"),
                        active = id == active,
                    ),
                )
            }
        }
    }

    fun save(provider: String, displayName: String, credential: String): HyperSonaAccount {
        val rows = readRows()
        val id = "account_${System.currentTimeMillis()}"
        rows.put(
            JSONObject()
                .put("id", id)
                .put("provider", provider.ifBlank { "HyperSona" })
                .put("displayName", displayName.ifBlank { "未命名账号" })
                .put("credential", credential),
        )
        prefs.edit().putString(KEY_ROWS, rows.toString()).putString(KEY_ACTIVE, id).apply()
        return accounts().first { it.id == id }
    }

    fun activate(id: String): Boolean {
        if (accounts().none { it.id == id }) return false
        prefs.edit().putString(KEY_ACTIVE, id).apply()
        return true
    }

    fun remove(id: String): Boolean {
        val old = accounts()
        val kept = old.filterNot { it.id == id }
        if (kept.size == old.size) return false
        val rows = JSONArray()
        kept.forEach { account ->
            rows.put(
                JSONObject()
                    .put("id", account.id)
                    .put("provider", account.provider)
                    .put("displayName", account.displayName)
                    .put("credential", account.credential),
            )
        }
        val nextActive = kept.firstOrNull()?.id.orEmpty()
        prefs.edit().putString(KEY_ROWS, rows.toString()).putString(KEY_ACTIVE, nextActive).apply()
        return true
    }

    private fun readRows(): JSONArray =
        runCatching { JSONArray(prefs.getString(KEY_ROWS, "[]")) }.getOrDefault(JSONArray())

    private fun profileKey(provider: HyperSonaProvider, suffix: String): String =
        "profile_${provider.name.lowercase()}_$suffix"

    private companion object {
        const val KEY_ROWS = "rows"
        const val KEY_ACTIVE = "active"
        const val KEY_ACTIVE_PROVIDER = "active_provider"
    }
}
