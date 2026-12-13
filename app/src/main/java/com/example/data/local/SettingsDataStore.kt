package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "messenger_settings")

data class AppSettings(
    val firstName: String = "Я",
    val lastName: String = "",
    val username: String = "",
    val userBio: String = "",
    val accountRegistered: Boolean = false,
    val accountAuthenticated: Boolean = false,
    val passwordHash: String = "",
    val token: String = "",
    val verifiedNicks: Set<String> = emptySet(),
    val privLastSeen: String = "all", // "all" | "contacts" | "nobody"
    val privProfile: String = "all", // "all" | "contacts" | "nobody"
    val privGroups: String = "all", // "all" | "contacts"
    val passcode: String = "",
    val blockedUsers: List<String> = emptyList(),
    val secretDefaultSelfDestruct: Boolean = false,
    val userTheme: String = "dark", // "dark" | "light"
    val serverAddr: String = DEFAULT_SERVER,
    val netMode: Boolean = true,
    val bleMode: Boolean = false,
    val pollInterval: Int = 2000,
    val accentColor: String = "#5288C1",
    val fontSize: String = "md", // "sm" | "md" | "lg"
    val wallpaper: String = "0", // "0" | "1"
    val compactMode: Boolean = false,
    val bubbleRadius: String = "md", // "sm" | "md" | "lg"
    val notifyOn: Boolean = true,
    val notifyPreview: Boolean = true,
    val notifySound: Boolean = false,
    val sendOnEnter: Boolean = true,
    val saveDrafts: Boolean = true
) {
    val displayName: String
        get() = "$firstName $lastName".trim().ifEmpty { username.ifEmpty { "Я" } }

    val networkId: String
        get() = username.ifBlank { displayName }.trim().removePrefix("@")

    companion object {
        const val DEFAULT_SERVER = "http://slander127.x10.mx/mesa/api"
    }
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val FIRST_NAME = stringPreferencesKey("first_name")
        val LAST_NAME = stringPreferencesKey("last_name")
        val USERNAME = stringPreferencesKey("username")
        val LEGACY_USER_NAME = stringPreferencesKey("user_name")
        val USER_BIO = stringPreferencesKey("user_bio")
        val ACCOUNT_REGISTERED = booleanPreferencesKey("account_registered")
        val ACCOUNT_AUTHENTICATED = booleanPreferencesKey("account_authenticated")
        val PASSWORD_HASH = stringPreferencesKey("password_hash")
        val TOKEN = stringPreferencesKey("token")
        val VERIFIED_NICKS = stringPreferencesKey("verified_nicks")
        val PRIV_LAST_SEEN = stringPreferencesKey("priv_last_seen")
        val PRIV_PROFILE = stringPreferencesKey("priv_profile")
        val PRIV_GROUPS = stringPreferencesKey("priv_groups")
        val PASSCODE = stringPreferencesKey("passcode")
        val BLOCKED_USERS = stringPreferencesKey("blocked_users")
        val SECRET_DEFAULT_TTL = booleanPreferencesKey("secret_default_self_destruct")
        val USER_THEME = stringPreferencesKey("user_theme")
        val SERVER_ADDR = stringPreferencesKey("server_addr")
        val NET_MODE = booleanPreferencesKey("net_mode")
        val BLE_MODE = booleanPreferencesKey("ble_mode")
        val POLL_INTERVAL = intPreferencesKey("poll_interval")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val FONT_SIZE = stringPreferencesKey("font_size")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val COMPACT_MODE = booleanPreferencesKey("compact_mode")
        val BUBBLE_RADIUS = stringPreferencesKey("bubble_radius")
        val NOTIFY_ON = booleanPreferencesKey("notify_on")
        val NOTIFY_PREVIEW = booleanPreferencesKey("notify_preview")
        val NOTIFY_SOUND = booleanPreferencesKey("notify_sound")
        val SEND_ON_ENTER = booleanPreferencesKey("send_on_enter")
        val SAVE_DRAFTS = booleanPreferencesKey("save_drafts")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val legacy = prefs[Keys.LEGACY_USER_NAME]?.trim().orEmpty()
        val firstName = prefs[Keys.FIRST_NAME]?.takeIf { it.isNotBlank() }
            ?: legacy.split(" ", limit = 2).firstOrNull()?.takeIf { it.isNotBlank() }
            ?: "Я"
        val lastName = prefs[Keys.LAST_NAME]
            ?: legacy.split(" ", limit = 2).getOrNull(1).orEmpty()
        val username = (prefs[Keys.USERNAME] ?: if (legacy.isNotBlank() && legacy != "Я") legacy else "")
            .trim().removePrefix("@")

        val token = prefs[Keys.TOKEN] ?: ""
        val registered = (prefs[Keys.ACCOUNT_REGISTERED] ?: false) ||
            (username.isNotBlank() && Regex("^[a-zA-Z0-9_]{3,24}$").matches(username) && prefs[Keys.ACCOUNT_REGISTERED] == null)
        val authenticated = prefs[Keys.ACCOUNT_AUTHENTICATED] ?: (registered && token.isNotBlank())

        val verified = try {
            val arr = JSONArray(prefs[Keys.VERIFIED_NICKS] ?: "[]")
            List(arr.length()) { i -> arr.optString(i).lowercase() }.filter { it.isNotBlank() }.toSet()
        } catch (_: Exception) {
            emptySet()
        }

        val blocked = try {
            val arr = JSONArray(prefs[Keys.BLOCKED_USERS] ?: "[]")
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }

        val wp = prefs[Keys.WALLPAPER] ?: "0"

        AppSettings(
            firstName = firstName,
            lastName = lastName,
            username = username,
            userBio = prefs[Keys.USER_BIO] ?: "",
            accountRegistered = registered,
            accountAuthenticated = authenticated,
            passwordHash = prefs[Keys.PASSWORD_HASH] ?: "",
            token = token,
            verifiedNicks = verified,
            privLastSeen = prefs[Keys.PRIV_LAST_SEEN] ?: "all",
            privProfile = prefs[Keys.PRIV_PROFILE] ?: "all",
            privGroups = prefs[Keys.PRIV_GROUPS] ?: "all",
            passcode = prefs[Keys.PASSCODE] ?: "",
            blockedUsers = blocked,
            secretDefaultSelfDestruct = prefs[Keys.SECRET_DEFAULT_TTL] ?: false,
            userTheme = if (prefs[Keys.USER_THEME] == "light") "light" else "dark",
            serverAddr = prefs[Keys.SERVER_ADDR]
                ?.trim()
                ?.takeIf { it.isNotBlank() && it != "http://stopmalwareservice.pythonanywhere.com:80" }
                ?: AppSettings.DEFAULT_SERVER,
            netMode = prefs[Keys.NET_MODE] ?: true,
            bleMode = prefs[Keys.BLE_MODE] ?: false,
            pollInterval = (prefs[Keys.POLL_INTERVAL] ?: 2000).coerceIn(500, 60000),
            accentColor = prefs[Keys.ACCENT_COLOR] ?: "#5288C1",
            fontSize = prefs[Keys.FONT_SIZE] ?: "md",
            wallpaper = if (wp in listOf("0", "1")) wp else "0",
            compactMode = prefs[Keys.COMPACT_MODE] ?: false,
            bubbleRadius = prefs[Keys.BUBBLE_RADIUS] ?: "md",
            notifyOn = prefs[Keys.NOTIFY_ON] ?: true,
            notifyPreview = prefs[Keys.NOTIFY_PREVIEW] ?: true,
            notifySound = prefs[Keys.NOTIFY_SOUND] ?: false,
            sendOnEnter = prefs[Keys.SEND_ON_ENTER] ?: true,
            saveDrafts = prefs[Keys.SAVE_DRAFTS] ?: true
        )
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FIRST_NAME] = settings.firstName.trim().ifEmpty { "Я" }
            prefs[Keys.LAST_NAME] = settings.lastName.trim()
            val alreadyRegistered = prefs[Keys.ACCOUNT_REGISTERED] ?: settings.accountRegistered
            if (!alreadyRegistered) {
                prefs[Keys.USERNAME] = settings.username.trim().removePrefix("@")
            }
            prefs[Keys.USER_BIO] = settings.userBio.trim()
            prefs[Keys.PRIV_LAST_SEEN] = settings.privLastSeen
            prefs[Keys.PRIV_PROFILE] = settings.privProfile
            prefs[Keys.PRIV_GROUPS] = settings.privGroups
            prefs[Keys.PASSCODE] = settings.passcode.trim()
            prefs[Keys.BLOCKED_USERS] = JSONArray(settings.blockedUsers).toString()
            prefs[Keys.SECRET_DEFAULT_TTL] = settings.secretDefaultSelfDestruct
            prefs[Keys.USER_THEME] = if (settings.userTheme == "light") "light" else "dark"
            prefs[Keys.SERVER_ADDR] = settings.serverAddr.trim().ifEmpty { AppSettings.DEFAULT_SERVER }
            prefs[Keys.NET_MODE] = settings.netMode
            prefs[Keys.BLE_MODE] = settings.bleMode
            prefs[Keys.POLL_INTERVAL] = settings.pollInterval.coerceIn(500, 60000)
            prefs[Keys.ACCENT_COLOR] = settings.accentColor
            prefs[Keys.FONT_SIZE] = settings.fontSize
            prefs[Keys.WALLPAPER] = if (settings.wallpaper in listOf("0", "1")) settings.wallpaper else "0"
            prefs[Keys.COMPACT_MODE] = settings.compactMode
            prefs[Keys.BUBBLE_RADIUS] = settings.bubbleRadius
            prefs[Keys.NOTIFY_ON] = settings.notifyOn
            prefs[Keys.NOTIFY_PREVIEW] = settings.notifyPreview
            prefs[Keys.NOTIFY_SOUND] = settings.notifySound
            prefs[Keys.SEND_ON_ENTER] = settings.sendOnEnter
            prefs[Keys.SAVE_DRAFTS] = settings.saveDrafts
        }
    }

    suspend fun saveAuthSuccess(
        username: String,
        firstName: String? = null,
        lastName: String? = null,
        passwordHash: String? = null,
        token: String,
        authenticated: Boolean = true
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USERNAME] = username.trim().removePrefix("@")
            if (!firstName.isNullOrBlank()) prefs[Keys.FIRST_NAME] = firstName.trim()
            if (lastName != null) prefs[Keys.LAST_NAME] = lastName.trim()
            if (!passwordHash.isNullOrBlank()) prefs[Keys.PASSWORD_HASH] = passwordHash
            prefs[Keys.TOKEN] = token
            prefs[Keys.ACCOUNT_REGISTERED] = true
            prefs[Keys.ACCOUNT_AUTHENTICATED] = authenticated
            prefs[Keys.NET_MODE] = true
        }
    }

    suspend fun setAuthenticated(authenticated: Boolean, token: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCOUNT_AUTHENTICATED] = authenticated
            if (token != null) prefs[Keys.TOKEN] = token
        }
    }

    suspend fun logoutAccount() {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCOUNT_AUTHENTICATED] = false
            prefs[Keys.TOKEN] = ""
        }
    }

    suspend fun setVerifiedNick(nick: String, verified: Boolean) {
        val clean = nick.trim().removePrefix("@").lowercase()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = try {
                val arr = JSONArray(prefs[Keys.VERIFIED_NICKS] ?: "[]")
                List(arr.length()) { i -> arr.optString(i).lowercase() }.filter { it.isNotBlank() }.toMutableSet()
            } catch (_: Exception) {
                mutableSetOf()
            }
            val changed = if (verified) current.add(clean) else current.remove(clean)
            if (changed) {
                prefs[Keys.VERIFIED_NICKS] = JSONArray(current.sorted()).toString()
            }
        }
    }

    suspend fun toggleTheme() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.USER_THEME] ?: "dark"
            prefs[Keys.USER_THEME] = if (current == "dark") "light" else "dark"
        }
    }

    suspend fun setNetMode(enabled: Boolean, username: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NET_MODE] = enabled
            if (!username.isNullOrBlank() && !(prefs[Keys.ACCOUNT_REGISTERED] ?: false)) {
                val clean = username.trim().removePrefix("@")
                prefs[Keys.USERNAME] = clean
                if (prefs[Keys.FIRST_NAME].isNullOrBlank() || prefs[Keys.FIRST_NAME] == "Я") {
                    prefs[Keys.FIRST_NAME] = clean
                }
            }
        }
    }

    suspend fun setBleMode(enabled: Boolean, username: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BLE_MODE] = enabled
            if (!username.isNullOrBlank() && !(prefs[Keys.ACCOUNT_REGISTERED] ?: false)) {
                val clean = username.trim().removePrefix("@")
                prefs[Keys.USERNAME] = clean
                if (prefs[Keys.FIRST_NAME].isNullOrBlank() || prefs[Keys.FIRST_NAME] == "Я") {
                    prefs[Keys.FIRST_NAME] = clean
                }
            }
        }
    }

    suspend fun toggleBlockedUser(target: String) {
        val clean = target.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = try {
                val arr = JSONArray(prefs[Keys.BLOCKED_USERS] ?: "[]")
                MutableList(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }.toMutableList()
            } catch (_: Exception) {
                mutableListOf()
            }
            if (clean in current) current.remove(clean) else current.add(clean)
            prefs[Keys.BLOCKED_USERS] = JSONArray(current).toString()
        }
    }
}
