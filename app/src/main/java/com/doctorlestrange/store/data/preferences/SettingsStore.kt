package com.doctorlestrange.store.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.doctorlestrange.store.ui.theme.AppAccentPreset
import com.doctorlestrange.store.ui.theme.AppThemeMode
import com.doctorlestrange.store.ui.theme.CardDensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "doctorlestrange_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.MATERIAL_YOU,
    val accentPreset: AppAccentPreset = AppAccentPreset.COBALT,
    val cardDensity: CardDensity = CardDensity.COMFORTABLE,
    val startTab: String = "home",
    val showForks: Boolean = false,
    val showArchived: Boolean = false,
    val webViewKeepScreenOn: Boolean = true,
    val webViewShowHandle: Boolean = true,
    val webViewForceDark: Boolean = false,
    val cacheTtlMinutes: Int = 30,
    val githubToken: String = "",
    val verifyApkHash: Boolean = true,
    val requireApkHash: Boolean = false
)

class SettingsStore(private val context: Context) {
    private val bootPrefs = context.getSharedPreferences(BOOT_PREFS_NAME, Context.MODE_PRIVATE)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CARD_DENSITY = stringPreferencesKey("card_density")
        val START_TAB = stringPreferencesKey("start_tab")
        val SHOW_FORKS = booleanPreferencesKey("show_forks")
        val SHOW_ARCHIVED = booleanPreferencesKey("show_archived")
        val WV_KEEP_SCREEN_ON = booleanPreferencesKey("wv_keep_screen_on")
        val WV_SHOW_HANDLE = booleanPreferencesKey("wv_show_handle")
        val WV_FORCE_DARK = booleanPreferencesKey("wv_force_dark")
        val CACHE_TTL_MINUTES = intPreferencesKey("cache_ttl_minutes")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val VERIFY_APK_HASH = booleanPreferencesKey("verify_apk_hash")
        val REQUIRE_APK_HASH = booleanPreferencesKey("require_apk_hash")
    }

    val settings: Flow<UserSettings> = context.studioDataStore.data.map { prefs ->
        UserSettings(
            themeMode = AppThemeMode.fromId(prefs[Keys.THEME_MODE]),
            accentPreset = AppAccentPreset.fromId(prefs[Keys.ACCENT_PRESET]),
            cardDensity = CardDensity.fromId(prefs[Keys.CARD_DENSITY]),
            startTab = prefs[Keys.START_TAB] ?: "home",
            showForks = prefs[Keys.SHOW_FORKS] ?: false,
            showArchived = prefs[Keys.SHOW_ARCHIVED] ?: false,
            webViewKeepScreenOn = prefs[Keys.WV_KEEP_SCREEN_ON] ?: true,
            webViewShowHandle = prefs[Keys.WV_SHOW_HANDLE] ?: true,
            webViewForceDark = prefs[Keys.WV_FORCE_DARK] ?: false,
            cacheTtlMinutes = prefs[Keys.CACHE_TTL_MINUTES] ?: 30,
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            verifyApkHash = prefs[Keys.VERIFY_APK_HASH] ?: true,
            requireApkHash = prefs[Keys.REQUIRE_APK_HASH] ?: false
        )
    }

    /**
     * Reads only non-sensitive appearance/startup keys synchronously so frame 0 paints
     * with the user's saved theme, accent, and start tab instead of flashing defaults.
     */
    fun getBootUserSettings(): UserSettings {
        return UserSettings(
            themeMode = AppThemeMode.fromId(bootPrefs.getString(BOOT_THEME_MODE, null)),
            accentPreset = AppAccentPreset.fromId(bootPrefs.getString(BOOT_ACCENT_PRESET, null)),
            startTab = bootPrefs.getString(BOOT_START_TAB, null) ?: "home"
        )
    }

    fun syncBootPrefs(userSettings: UserSettings) {
        bootPrefs.edit()
            .putString(BOOT_THEME_MODE, userSettings.themeMode.id)
            .putString(BOOT_ACCENT_PRESET, userSettings.accentPreset.id)
            .putString(BOOT_START_TAB, userSettings.startTab)
            .apply()
    }

    suspend fun getCurrent(): UserSettings = settings.first()

    suspend fun setThemeMode(mode: AppThemeMode) {
        bootPrefs.edit().putString(BOOT_THEME_MODE, mode.id).apply()
        context.studioDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setAccentPreset(preset: AppAccentPreset) {
        bootPrefs.edit().putString(BOOT_ACCENT_PRESET, preset.id).apply()
        context.studioDataStore.edit { it[Keys.ACCENT_PRESET] = preset.id }
    }

    suspend fun setCardDensity(density: CardDensity) {
        context.studioDataStore.edit { it[Keys.CARD_DENSITY] = density.id }
    }

    suspend fun setStartTab(tab: String) {
        bootPrefs.edit().putString(BOOT_START_TAB, tab).apply()
        context.studioDataStore.edit { it[Keys.START_TAB] = tab }
    }

    companion object {
        private const val BOOT_PREFS_NAME = "doctorlestrange_theme_boot"
        private const val BOOT_THEME_MODE = "theme_mode"
        private const val BOOT_ACCENT_PRESET = "accent_preset"
        private const val BOOT_START_TAB = "start_tab"
    }

    suspend fun setShowForks(show: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_FORKS] = show }
    }

    suspend fun setShowArchived(show: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_ARCHIVED] = show }
    }

    suspend fun setWebViewKeepScreenOn(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.WV_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setWebViewShowHandle(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.WV_SHOW_HANDLE] = enabled }
    }

    suspend fun setWebViewForceDark(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.WV_FORCE_DARK] = enabled }
    }

    suspend fun setCacheTtlMinutes(minutes: Int) {
        context.studioDataStore.edit { it[Keys.CACHE_TTL_MINUTES] = minutes.coerceIn(5, 1440) }
    }

    suspend fun setGithubToken(token: String) {
        context.studioDataStore.edit { it[Keys.GITHUB_TOKEN] = token.trim() }
    }

    suspend fun setVerifyApkHash(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.VERIFY_APK_HASH] = enabled
            if (!enabled) prefs[Keys.REQUIRE_APK_HASH] = false
        }
    }

    suspend fun setRequireApkHash(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.REQUIRE_APK_HASH] = enabled
            if (enabled) prefs[Keys.VERIFY_APK_HASH] = true
        }
    }
}
