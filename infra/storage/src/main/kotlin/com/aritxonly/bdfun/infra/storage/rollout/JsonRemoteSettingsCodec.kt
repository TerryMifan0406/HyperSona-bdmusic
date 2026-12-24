package com.aritxonly.bdfun.infra.storage.rollout

import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsCodec
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsConfig
import com.aritxonly.bdfun.core.domain.rollout.SettingExposure
import com.aritxonly.bdfun.core.domain.rollout.SettingsRollout
import com.aritxonly.bdfun.infra.storage.decodeSettingValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

class JsonRemoteSettingsCodec : RemoteSettingsCodec {
    override fun decode(content: String): RemoteSettingsConfig? = try {
        val tokens = JSONTokener(content)
        val json = tokens.nextValue() as JSONObject
        require(tokens.nextClean() == '\u0000' && json.opt("schemaVersion") == 1)
        val rollout = if (json.has("rollout")) {
            val group = json.getJSONObject("rollout")
            SettingsRollout(
                group.get("percent") as Int,
                if (group.has("minVersionCode")) group.get("minVersionCode") as Int else 0,
                group.getJSONArray("settings").rules(),
            )
        } else null
        RemoteSettingsConfig(json.get("revision") as Int, json.getJSONArray("settings").rules(), rollout)
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ClassCastException) {
        null
    }

    private fun JSONArray.rules(): Map<String, SettingExposure> = buildMap {
        for (i in 0 until length()) {
            val entry = getJSONObject(i)
            val key = entry.get("pref_name") as String
            require(key.matches(SETTING_KEY) && key !in this)
            val visible = if (entry.has("visible")) entry.get("visible") as Boolean else null
            val options = if (entry.has("options")) {
                val array = entry.getJSONArray("options")
                (0 until array.length()).map { position ->
                    decodeSettingValue(array.getJSONObject(position).get("value"), entry.optString("value_type"))
                }.toSet().also { require(it.size == array.length()) }
            } else null
            require(visible != null || options != null)
            put(key, SettingExposure(visible, options))
        }
    }

    private companion object {
        val SETTING_KEY = Regex("[a-z][a-z0-9_]*")
    }
}
