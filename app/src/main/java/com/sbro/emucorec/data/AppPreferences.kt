// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data

import com.sbro.emucorec.core.TvInterfaceMode
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import com.sbro.emucorec.core.PadRemapKeys
import com.sbro.emucorec.core.input.KeyboardMouseBindings
import com.sbro.emucorec.ui.theme.ThemeMode
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class AppLanguage(val storageValue: Int, val languageTag: String) {
    SYSTEM(0, ""),
    ENGLISH(1, "en"),
    RUSSIAN(2, "ru"),
    UKRAINIAN(3, "uk"),
    SPANISH(4, "es"),
    FRENCH(5, "fr"),
    GERMAN(6, "de"),
    PORTUGUESE(7, "pt"),
    CHINESE(8, "zh"),
    HINDI(9, "hi"),
    ITALIAN(10, "it"),
    TURKISH(11, "tr"),
    ARABIC(12, "ar"),
    CZECH(13, "cs"),
    POLISH(14, "pl"),
    JAPANESE(15, "ja"),
    KOREAN(16, "ko"),
    INDONESIAN(17, "id"),
    PERSIAN(18, "fa");

    companion object {
        fun fromStorageValue(value: Int): AppLanguage = entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

internal enum class CompanionDisplayMode(val storageValue: Int) {
    Dashboard(0), Info(1), Off(2), Gamepad(3), Touchpad(4), Saves(5), Monitor(6), Ambient(7);

    companion object {
        fun fromStorage(value: Int?): CompanionDisplayMode =
            entries.firstOrNull { it.storageValue == value } ?: Dashboard
    }
}

internal data class CompanionDisplaySettings(
    val mode: CompanionDisplayMode = CompanionDisplayMode.Dashboard,
    val showPerformance: Boolean = true,
    /** Touchpad drag gain in percent (50..200). */
    val touchpadSensitivity: Int = 100,
    /** Seconds without a touch before the second display dims; 0 keeps it lit. */
    val dimAfterSeconds: Int = 0,
    /** Move the game to the second display as soon as it starts. */
    val startOnSecondDisplay: Boolean = false,
    /** Keep the main screen's touch controls while the second display shows the gamepad. */
    val keepMainOverlay: Boolean = false
) {
    companion object {
        const val TOUCHPAD_MIN = 50
        const val TOUCHPAD_MAX = 200
        val DIM_CHOICES = listOf(0, 15, 30, 60, 120)
    }
}

class AppPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("emucorec_prefs", Context.MODE_PRIVATE)

    private val companionModeKey = "dual_screen_companion_display_mode"
    private val companionPerformanceKey = "dual_screen_companion_show_performance"
    private val companionTouchpadKey = "dual_screen_touchpad_sensitivity"
    private val companionDimKey = "dual_screen_dim_after_seconds"
    private val companionStartKey = "dual_screen_start_on_second"
    private val companionKeepOverlayKey = "dual_screen_keep_main_overlay"
    private val companionKeys = setOf(
        companionModeKey, companionPerformanceKey, companionTouchpadKey,
        companionDimKey, companionStartKey, companionKeepOverlayKey
    )

    internal val companionDisplaySettings: Flow<CompanionDisplaySettings>
        get() = callbackFlow {
            fun current() = CompanionDisplaySettings(
                mode = CompanionDisplayMode.fromStorage(prefs.getInt(companionModeKey, 0)),
                showPerformance = prefs.getBoolean(companionPerformanceKey, true),
                touchpadSensitivity = prefs.getInt(companionTouchpadKey, 100)
                    .coerceIn(CompanionDisplaySettings.TOUCHPAD_MIN, CompanionDisplaySettings.TOUCHPAD_MAX),
                dimAfterSeconds = prefs.getInt(companionDimKey, 0).coerceAtLeast(0),
                startOnSecondDisplay = prefs.getBoolean(companionStartKey, false),
                keepMainOverlay = prefs.getBoolean(companionKeepOverlayKey, false)
            )
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key in companionKeys) trySend(current())
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(current())
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    internal fun setCompanionDisplayMode(mode: CompanionDisplayMode) {
        prefs.edit { putInt(companionModeKey, mode.storageValue) }
    }

    internal fun setCompanionShowPerformance(enabled: Boolean) {
        prefs.edit { putBoolean(companionPerformanceKey, enabled) }
    }

    internal fun setCompanionTouchpadSensitivity(value: Int) {
        prefs.edit {
            putInt(companionTouchpadKey, value.coerceIn(CompanionDisplaySettings.TOUCHPAD_MIN, CompanionDisplaySettings.TOUCHPAD_MAX))
        }
    }

    internal fun setCompanionDimAfterSeconds(seconds: Int) {
        prefs.edit { putInt(companionDimKey, seconds.coerceAtLeast(0)) }
    }

    internal fun setCompanionStartOnSecondDisplay(enabled: Boolean) {
        prefs.edit { putBoolean(companionStartKey, enabled) }
    }

    internal fun setCompanionKeepMainOverlay(enabled: Boolean) {
        prefs.edit { putBoolean(companionKeepOverlayKey, enabled) }
    }

    /** Which miniature game (race, shooter or RPG) the help previews are drawn on. */
    val helpPreviewScene: Flow<String>
        get() = preferenceFlow(setOf(KEY_HELP_PREVIEW_SCENE)) { prefs.getString(KEY_HELP_PREVIEW_SCENE, null) ?: "race" }

    fun setHelpPreviewScene(scene: String) = prefs.edit { putString(KEY_HELP_PREVIEW_SCENE, scene) }

    var packagesFolderUri: String?
        get() = prefs.getString(KEY_PACKAGES_FOLDER_URI, null)
        set(value) = prefs.edit { putString(KEY_PACKAGES_FOLDER_URI, value) }

    var ps3StorageRootPath: String?
        get() = prefs.getString(KEY_PS3_STORAGE_ROOT_PATH, null)
        set(value) = prefs.edit {
            if (value == null) {
                remove(KEY_PS3_STORAGE_ROOT_PATH)
            } else {
                putString(KEY_PS3_STORAGE_ROOT_PATH, value)
            }
        }

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING_COMPLETED, value) }

    var lastCoreBinaryFingerprint: String?
        get() = prefs.getString(KEY_LAST_CORE_BINARY_FINGERPRINT, null)
        set(value) = prefs.edit { putString(KEY_LAST_CORE_BINARY_FINGERPRINT, value) }

    var themeMode: ThemeMode
        get() = when (prefs.getInt(KEY_THEME_MODE, 0)) {
            1 -> ThemeMode.LIGHT
            2 -> ThemeMode.DARK
            3 -> ThemeMode.NEON
            4 -> if (prefs.getString(KEY_THEME_PACKAGE_ID, null).isNullOrBlank()) ThemeMode.SYSTEM else ThemeMode.PACKAGE
            else -> ThemeMode.SYSTEM
        }
        set(value) {
            prefs.edit {
                putInt(
                    KEY_THEME_MODE,
                    when (value) {
                        ThemeMode.SYSTEM -> 0
                        ThemeMode.LIGHT -> 1
                        ThemeMode.DARK -> 2
                        ThemeMode.NEON -> 3
                        // Packages are applied through applyThemePackage(); keep the stored id.
                        ThemeMode.PACKAGE -> if (prefs.getString(KEY_THEME_PACKAGE_ID, null).isNullOrBlank()) 0 else 4
                    }
                )
            }
        }

    var tvInterfaceMode: TvInterfaceMode
        get() = TvInterfaceMode.fromPreference(prefs.getInt(KEY_TV_INTERFACE_MODE, 0))
        set(value) = prefs.edit { putInt(KEY_TV_INTERFACE_MODE, value.preferenceValue) }

    val tvInterfaceModeFlow: Flow<TvInterfaceMode>
        get() = callbackFlow {
            trySend(tvInterfaceMode)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_TV_INTERFACE_MODE || key == null) trySend(tvInterfaceMode)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    var homeSwipes: HomeSwipes
        get() {
            val usual = HomeSwipes()
            return HomeSwipes(
                on = prefs.getBoolean(KEY_HOME_SWIPES, usual.on),
                left = HomeSwipes.target(prefs.getString(KEY_HOME_SWIPE_LEFT, null), usual.left),
                right = HomeSwipes.target(prefs.getString(KEY_HOME_SWIPE_RIGHT, null), usual.right)
            )
        }
        set(value) = prefs.edit {
            putBoolean(KEY_HOME_SWIPES, value.on)
            putString(KEY_HOME_SWIPE_LEFT, value.left?.name ?: HomeSwipes.NOTHING)
            putString(KEY_HOME_SWIPE_RIGHT, value.right?.name ?: HomeSwipes.NOTHING)
        }

    val homeSwipesFlow: Flow<HomeSwipes>
        get() = callbackFlow {
            // Null after everything was cleared at once.
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key.startsWith(KEY_HOME_SWIPES)) trySend(homeSwipes)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(homeSwipes)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    val themeModeFlow: Flow<ThemeMode>
        get() = callbackFlow {
            trySend(themeMode)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_THEME_MODE || key == KEY_THEME_PACKAGE_ID) {
                    trySend(themeMode)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    /** Id of the applied theme package; meaningful only while [themeMode] is PACKAGE. */
    val themePackageId: String?
        get() = prefs.getString(KEY_THEME_PACKAGE_ID, null)?.takeIf(String::isNotBlank)

    val themePackageIdFlow: Flow<String?>
        get() = callbackFlow {
            trySend(themePackageId)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_THEME_PACKAGE_ID) {
                    trySend(themePackageId)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    /** Whether themes with an animated background animate it (on by default). */
    val liveThemeBackgrounds: Boolean get() = prefs.getBoolean(KEY_LIVE_THEME_BACKGROUNDS, true)
    val liveThemeBackgroundsFlow: Flow<Boolean> get() = preferenceFlow(setOf(KEY_LIVE_THEME_BACKGROUNDS)) { liveThemeBackgrounds }
    fun setLiveThemeBackgrounds(enabled: Boolean) = prefs.edit { putBoolean(KEY_LIVE_THEME_BACKGROUNDS, enabled) }

    /** Applies an installed theme package (the id is validated by the caller against the repository). */
    fun applyThemePackage(id: String) {
        prefs.edit {
            putString(KEY_THEME_PACKAGE_ID, id)
            putInt(KEY_THEME_MODE, 4)
        }
    }

    /** Called when an installed package is deleted: falls back to SYSTEM if it was applied. */
    fun clearThemePackage(id: String) {
        if (themePackageId != id) return
        prefs.edit {
            remove(KEY_THEME_PACKAGE_ID)
            if (prefs.getInt(KEY_THEME_MODE, 0) == 4) putInt(KEY_THEME_MODE, 0)
        }
    }

    /** Id of the applied Store controls skin pack (see data/store/StoreControlSkins), or null. */
    var touchControlSkinPack: String?
        get() = prefs.getString(KEY_TOUCH_CONTROL_SKIN_PACK, null)?.takeIf(String::isNotBlank)
        set(value) = prefs.edit {
            if (value.isNullOrBlank()) remove(KEY_TOUCH_CONTROL_SKIN_PACK) else putString(KEY_TOUCH_CONTROL_SKIN_PACK, value)
        }

    val touchControlSkinPackFlow: Flow<String?>
        get() = callbackFlow {
            trySend(touchControlSkinPack)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_TOUCH_CONTROL_SKIN_PACK) {
                    trySend(touchControlSkinPack)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    /** The options of the settings that were last found by the search, newest first. */
    var settingsFound: List<String>
        get() = prefs.getString(KEY_SETTINGS_FOUND, null).orEmpty().split('\n').filter { it.isNotEmpty() }
        set(value) = prefs.edit {
            if (value.isEmpty()) remove(KEY_SETTINGS_FOUND) else putString(KEY_SETTINGS_FOUND, value.joinToString("\n"))
        }

    /** The settings as tabs (0) or as a list of sections (1). */
    var settingsLook: Int
        get() = prefs.getInt(KEY_SETTINGS_LOOK, 0)
        set(value) = prefs.edit { putInt(KEY_SETTINGS_LOOK, value) }

    val settingsLookFlow: Flow<Int>
        get() = callbackFlow {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_SETTINGS_LOOK) trySend(settingsLook)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(settingsLook)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    var appLanguage: AppLanguage
        get() = AppLanguage.fromStorageValue(prefs.getInt(KEY_APP_LANGUAGE, AppLanguage.SYSTEM.storageValue))
        set(value) = prefs.edit { putInt(KEY_APP_LANGUAGE, value.storageValue) }

    var skippedUpdateTag: String?
        get() = prefs.getString(KEY_SKIPPED_UPDATE_TAG, null)
        set(value) = prefs.edit { putString(KEY_SKIPPED_UPDATE_TAG, value) }

    fun packagesFolderUriAsUri(): Uri? = packagesFolderUri?.let(Uri::parse)

    /**
     * Every choice of the user back to its default. What the setup gave (folders, the finished onboarding), the
     * games played last and the notices that were already shown are not settings: they stay.
     */
    fun resetSettings() {
        val reset = prefs.all.keys.filterNot(::survivesSettingsReset)
        prefs.edit { reset.forEach(::remove) }
    }

    fun applyAppLanguage() {
        val tag = if (appLanguage == AppLanguage.SYSTEM) "" else appLanguage.languageTag
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = appContext.getSystemService(LocaleManager::class.java)
            manager?.applicationLocales = if (tag.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
        } else {
            val locales = if (tag.isEmpty()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun setPackagesFolder(context: Context, uri: Uri) {
        val resolver = context.contentResolver
        val previous = packagesFolderUriAsUri()
        if (previous != null && previous != uri) {
            releasePersistedPermission(resolver, previous)
        }
        runCatching {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        packagesFolderUri = uri.toString()
    }

    fun clearPackagesFolder(context: Context) {
        packagesFolderUriAsUri()?.let { releasePersistedPermission(context.contentResolver, it) }
        packagesFolderUri = null
    }

    fun packagesFolderDisplayName(context: Context): String? {
        val uri = packagesFolderUriAsUri() ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast(':')
            ?: uri.toString()
    }

    private fun releasePersistedPermission(
        resolver: android.content.ContentResolver,
        uri: Uri
    ) {
        runCatching {
            resolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }

    var showEmulationQuickBar: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EMULATION_QUICK_BAR, false)
        set(value) = prefs.edit { putBoolean(KEY_SHOW_EMULATION_QUICK_BAR, value) }

    val showEmulationQuickBarFlow: Flow<Boolean>
        get() = callbackFlow {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_SHOW_EMULATION_QUICK_BAR) trySend(showEmulationQuickBar)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(showEmulationQuickBar)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    val keepScreenOnFlow: Flow<Boolean>
        get() = callbackFlow {
            trySend(keepScreenOn)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_KEEP_SCREEN_ON) {
                    trySend(keepScreenOn)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    /** Emits [read] now and again whenever one of [keys] changes. */
    private fun <T> preferenceFlow(keys: Set<String>, read: () -> T): Flow<T> = callbackFlow {
        trySend(read())
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in keys) trySend(read())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    // Game-menu edge handle and its quick-actions dock.
    val gameMenuEdgeHandle: Boolean get() = prefs.getBoolean(KEY_GAME_MENU_EDGE_HANDLE, true)
    val gameMenuEdgeHandleFlow: Flow<Boolean> get() = preferenceFlow(setOf(KEY_GAME_MENU_EDGE_HANDLE)) { gameMenuEdgeHandle }
    fun setGameMenuEdgeHandle(enabled: Boolean) = prefs.edit { putBoolean(KEY_GAME_MENU_EDGE_HANDLE, enabled) }

    val gameMenuHandleStyle: Int
        get() = prefs.getInt(KEY_GAME_MENU_HANDLE_STYLE, GAME_MENU_HANDLE_STYLE_PILL)
            .takeIf { it in 0 until GAME_MENU_HANDLE_STYLE_COUNT } ?: GAME_MENU_HANDLE_STYLE_PILL
    val gameMenuHandleStyleFlow: Flow<Int> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_STYLE)) { gameMenuHandleStyle }
    fun setGameMenuHandleStyle(style: Int) = prefs.edit {
        putInt(KEY_GAME_MENU_HANDLE_STYLE, style.coerceIn(0, GAME_MENU_HANDLE_STYLE_COUNT - 1))
    }

    val gameMenuHandleSize: Int
        get() = prefs.getInt(KEY_GAME_MENU_HANDLE_SIZE, DEFAULT_GAME_MENU_HANDLE_SIZE)
            .coerceIn(MIN_GAME_MENU_HANDLE_SIZE, MAX_GAME_MENU_HANDLE_SIZE)
    val gameMenuHandleSizeFlow: Flow<Int> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_SIZE)) { gameMenuHandleSize }
    fun setGameMenuHandleSize(percent: Int) = prefs.edit {
        putInt(KEY_GAME_MENU_HANDLE_SIZE, percent.coerceIn(MIN_GAME_MENU_HANDLE_SIZE, MAX_GAME_MENU_HANDLE_SIZE))
    }

    val gameMenuHandleOpacity: Int
        get() = prefs.getInt(KEY_GAME_MENU_HANDLE_OPACITY, DEFAULT_GAME_MENU_HANDLE_OPACITY)
            .coerceIn(MIN_GAME_MENU_HANDLE_OPACITY, MAX_GAME_MENU_HANDLE_OPACITY)
    val gameMenuHandleOpacityFlow: Flow<Int> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_OPACITY)) { gameMenuHandleOpacity }
    fun setGameMenuHandleOpacity(percent: Int) = prefs.edit {
        putInt(KEY_GAME_MENU_HANDLE_OPACITY, percent.coerceIn(MIN_GAME_MENU_HANDLE_OPACITY, MAX_GAME_MENU_HANDLE_OPACITY))
    }

    val gameMenuHandleLeft: Boolean get() = prefs.getBoolean(KEY_GAME_MENU_HANDLE_LEFT, false)
    val gameMenuHandleLeftFlow: Flow<Boolean> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_LEFT)) { gameMenuHandleLeft }
    fun setGameMenuHandleLeft(left: Boolean) = prefs.edit { putBoolean(KEY_GAME_MENU_HANDLE_LEFT, left) }

    val gameMenuHandlePosition: Float
        get() = prefs.getFloat(KEY_GAME_MENU_HANDLE_POSITION, DEFAULT_GAME_MENU_HANDLE_POSITION)
            .takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: DEFAULT_GAME_MENU_HANDLE_POSITION
    val gameMenuHandlePositionFlow: Flow<Float> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_POSITION)) { gameMenuHandlePosition }
    fun setGameMenuHandlePosition(fraction: Float) = prefs.edit {
        putFloat(KEY_GAME_MENU_HANDLE_POSITION, fraction.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: DEFAULT_GAME_MENU_HANDLE_POSITION)
    }

    val gameMenuHandleGestures: Int
        get() = prefs.getInt(KEY_GAME_MENU_HANDLE_GESTURES, GAME_MENU_HANDLE_GESTURES_TAP_DOCK)
            .coerceIn(GAME_MENU_HANDLE_GESTURES_TAP_DOCK, GAME_MENU_HANDLE_GESTURES_DOCK_ONLY)
    val gameMenuHandleGesturesFlow: Flow<Int> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_GESTURES)) { gameMenuHandleGestures }
    fun setGameMenuHandleGestures(mode: Int) = prefs.edit {
        putInt(KEY_GAME_MENU_HANDLE_GESTURES, mode.coerceIn(GAME_MENU_HANDLE_GESTURES_TAP_DOCK, GAME_MENU_HANDLE_GESTURES_DOCK_ONLY))
    }

    val quickDockActions: List<QuickDockEntry> get() = QuickDockConfig.parse(prefs.getString(KEY_QUICK_DOCK_ACTIONS, null))
    val quickDockActionsFlow: Flow<List<QuickDockEntry>> get() = preferenceFlow(setOf(KEY_QUICK_DOCK_ACTIONS)) { quickDockActions }
    fun setQuickDockActions(entries: List<QuickDockEntry>) = prefs.edit {
        putString(KEY_QUICK_DOCK_ACTIONS, QuickDockConfig.serialize(entries))
    }

    /** Saved game-menu animation choice: a built-in key or `store:<id>` (see [GameMenuMotions]). */
    val gameMenuMotionChoice: String get() = prefs.getString(KEY_GAME_MENU_MOTION, null) ?: GameMenuMotions.DEFAULT
    val gameMenuMotionChoiceFlow: Flow<String> get() = preferenceFlow(setOf(KEY_GAME_MENU_MOTION)) { gameMenuMotionChoice }

    /** The animation the game menu opens and closes with. A Store animation is read from the copy saved when it was applied. */
    val gameMenuMotion: GameMenuMotionSpec
        get() = GameMenuMotions.resolve(prefs.getString(KEY_GAME_MENU_MOTION, null), prefs.getString(KEY_GAME_MENU_MOTION_JSON, null))
    val gameMenuMotionFlow: Flow<GameMenuMotionSpec>
        get() = preferenceFlow(setOf(KEY_GAME_MENU_MOTION, KEY_GAME_MENU_MOTION_JSON)) { gameMenuMotion }

    /** Selects a built-in game-menu animation; unknown keys fall back to the default. */
    fun setGameMenuMotionBuiltIn(key: String) = prefs.edit {
        putString(KEY_GAME_MENU_MOTION, key.takeIf(GameMenuMotions::isBuiltIn) ?: GameMenuMotions.DEFAULT)
        remove(KEY_GAME_MENU_MOTION_JSON)
    }

    /** Applies a Store animation; its description is saved too, so it keeps working from a backup. */
    fun setGameMenuMotionFromStore(id: String, spec: GameMenuMotionSpec) = prefs.edit {
        putString(KEY_GAME_MENU_MOTION, GameMenuMotions.STORE_PREFIX + id)
        putString(KEY_GAME_MENU_MOTION_JSON, GameMenuMotions.encode(spec))
    }

    /** Installed Store handle skin drawn instead of the built-in handle style, or null. */
    val gameMenuHandleSkin: String? get() = prefs.getString(KEY_GAME_MENU_HANDLE_SKIN, null)?.takeIf(String::isNotBlank)
    val gameMenuHandleSkinFlow: Flow<String?> get() = preferenceFlow(setOf(KEY_GAME_MENU_HANDLE_SKIN)) { gameMenuHandleSkin }

    /** Selects a Store handle skin, or null for the built-in style. */
    fun setGameMenuHandleSkin(id: String?) = prefs.edit {
        if (id.isNullOrBlank()) remove(KEY_GAME_MENU_HANDLE_SKIN) else putString(KEY_GAME_MENU_HANDLE_SKIN, id)
    }

    // Gamepad hotkeys: hold Select and press a partner button.
    val gamepadHotkeysEnabled: Boolean get() = prefs.getBoolean(KEY_GAMEPAD_HOTKEYS_ENABLED, false)
    val gamepadHotkeysEnabledFlow: Flow<Boolean> get() = preferenceFlow(setOf(KEY_GAMEPAD_HOTKEYS_ENABLED)) { gamepadHotkeysEnabled }
    fun setGamepadHotkeysEnabled(enabled: Boolean) = prefs.edit { putBoolean(KEY_GAMEPAD_HOTKEYS_ENABLED, enabled) }

    /** Hotkey action -> partner button (a [PadRemapKeys] button id). */
    val gamepadHotkeys: Map<String, String> get() = decodeHotkeys(prefs.getString(KEY_GAMEPAD_HOTKEYS, null))
    val gamepadHotkeysFlow: Flow<Map<String, String>> get() = preferenceFlow(setOf(KEY_GAMEPAD_HOTKEYS)) { gamepadHotkeys }

    /** Sets one action's partner; null turns the action off. A partner already used elsewhere moves here. */
    fun setGamepadHotkey(action: String, partner: String?) {
        if (action !in HOTKEY_ACTIONS) return
        val current = gamepadHotkeys.toMutableMap()
        if (partner == null) {
            current.remove(action)
        } else {
            current.entries.removeAll { it.value == partner }
            current[action] = partner
        }
        prefs.edit { putString(KEY_GAMEPAD_HOTKEYS, encodeHotkeys(current)) }
    }

    /** Portable snapshot of the game-menu handle, dock and hotkey settings for backups. */
    fun exportInterfaceJson(): org.json.JSONObject = org.json.JSONObject()
        .put("gameMenuEdgeHandle", gameMenuEdgeHandle)
        .put("gameMenuHandleStyle", gameMenuHandleStyle)
        .put("gameMenuHandleSize", gameMenuHandleSize)
        .put("gameMenuHandleOpacity", gameMenuHandleOpacity)
        .put("gameMenuHandleLeft", gameMenuHandleLeft)
        .put("gameMenuHandlePosition", gameMenuHandlePosition.toDouble())
        .put("gameMenuHandleGestures", gameMenuHandleGestures)
        .put("quickDockActions", QuickDockConfig.serialize(quickDockActions))
        .put("gameMenuMotion", gameMenuMotionChoice)
        .put("gameMenuMotionJson", prefs.getString(KEY_GAME_MENU_MOTION_JSON, null))
        .put("gameMenuHandleSkin", gameMenuHandleSkin)
        .put("liveThemeBackgrounds", liveThemeBackgrounds)
        .put("gamepadHotkeysEnabled", gamepadHotkeysEnabled)
        .put("gamepadHotkeys", encodeHotkeys(gamepadHotkeys))
        .put("keepScreenOn", keepScreenOn)
        .put("showEmulationQuickBar", showEmulationQuickBar)
        .put("settingsLook", settingsLook)
        .put("homeSwipes", homeSwipes.on)
        .put("homeSwipeLeft", homeSwipes.left?.name ?: HomeSwipes.NOTHING)
        .put("homeSwipeRight", homeSwipes.right?.name ?: HomeSwipes.NOTHING)
        .put("helpPreviewScene", prefs.getString(KEY_HELP_PREVIEW_SCENE, null) ?: "race")
        .put(
            "companionDisplay",
            org.json.JSONObject()
                .put("mode", prefs.getInt(companionModeKey, 0))
                .put("showPerformance", prefs.getBoolean(companionPerformanceKey, true))
                .put("touchpadSensitivity", prefs.getInt(companionTouchpadKey, 100))
                .put("dimAfterSeconds", prefs.getInt(companionDimKey, 0))
                .put("startOnSecondDisplay", prefs.getBoolean(companionStartKey, false))
                .put("keepMainOverlay", prefs.getBoolean(companionKeepOverlayKey, false))
        )

    fun restoreInterfaceJson(json: org.json.JSONObject) {
        if (json.has("gameMenuEdgeHandle")) setGameMenuEdgeHandle(json.optBoolean("gameMenuEdgeHandle", true))
        if (json.has("gameMenuHandleStyle")) setGameMenuHandleStyle(json.optInt("gameMenuHandleStyle", GAME_MENU_HANDLE_STYLE_PILL))
        if (json.has("gameMenuHandleSize")) setGameMenuHandleSize(json.optInt("gameMenuHandleSize", DEFAULT_GAME_MENU_HANDLE_SIZE))
        if (json.has("gameMenuHandleOpacity")) setGameMenuHandleOpacity(json.optInt("gameMenuHandleOpacity", DEFAULT_GAME_MENU_HANDLE_OPACITY))
        if (json.has("gameMenuHandleLeft")) setGameMenuHandleLeft(json.optBoolean("gameMenuHandleLeft", false))
        if (json.has("gameMenuHandlePosition")) {
            setGameMenuHandlePosition(json.optDouble("gameMenuHandlePosition", DEFAULT_GAME_MENU_HANDLE_POSITION.toDouble()).toFloat())
        }
        if (json.has("gameMenuHandleGestures")) setGameMenuHandleGestures(json.optInt("gameMenuHandleGestures", GAME_MENU_HANDLE_GESTURES_TAP_DOCK))
        if (json.has("quickDockActions")) setQuickDockActions(QuickDockConfig.parse(json.optString("quickDockActions")))
        // Backups made before these settings existed have no "gameMenuMotion" and leave them alone.
        if (json.has("gameMenuMotion")) {
            val importedMotion = json.optString("gameMenuMotion", GameMenuMotions.DEFAULT)
            val importedMotionJson = json.optString("gameMenuMotionJson").takeIf { it.isNotBlank() && it != "null" }
            if (GameMenuMotions.storeId(importedMotion) != null && GameMenuMotions.parse(importedMotionJson) != null) {
                prefs.edit {
                    putString(KEY_GAME_MENU_MOTION, importedMotion)
                    putString(KEY_GAME_MENU_MOTION_JSON, importedMotionJson)
                }
            } else {
                setGameMenuMotionBuiltIn(importedMotion)
            }
            setGameMenuHandleSkin(json.optString("gameMenuHandleSkin").takeIf { it.isNotBlank() && it != "null" && it.length <= 48 })
        }
        if (json.has("gamepadHotkeysEnabled")) setGamepadHotkeysEnabled(json.optBoolean("gamepadHotkeysEnabled", false))
        if (json.has("gamepadHotkeys")) {
            prefs.edit { putString(KEY_GAMEPAD_HOTKEYS, encodeHotkeys(decodeHotkeys(json.optString("gamepadHotkeys")))) }
        }
        if (json.has("liveThemeBackgrounds")) setLiveThemeBackgrounds(json.optBoolean("liveThemeBackgrounds", true))
        if (json.has("keepScreenOn")) keepScreenOn = json.optBoolean("keepScreenOn", true)
        if (json.has("helpPreviewScene")) setHelpPreviewScene(json.optString("helpPreviewScene", "race"))
        json.optJSONObject("companionDisplay")?.let { companion ->
            setCompanionDisplayMode(CompanionDisplayMode.fromStorage(companion.optInt("mode")))
            setCompanionShowPerformance(companion.optBoolean("showPerformance", true))
            setCompanionTouchpadSensitivity(companion.optInt("touchpadSensitivity", 100))
            setCompanionDimAfterSeconds(companion.optInt("dimAfterSeconds", 0))
            setCompanionStartOnSecondDisplay(companion.optBoolean("startOnSecondDisplay", false))
            setCompanionKeepMainOverlay(companion.optBoolean("keepMainOverlay", false))
        }
        if (json.has("showEmulationQuickBar")) showEmulationQuickBar = json.optBoolean("showEmulationQuickBar", false)
        if (json.has("settingsLook")) settingsLook = json.optInt("settingsLook", 0)
        if (json.has("homeSwipes")) {
            val usual = HomeSwipes()
            homeSwipes = HomeSwipes(
                on = json.optBoolean("homeSwipes", usual.on),
                left = HomeSwipes.target(json.optString("homeSwipeLeft"), usual.left),
                right = HomeSwipes.target(json.optString("homeSwipeRight"), usual.right)
            )
        }
    }

    var gameDirectories: Set<String>
        get() = prefs.getStringSet(KEY_GAME_DIRECTORIES, emptySet()) ?: emptySet()
        set(value) = prefs.edit { putStringSet(KEY_GAME_DIRECTORIES, value) }

    fun addGameDirectory(pathOrUri: String) {
        val current = gameDirectories.toMutableSet()
        current.add(pathOrUri)
        gameDirectories = current
    }

    fun removeGameDirectory(pathOrUri: String) {
        val current = gameDirectories.toMutableSet()
        current.remove(pathOrUri)
        gameDirectories = current
    }

    val keyboardMouseSettings: KeyboardMouseSettings
        get() = KeyboardMouseSettings(
            keyboardEnabled = prefs.getBoolean(KEY_KEYBOARD_ENABLED, true),
            mouseEnabled = prefs.getBoolean(KEY_MOUSE_ENABLED, true),
            keyboardTargetPad = prefs.getInt(KEY_KEYBOARD_TARGET_PAD, 0).coerceIn(0, 1),
            mouseTargetPad = prefs.getInt(KEY_MOUSE_TARGET_PAD, 0).coerceIn(0, 1),
            keyboardBindingsByPad = decodeBindings(prefs.getString(KEY_KEYBOARD_BINDINGS, null)),
            mouseBindingsByPad = decodeBindings(prefs.getString(KEY_MOUSE_BINDINGS, null)),
            mouseAimMode = prefs.getInt(KEY_MOUSE_AIM_MODE, MOUSE_AIM_OFF)
                .coerceIn(MOUSE_AIM_OFF, MOUSE_AIM_LEFT_STICK),
            mouseSensitivity = prefs.getInt(KEY_MOUSE_SENSITIVITY, DEFAULT_MOUSE_SENSITIVITY)
                .coerceIn(MOUSE_SENSITIVITY_MIN, MOUSE_SENSITIVITY_MAX),
            mouseVerticalSensitivity = prefs.getInt(
                KEY_MOUSE_VERTICAL_SENSITIVITY,
                DEFAULT_MOUSE_VERTICAL_SENSITIVITY
            ).coerceIn(MOUSE_VERTICAL_SENSITIVITY_MIN, MOUSE_VERTICAL_SENSITIVITY_MAX),
            mouseSmoothing = prefs.getInt(KEY_MOUSE_SMOOTHING, DEFAULT_MOUSE_SMOOTHING)
                .coerceIn(MOUSE_SMOOTHING_MIN, MOUSE_SMOOTHING_MAX),
            mouseAimDeadzone = prefs.getInt(KEY_MOUSE_AIM_DEADZONE, DEFAULT_MOUSE_DEADZONE)
                .coerceIn(MOUSE_DEADZONE_MIN, MOUSE_DEADZONE_MAX),
            mouseInvertX = prefs.getBoolean(KEY_MOUSE_INVERT_X, false),
            mouseInvertY = prefs.getBoolean(KEY_MOUSE_INVERT_Y, false),
            mouseCaptureCursor = prefs.getBoolean(KEY_MOUSE_CAPTURE_CURSOR, true),
            mouseLeftHanded = prefs.getBoolean(KEY_MOUSE_LEFT_HANDED, false),
            mouseWheelMode = prefs.getInt(KEY_MOUSE_WHEEL_MODE, MOUSE_WHEEL_OFF)
                .coerceIn(MOUSE_WHEEL_OFF, MOUSE_WHEEL_SHOULDERS),
            mouseWheelPulseMs = prefs.getInt(
                KEY_MOUSE_WHEEL_PULSE_MS,
                DEFAULT_MOUSE_WHEEL_PULSE_MS
            ).coerceIn(MOUSE_WHEEL_PULSE_MIN_MS, MOUSE_WHEEL_PULSE_MAX_MS)
        )

    val keyboardMouseSettingsFlow: Flow<KeyboardMouseSettings>
        get() = callbackFlow {
            trySend(keyboardMouseSettings)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key != null && key in KEYBOARD_MOUSE_KEYS) {
                    trySend(keyboardMouseSettings)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    fun setKeyboardMouseSettings(settings: KeyboardMouseSettings) {
        prefs.edit {
            putBoolean(KEY_KEYBOARD_ENABLED, settings.keyboardEnabled)
            putBoolean(KEY_MOUSE_ENABLED, settings.mouseEnabled)
            putInt(KEY_KEYBOARD_TARGET_PAD, settings.keyboardTargetPad.coerceIn(0, 1))
            putInt(KEY_MOUSE_TARGET_PAD, settings.mouseTargetPad.coerceIn(0, 1))
            putString(
                KEY_KEYBOARD_BINDINGS,
                encodeBindings(settings.keyboardBindingsByPad)
            )
            putString(KEY_MOUSE_BINDINGS, encodeBindings(settings.mouseBindingsByPad))
            putInt(
                KEY_MOUSE_AIM_MODE,
                settings.mouseAimMode.coerceIn(MOUSE_AIM_OFF, MOUSE_AIM_LEFT_STICK)
            )
            putInt(
                KEY_MOUSE_SENSITIVITY,
                settings.mouseSensitivity.coerceIn(MOUSE_SENSITIVITY_MIN, MOUSE_SENSITIVITY_MAX)
            )
            putInt(
                KEY_MOUSE_VERTICAL_SENSITIVITY,
                settings.mouseVerticalSensitivity.coerceIn(
                    MOUSE_VERTICAL_SENSITIVITY_MIN,
                    MOUSE_VERTICAL_SENSITIVITY_MAX
                )
            )
            putInt(
                KEY_MOUSE_SMOOTHING,
                settings.mouseSmoothing.coerceIn(MOUSE_SMOOTHING_MIN, MOUSE_SMOOTHING_MAX)
            )
            putInt(
                KEY_MOUSE_AIM_DEADZONE,
                settings.mouseAimDeadzone.coerceIn(MOUSE_DEADZONE_MIN, MOUSE_DEADZONE_MAX)
            )
            putBoolean(KEY_MOUSE_INVERT_X, settings.mouseInvertX)
            putBoolean(KEY_MOUSE_INVERT_Y, settings.mouseInvertY)
            putBoolean(KEY_MOUSE_CAPTURE_CURSOR, settings.mouseCaptureCursor)
            putBoolean(KEY_MOUSE_LEFT_HANDED, settings.mouseLeftHanded)
            putInt(
                KEY_MOUSE_WHEEL_MODE,
                settings.mouseWheelMode.coerceIn(MOUSE_WHEEL_OFF, MOUSE_WHEEL_SHOULDERS)
            )
            putInt(
                KEY_MOUSE_WHEEL_PULSE_MS,
                settings.mouseWheelPulseMs.coerceIn(
                    MOUSE_WHEEL_PULSE_MIN_MS,
                    MOUSE_WHEEL_PULSE_MAX_MS
                )
            )
        }
    }

    private fun encodeBindings(bindingsByPad: Map<Int, Map<String, Int>>): String {
        return org.json.JSONObject().apply {
            bindingsByPad.toSortedMap().forEach { (padIndex, bindings) ->
                if (bindings.isEmpty()) return@forEach
                put(
                    padIndex.toString(),
                    org.json.JSONObject().apply {
                        bindings.toSortedMap().forEach { (actionId, code) -> put(actionId, code) }
                    }
                )
            }
        }.toString()
    }

    private fun decodeBindings(raw: String?): Map<Int, Map<String, Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { org.json.JSONObject(raw) }.getOrNull()?.let { json ->
            buildMap {
                json.keys().forEach { padKey ->
                    val padIndex = padKey.toIntOrNull()?.coerceIn(0, 1) ?: return@forEach
                    val padObject = json.optJSONObject(padKey) ?: return@forEach
                    val bindings = buildMap {
                        padObject.keys().forEach { actionId ->
                            val code = padObject.optInt(actionId, Int.MIN_VALUE)
                            if (code != Int.MIN_VALUE) put(actionId, code)
                        }
                    }
                    if (bindings.isNotEmpty()) put(padIndex, bindings)
                }
            }
        }.orEmpty()
    }

    companion object {
        const val DEFAULT_MOUSE_SENSITIVITY = KeyboardMouseBindings.DEFAULT_MOUSE_SENSITIVITY
        const val MOUSE_SENSITIVITY_MIN = KeyboardMouseBindings.MOUSE_SENSITIVITY_MIN
        const val MOUSE_SENSITIVITY_MAX = KeyboardMouseBindings.MOUSE_SENSITIVITY_MAX
        const val DEFAULT_MOUSE_VERTICAL_SENSITIVITY =
            KeyboardMouseBindings.DEFAULT_MOUSE_VERTICAL_SENSITIVITY
        const val MOUSE_VERTICAL_SENSITIVITY_MIN =
            KeyboardMouseBindings.MOUSE_VERTICAL_SENSITIVITY_MIN
        const val MOUSE_VERTICAL_SENSITIVITY_MAX =
            KeyboardMouseBindings.MOUSE_VERTICAL_SENSITIVITY_MAX
        const val DEFAULT_MOUSE_SMOOTHING = 0
        const val MOUSE_SMOOTHING_MIN = 0
        const val MOUSE_SMOOTHING_MAX = 90
        const val DEFAULT_MOUSE_DEADZONE = KeyboardMouseBindings.DEFAULT_MOUSE_DEADZONE
        const val MOUSE_DEADZONE_MIN = KeyboardMouseBindings.MOUSE_DEADZONE_MIN
        const val MOUSE_DEADZONE_MAX = KeyboardMouseBindings.MOUSE_DEADZONE_MAX
        const val DEFAULT_MOUSE_WHEEL_PULSE_MS =
            KeyboardMouseBindings.DEFAULT_MOUSE_WHEEL_PULSE_MS
        const val MOUSE_WHEEL_PULSE_MIN_MS = KeyboardMouseBindings.MOUSE_WHEEL_PULSE_MIN_MS
        const val MOUSE_WHEEL_PULSE_MAX_MS = KeyboardMouseBindings.MOUSE_WHEEL_PULSE_MAX_MS
        const val MOUSE_AIM_OFF = KeyboardMouseBindings.MOUSE_AIM_OFF
        const val MOUSE_AIM_RIGHT_STICK = KeyboardMouseBindings.MOUSE_AIM_RIGHT_STICK
        const val MOUSE_AIM_LEFT_STICK = KeyboardMouseBindings.MOUSE_AIM_LEFT_STICK
        const val MOUSE_WHEEL_OFF = KeyboardMouseBindings.MOUSE_WHEEL_OFF
        const val MOUSE_WHEEL_DPAD = KeyboardMouseBindings.MOUSE_WHEEL_DPAD
        const val MOUSE_WHEEL_TRIGGERS = KeyboardMouseBindings.MOUSE_WHEEL_TRIGGERS
        const val MOUSE_WHEEL_LEFT_STICK = KeyboardMouseBindings.MOUSE_WHEEL_LEFT_STICK
        const val MOUSE_WHEEL_RIGHT_STICK = KeyboardMouseBindings.MOUSE_WHEEL_RIGHT_STICK
        const val MOUSE_WHEEL_SHOULDERS = KeyboardMouseBindings.MOUSE_WHEEL_SHOULDERS

        const val GAME_MENU_HANDLE_STYLE_PILL = 0
        const val GAME_MENU_HANDLE_STYLE_GLASS = 1
        const val GAME_MENU_HANDLE_STYLE_NEON = 2
        const val GAME_MENU_HANDLE_STYLE_TAB = 3
        const val GAME_MENU_HANDLE_STYLE_DOTS = 4
        const val GAME_MENU_HANDLE_STYLE_COUNT = 5
        /** Which edge-handle gesture opens what: tap → quick actions and pull → menu, swapped, or one only. */
        const val GAME_MENU_HANDLE_GESTURES_TAP_DOCK = 0
        const val GAME_MENU_HANDLE_GESTURES_PULL_DOCK = 1
        const val GAME_MENU_HANDLE_GESTURES_MENU_ONLY = 2
        const val GAME_MENU_HANDLE_GESTURES_DOCK_ONLY = 3
        const val DEFAULT_GAME_MENU_HANDLE_SIZE = 100
        const val MIN_GAME_MENU_HANDLE_SIZE = 60
        const val MAX_GAME_MENU_HANDLE_SIZE = 160
        const val DEFAULT_GAME_MENU_HANDLE_OPACITY = 45
        const val MIN_GAME_MENU_HANDLE_OPACITY = 15
        const val MAX_GAME_MENU_HANDLE_OPACITY = 100
        /** Vertical centre of the handle as a fraction of the screen height (0 top, 1 bottom). */
        const val DEFAULT_GAME_MENU_HANDLE_POSITION = 0.28f

        const val HOTKEY_QUICK_SAVE = "quick_save"
        const val HOTKEY_QUICK_LOAD = "quick_load"
        const val HOTKEY_PAUSE = "pause"
        const val HOTKEY_OPEN_MENU = "open_menu"
        const val HOTKEY_OPEN_GUIDE = "open_guide"
        val HOTKEY_ACTIONS = listOf(HOTKEY_QUICK_SAVE, HOTKEY_QUICK_LOAD, HOTKEY_PAUSE, HOTKEY_OPEN_MENU, HOTKEY_OPEN_GUIDE)
        /** Select + partner defaults. */
        val DEFAULT_HOTKEYS: Map<String, String> = mapOf(
            HOTKEY_QUICK_SAVE to PadRemapKeys.R1,
            HOTKEY_QUICK_LOAD to PadRemapKeys.L1,
            HOTKEY_PAUSE to PadRemapKeys.SQUARE,
            HOTKEY_OPEN_MENU to PadRemapKeys.START,
            HOTKEY_OPEN_GUIDE to PadRemapKeys.TRIANGLE,
        )

        /** "action:key,action:key"; null = defaults. Unknown actions and keys are dropped. */
        internal fun decodeHotkeys(raw: String?): Map<String, String> {
            if (raw == null) return DEFAULT_HOTKEYS
            return raw.split(',').mapNotNull { part ->
                val action = part.substringBefore(':').trim()
                val key = part.substringAfter(':', "").trim()
                if (action in HOTKEY_ACTIONS && key in PadRemapKeys.BUTTONS && key != PadRemapKeys.SELECT) action to key else null
            }.toMap()
        }

        internal fun encodeHotkeys(map: Map<String, String>): String =
            map.filterKeys { it in HOTKEY_ACTIONS }.entries.joinToString(",") { "${it.key}:${it.value}" }

        private const val KEY_GAME_MENU_EDGE_HANDLE = "game_menu_edge_handle"
        private const val KEY_GAME_MENU_HANDLE_STYLE = "game_menu_handle_style"
        private const val KEY_GAME_MENU_HANDLE_SIZE = "game_menu_handle_size"
        private const val KEY_GAME_MENU_HANDLE_OPACITY = "game_menu_handle_opacity"
        private const val KEY_GAME_MENU_HANDLE_LEFT = "game_menu_handle_left"
        private const val KEY_GAME_MENU_HANDLE_POSITION = "game_menu_handle_position"
        private const val KEY_GAME_MENU_HANDLE_GESTURES = "game_menu_handle_gestures"
        private const val KEY_QUICK_DOCK_ACTIONS = "quick_dock_actions"
        private const val KEY_GAME_MENU_MOTION = "game_menu_motion"
        private const val KEY_GAME_MENU_MOTION_JSON = "game_menu_motion_json"
        private const val KEY_GAME_MENU_HANDLE_SKIN = "game_menu_handle_skin"
        private const val KEY_LIVE_THEME_BACKGROUNDS = "live_theme_backgrounds"
        private const val KEY_GAMEPAD_HOTKEYS_ENABLED = "gamepad_hotkeys_enabled"
        private const val KEY_GAMEPAD_HOTKEYS = "gamepad_hotkeys"

        private const val KEY_KEYBOARD_ENABLED = "keyboard_enabled"
        private const val KEY_MOUSE_ENABLED = "mouse_enabled"
        private const val KEY_KEYBOARD_TARGET_PAD = "keyboard_target_pad"
        private const val KEY_MOUSE_TARGET_PAD = "mouse_target_pad"
        private const val KEY_KEYBOARD_BINDINGS = "keyboard_bindings"
        private const val KEY_MOUSE_BINDINGS = "mouse_bindings"
        private const val KEY_MOUSE_AIM_MODE = "mouse_aim_mode"
        private const val KEY_MOUSE_SENSITIVITY = "mouse_sensitivity"
        private const val KEY_MOUSE_VERTICAL_SENSITIVITY = "mouse_vertical_sensitivity"
        private const val KEY_MOUSE_SMOOTHING = "mouse_smoothing"
        private const val KEY_MOUSE_AIM_DEADZONE = "mouse_aim_deadzone"
        private const val KEY_MOUSE_INVERT_X = "mouse_invert_x"
        private const val KEY_MOUSE_INVERT_Y = "mouse_invert_y"
        private const val KEY_MOUSE_CAPTURE_CURSOR = "mouse_capture_cursor"
        private const val KEY_MOUSE_LEFT_HANDED = "mouse_left_handed"
        private const val KEY_MOUSE_WHEEL_MODE = "mouse_wheel_mode"
        private const val KEY_MOUSE_WHEEL_PULSE_MS = "mouse_wheel_pulse_ms"
        private val KEYBOARD_MOUSE_KEYS = setOf(
            KEY_KEYBOARD_ENABLED,
            KEY_MOUSE_ENABLED,
            KEY_KEYBOARD_TARGET_PAD,
            KEY_MOUSE_TARGET_PAD,
            KEY_KEYBOARD_BINDINGS,
            KEY_MOUSE_BINDINGS,
            KEY_MOUSE_AIM_MODE,
            KEY_MOUSE_SENSITIVITY,
            KEY_MOUSE_VERTICAL_SENSITIVITY,
            KEY_MOUSE_SMOOTHING,
            KEY_MOUSE_AIM_DEADZONE,
            KEY_MOUSE_INVERT_X,
            KEY_MOUSE_INVERT_Y,
            KEY_MOUSE_CAPTURE_CURSOR,
            KEY_MOUSE_LEFT_HANDED,
            KEY_MOUSE_WHEEL_MODE,
            KEY_MOUSE_WHEEL_PULSE_MS
        )
        /** Left alone by [resetSettings]. */
        internal fun survivesSettingsReset(key: String): Boolean = key in setOf(
            KEY_PACKAGES_FOLDER_URI, KEY_PS3_STORAGE_ROOT_PATH, KEY_GAME_DIRECTORIES, KEY_ONBOARDING_COMPLETED,
            KEY_LAST_CORE_BINARY_FINGERPRINT, KEY_SKIPPED_UPDATE_TAG
        )

        private const val KEY_PACKAGES_FOLDER_URI = "packages_folder_uri"
        private const val KEY_PS3_STORAGE_ROOT_PATH = "ps3_storage_root_path"
        private const val KEY_GAME_DIRECTORIES = "game_directories"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_LAST_CORE_BINARY_FINGERPRINT = "last_core_binary_fingerprint"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TV_INTERFACE_MODE = "tv_interface_mode"
        private const val KEY_HOME_SWIPES = "home_swipes"
        private const val KEY_HOME_SWIPE_LEFT = "home_swipes_left"
        private const val KEY_HOME_SWIPE_RIGHT = "home_swipes_right"
        private const val KEY_THEME_PACKAGE_ID = "theme_package_id"
        private const val KEY_TOUCH_CONTROL_SKIN_PACK = "touch_control_skin_pack"
        private const val KEY_SETTINGS_LOOK = "settings_look"
        private const val KEY_SETTINGS_FOUND = "settings_found"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_HELP_PREVIEW_SCENE = "help_preview_scene"
        private const val KEY_SHOW_EMULATION_QUICK_BAR = "show_emulation_quick_bar"
    }
}
