package com.letsdrive.app.state

import com.letsdrive.app.data.local.PlatformStorage
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.ui.theme.AppThemeMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

data class RestoredSessionSnapshot(
    val isLoggedIn: Boolean,
    val name: String,
    val handle: String,
    val vehicle: String,
    val email: String,
    val role: ParticipantRole,
    val maxSeparationKm: Double,
    val notificationsEnabled: Boolean,
    val recentTrips: List<HistoricalTripItem>,
    val isDemoModeEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val voiceGuidanceEnabled: Boolean = true
)

/**
 * Gerenciador de persistência local da sessão, preferências e histórico de viagens.
 */
class SessionStorageManager {

    private companion object {
        const val KEY_IS_LOGGED_IN = "auth_is_logged_in"
        const val KEY_USER_NAME = "auth_user_name"
        const val KEY_USER_HANDLE = "auth_user_handle"
        const val KEY_USER_VEHICLE = "auth_user_vehicle"
        const val KEY_USER_EMAIL = "auth_user_email"
        const val KEY_USER_ROLE = "auth_user_role"
        const val KEY_MAX_SEPARATION_KM = "pref_max_separation_km"
        const val KEY_NOTIFICATIONS_ENABLED = "pref_notifications_enabled"
        const val KEY_DEVICE_USER_ID = "auth_device_user_id"
        const val KEY_RECENT_TRIPS_JSON = "pref_recent_trips_json"
        const val KEY_ACTIVE_TRIP_CODE = "active_trip_invite_code"
        const val KEY_ACTIVE_TRIP_ROLE = "active_trip_role"
        const val KEY_DEMO_MODE_ENABLED = "pref_demo_mode_enabled"
        const val KEY_DISMISSED_HISTORY_KEYS_JSON = "pref_dismissed_history_keys_json"
        const val KEY_THEME_MODE = "pref_theme_mode"
        const val KEY_VOICE_GUIDANCE_ENABLED = "pref_voice_guidance_enabled"

        val LEGACY_SEED_HISTORY_IDS = setOf("h1", "h2", "h3", "h4", "h5", "h6", "h7")
    }

    private val historyJson = Json { ignoreUnknownKeys = true }

    fun isLoggedIn(): Boolean = PlatformStorage.getBoolean(KEY_IS_LOGGED_IN, false)

    fun loadRestoredSessionData(): RestoredSessionSnapshot {
        val savedMaxKm = PlatformStorage.getString(KEY_MAX_SEPARATION_KM).toDoubleOrNull() ?: 2.0
        val savedNotifications = PlatformStorage.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        val loggedIn = isLoggedIn()
        val savedTrips = loadPersistedRecentTrips().orEmpty()
        val savedDemoMode = isDemoModeEnabled()
        val savedThemeMode = loadThemeMode()
        val savedVoiceEnabled = loadVoiceGuidanceEnabled()

        val savedName = PlatformStorage.getString(KEY_USER_NAME, "").trim().ifBlank { "Viajante" }
        val savedHandle = PlatformStorage.getString(KEY_USER_HANDLE, savedName).trim().ifBlank { savedName }
        val savedVehicle = PlatformStorage.getString(KEY_USER_VEHICLE, "").trim().ifBlank { "Meu Veículo" }
        val savedEmail = PlatformStorage.getString(KEY_USER_EMAIL, "")
        val savedRoleRaw = PlatformStorage.getString(KEY_USER_ROLE, ParticipantRole.MOVING_VEHICLE.name)
        val savedRole = ParticipantRole.entries.firstOrNull { it.name == savedRoleRaw }
            ?: ParticipantRole.MOVING_VEHICLE

        return RestoredSessionSnapshot(
            isLoggedIn = loggedIn,
            name = savedName,
            handle = savedHandle,
            vehicle = savedVehicle,
            email = savedEmail,
            role = savedRole,
            maxSeparationKm = savedMaxKm,
            notificationsEnabled = savedNotifications,
            recentTrips = savedTrips,
            isDemoModeEnabled = savedDemoMode,
            themeMode = savedThemeMode,
            voiceGuidanceEnabled = savedVoiceEnabled
        )
    }

    fun loadThemeMode(): AppThemeMode {
        val raw = PlatformStorage.getString(KEY_THEME_MODE, AppThemeMode.DARK.name)
        return AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.DARK
    }

    fun persistThemeMode(mode: AppThemeMode) {
        PlatformStorage.putString(KEY_THEME_MODE, mode.name)
    }

    fun loadVoiceGuidanceEnabled(): Boolean =
        PlatformStorage.getBoolean(KEY_VOICE_GUIDANCE_ENABLED, true)

    fun persistVoiceGuidanceEnabled(enabled: Boolean) {
        PlatformStorage.putBoolean(KEY_VOICE_GUIDANCE_ENABLED, enabled)
    }

    fun persistProfileFields(
        name: String,
        handle: String,
        vehicle: String,
        role: ParticipantRole
    ) {
        PlatformStorage.putString(KEY_USER_NAME, name)
        PlatformStorage.putString(KEY_USER_HANDLE, handle)
        PlatformStorage.putString(KEY_USER_VEHICLE, vehicle)
        PlatformStorage.putString(KEY_USER_ROLE, role.name)
    }

    fun persistSession(
        name: String,
        handle: String,
        vehicle: String,
        email: String,
        role: ParticipantRole
    ) {
        PlatformStorage.putBoolean(KEY_IS_LOGGED_IN, true)
        persistProfileFields(name, handle, vehicle, role)
        PlatformStorage.putString(KEY_USER_EMAIL, email)
    }

    fun clearPersistedSession() {
        PlatformStorage.remove(KEY_IS_LOGGED_IN)
        PlatformStorage.remove(KEY_USER_NAME)
        PlatformStorage.remove(KEY_USER_HANDLE)
        PlatformStorage.remove(KEY_USER_VEHICLE)
        PlatformStorage.remove(KEY_USER_EMAIL)
        PlatformStorage.remove(KEY_USER_ROLE)
        PlatformStorage.remove(KEY_DISMISSED_HISTORY_KEYS_JSON)
        clearActiveTripSession()
    }

    fun isDemoModeEnabled(): Boolean = PlatformStorage.getBoolean(KEY_DEMO_MODE_ENABLED, false)

    fun persistDemoModeEnabled(enabled: Boolean) {
        PlatformStorage.putBoolean(KEY_DEMO_MODE_ENABLED, enabled)
    }

    fun loadDismissedHistoryKeys(): Set<String> {
        val raw = PlatformStorage.getString(KEY_DISMISSED_HISTORY_KEYS_JSON)
        if (raw.isBlank()) return emptySet()
        return runCatching {
            historyJson.decodeFromString<Set<String>>(raw)
        }.getOrDefault(emptySet())
    }

    private fun persistDismissedHistoryKeys(keys: Set<String>) {
        runCatching {
            PlatformStorage.putString(KEY_DISMISSED_HISTORY_KEYS_JSON, historyJson.encodeToString(keys))
        }
    }

    fun unDismissHistoryEntry(tripId: String? = null, inviteCode: String? = null) {
        val current = loadDismissedHistoryKeys()
        if (current.isEmpty()) return
        val toRemove = buildSet {
            tripId?.trim()?.takeIf { it.isNotBlank() }?.let { add("id:$it") }
            inviteCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }?.let { add("code:$it") }
        }
        if (toRemove.isEmpty()) return
        val updated = current - toRemove
        if (updated.size != current.size) {
            persistDismissedHistoryKeys(updated)
        }
    }

    private fun isHistoryItemDismissed(
        item: HistoricalTripItem,
        dismissedKeys: Set<String>
    ): Boolean {
        if (dismissedKeys.isEmpty()) return false
        if ("id:${item.id.trim()}" in dismissedKeys) return true
        val code = item.inviteCode.trim().uppercase()
        return code.isNotBlank() && "code:$code" in dismissedKeys
    }

    fun saveActiveTripSession(inviteCode: String, role: ParticipantRole) {
        val clean = inviteCode.trim().uppercase()
        if (clean.isBlank()) return
        PlatformStorage.putString(KEY_ACTIVE_TRIP_CODE, clean)
        PlatformStorage.putString(KEY_ACTIVE_TRIP_ROLE, role.name)
    }

    fun clearActiveTripSession() {
        PlatformStorage.remove(KEY_ACTIVE_TRIP_CODE)
        PlatformStorage.remove(KEY_ACTIVE_TRIP_ROLE)
    }

    fun loadActiveTripSession(): Pair<String, ParticipantRole>? {
        val code = PlatformStorage.getString(KEY_ACTIVE_TRIP_CODE).trim()
        if (code.isBlank()) return null
        val roleRaw = PlatformStorage.getString(KEY_ACTIVE_TRIP_ROLE, ParticipantRole.MOVING_VEHICLE.name)
        val role = ParticipantRole.entries.firstOrNull { it.name == roleRaw } ?: ParticipantRole.MOVING_VEHICLE
        return code to role
    }

    fun saveMaxSeparationKm(value: Double) {
        PlatformStorage.putString(KEY_MAX_SEPARATION_KM, value.toString())
    }

    fun saveNotificationsEnabled(enabled: Boolean) {
        PlatformStorage.putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled)
    }

    fun persistRecentTrips(trips: List<HistoricalTripItem>) {
        runCatching {
            PlatformStorage.putString(KEY_RECENT_TRIPS_JSON, historyJson.encodeToString(trips))
        }
    }

    fun loadPersistedRecentTrips(): List<HistoricalTripItem>? {
        val raw = PlatformStorage.getString(KEY_RECENT_TRIPS_JSON)
        if (raw.isBlank()) return null
        val dismissed = loadDismissedHistoryKeys()
        return runCatching {
            historyJson.decodeFromString<List<HistoricalTripItem>>(raw)
                .filter { it.id !in LEGACY_SEED_HISTORY_IDS && !isHistoryItemDismissed(it, dismissed) }
        }.getOrNull()
    }

    fun formatIsoDateToLabel(iso: String?): String {
        val raw = iso?.trim().orEmpty()
        return runCatching {
            if (raw.length >= 10 && raw[4] == '-' && raw[7] == '-') {
                val yy = raw.substring(2, 4)
                val mm = raw.substring(5, 7)
                val dd = raw.substring(8, 10)
                "$dd/$mm/$yy"
            } else {
                "Hoje"
            }
        }.getOrDefault("Hoje")
    }

    fun upsertHistoryEntry(
        existing: List<HistoricalTripItem>,
        entry: HistoricalTripItem,
        moveToTop: Boolean
    ): List<HistoricalTripItem> {
        val matchIdx = existing.indexOfFirst { item ->
            item.id == entry.id ||
                (entry.inviteCode.isNotBlank() && item.inviteCode == entry.inviteCode)
        }
        return if (matchIdx == -1) {
            listOf(entry) + existing
        } else if (moveToTop) {
            listOf(entry) + existing.filterIndexed { index, _ -> index != matchIdx }
        } else {
            existing.mapIndexed { index, item -> if (index == matchIdx) entry else item }
        }
    }

    fun mergeHistoryEntries(
        remote: List<HistoricalTripItem>,
        current: List<HistoricalTripItem>,
        activeTripId: String? = null
    ): List<HistoricalTripItem> {
        val dismissed = loadDismissedHistoryKeys()
        val visibleRemote = remote.filterNot { isHistoryItemDismissed(it, dismissed) }
        val visibleCurrent = current.filterNot { isHistoryItemDismissed(it, dismissed) }

        val currentById = visibleCurrent.associateBy { it.id }
        val currentByCode = visibleCurrent.mapNotNull { item ->
            item.inviteCode.takeIf { it.isNotBlank() }?.uppercase()?.let { it to item }
        }.toMap()

        val mergedRemote = visibleRemote.map { remoteItem ->
            val localMatch = currentById[remoteItem.id]
                ?: remoteItem.inviteCode.takeIf { it.isNotBlank() }?.uppercase()?.let { currentByCode[it] }
            if (
                remoteItem.status == "ACTIVE" &&
                localMatch != null &&
                localMatch.status != "ACTIVE" &&
                remoteItem.id != activeTripId
            ) {
                remoteItem.copy(
                    status = localMatch.status,
                    isCompleted = localMatch.isCompleted
                )
            } else {
                remoteItem
            }
        }

        val remoteIds = mergedRemote.map { it.id }.toSet()
        val remoteCodes = mergedRemote.mapNotNull { item ->
            item.inviteCode.takeIf { it.isNotBlank() }?.uppercase()
        }.toSet()
        val remainingLocal = visibleCurrent.filter { local ->
            local.id !in remoteIds &&
                (local.inviteCode.isBlank() || local.inviteCode.uppercase() !in remoteCodes)
        }
        return mergedRemote + remainingLocal
    }

    fun sanitizeStaleLocalActiveTrips(
        trips: List<HistoricalTripItem>,
        activeInviteCode: String?
    ): List<HistoricalTripItem> {
        val cleanActive = activeInviteCode?.trim()?.takeIf { it.isNotBlank() }
        return trips.map { item ->
            val isSameActive = cleanActive != null && item.inviteCode.equals(cleanActive, ignoreCase = true)
            if (item.status == "ACTIVE" && !isSameActive) {
                item.copy(status = "COMPLETED", isCompleted = true)
            } else {
                item
            }
        }
    }

    fun removeHistoryEntry(
        existing: List<HistoricalTripItem>,
        itemId: String
    ): List<HistoricalTripItem> {
        val removed = existing.filter { it.id == itemId }
        val newDismissedKeys = buildSet {
            addAll(loadDismissedHistoryKeys())
            itemId.trim().takeIf { it.isNotBlank() }?.let { add("id:$it") }
            removed.forEach { item ->
                item.id.trim().takeIf { it.isNotBlank() }?.let { add("id:$it") }
                item.inviteCode.trim().uppercase().takeIf { it.isNotBlank() }?.let { add("code:$it") }
            }
        }
        persistDismissedHistoryKeys(newDismissedKeys)
        return existing.filterNot { it.id == itemId }.also { persistRecentTrips(it) }
    }

    fun getOrCreateDeviceUserId(): String {
        val saved = PlatformStorage.getString(KEY_DEVICE_USER_ID)
        if (saved.isNotBlank()) return saved
        val generated = generateUuidV4()
        PlatformStorage.putString(KEY_DEVICE_USER_ID, generated)
        return generated
    }

    private fun generateUuidV4(): String {
        val bytes = ByteArray(16) { Random.nextInt(256).toByte() }
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") { b ->
            val v = b.toInt() and 0xFF
            val hi = (v ushr 4).toString(16)
            val lo = (v and 0x0F).toString(16)
            "$hi$lo"
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }
}

