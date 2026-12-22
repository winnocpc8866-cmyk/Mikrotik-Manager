package com.winer.mikrotikmanager

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A saved router, like a WinBox "Saved" entry.
 * [password] is only set when the user chose to keep it. [pinnedSha256] is the router's
 * API-SSL certificate fingerprint, captured on the first successful connection.
 */
data class RouterProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int,
    val username: String,
    val useTls: Boolean,
    val password: String? = null,
    val pinnedSha256: String? = null
)

/** Persists [RouterProfile]s in encrypted shared preferences. */
class RouterStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "router_profiles",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(): List<RouterProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            RouterProfile(
                id = o.getString("id"),
                name = o.getString("name"),
                host = o.getString("host"),
                port = o.getInt("port"),
                username = o.getString("username"),
                useTls = o.getBoolean("useTls"),
                password = o.optString("password").takeIf { it.isNotEmpty() },
                pinnedSha256 = o.optString("pinned").takeIf { it.isNotEmpty() }
            )
        }
    }

    fun save(profiles: List<RouterProfile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("host", p.host)
                    .put("port", p.port)
                    .put("username", p.username)
                    .put("useTls", p.useTls)
                    .put("password", p.password ?: "")
                    .put("pinned", p.pinnedSha256 ?: "")
            )
        }
        prefs.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    private companion object {
        const val KEY_PROFILES = "profiles"
    }
}
