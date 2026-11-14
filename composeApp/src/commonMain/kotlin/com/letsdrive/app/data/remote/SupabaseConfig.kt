package com.letsdrive.app.data.remote

import com.letsdrive.app.BuildKonfig
import com.letsdrive.app.data.local.PlatformStorage
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime

object SupabaseConfig {

    private const val KEY_SUPABASE_URL = "supabase_url"
    private const val KEY_SUPABASE_KEY = "supabase_anon_key"
    private const val DEFAULT_SUPABASE_URL = "https://your-project-id.supabase.co"
    private const val DEFAULT_SUPABASE_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.dummy_anon_key"

    private val buildTimeUrl: String = BuildKonfig.SUPABASE_URL.trim()
    private val buildTimeKey: String = BuildKonfig.SUPABASE_ANON_KEY.trim()

    private fun isValidUrlValue(url: String): Boolean {
        return url.startsWith("https://") && !url.contains("your-project-id")
    }

    private fun isValidKeyValue(key: String): Boolean {
        return key.isNotBlank() && !key.contains("dummy") && !key.contains("your_anon_key")
    }

    // Prioriza sobrescrita manual válida; caso contrário usa credenciais injetadas em build via BuildKonfig
    var supabaseUrl: String = run {
        val stored = PlatformStorage.getString(KEY_SUPABASE_URL, "").trim()
        when {
            isValidUrlValue(stored) -> stored
            isValidUrlValue(buildTimeUrl) -> buildTimeUrl
            stored.isNotEmpty() -> stored
            else -> DEFAULT_SUPABASE_URL
        }
    }

    var supabaseKey: String = run {
        val stored = PlatformStorage.getString(KEY_SUPABASE_KEY, "").trim()
        when {
            isValidKeyValue(stored) -> stored
            isValidKeyValue(buildTimeKey) -> buildTimeKey
            stored.isNotEmpty() -> stored
            else -> DEFAULT_SUPABASE_KEY
        }
    }

    val isConfigured: Boolean
        get() = isValidUrlValue(supabaseUrl) && isValidKeyValue(supabaseKey)

    private var _client: SupabaseClient? = null

    val client: SupabaseClient
        get() {
            val current = _client
            if (current != null) return current

            val created = createSupabaseClient(
                supabaseUrl = supabaseUrl,
                supabaseKey = supabaseKey
            ) {
                install(Auth)
                install(Postgrest)
                install(Realtime)
            }
            _client = created
            return created
        }

    fun updateCredentials(url: String, key: String) {
        val cleanUrl = url.trim()
        val cleanKey = key.trim()
        supabaseUrl = cleanUrl.ifBlank {
            buildTimeUrl.takeIf { isValidUrlValue(it) } ?: DEFAULT_SUPABASE_URL
        }
        supabaseKey = cleanKey.ifBlank {
            buildTimeKey.takeIf { isValidKeyValue(it) } ?: DEFAULT_SUPABASE_KEY
        }
        PlatformStorage.putString(KEY_SUPABASE_URL, supabaseUrl)
        PlatformStorage.putString(KEY_SUPABASE_KEY, supabaseKey)
        _client = null // Recria o cliente com as novas credenciais
    }

    val auth get() = client.auth
    val postgrest get() = client.postgrest
    val realtime get() = client.realtime
}
