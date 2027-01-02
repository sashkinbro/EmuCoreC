// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import androidx.compose.material.icons.rounded.Swipe
import com.sbro.emucorec.data.DrawerItemId
import com.sbro.emucorec.data.HomeSwipes
import com.sbro.emucorec.navigation.drawerItemLabel
import com.sbro.emucorec.ui.theme.style.LinearProgressIndicator
import com.sbro.emucorec.core.DisplayResolution
import com.sbro.emucorec.core.LocalTvUiEnvironment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.sbro.emucorec.ui.common.helpAside
import com.sbro.emucorec.ui.common.HelpAside
import androidx.compose.runtime.collectAsState
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.core.TvInterfaceMode
import android.view.Display
import com.sbro.emucorec.ui.emulation.SecondaryDisplaySettingsRows
import com.sbro.emucorec.ui.emulation.LocalSecondaryDisplaySession
import com.sbro.emucorec.ui.common.TitleWithHelp
import com.sbro.emucorec.ui.common.SyncedSlider
import com.sbro.emucorec.ui.common.appSliderColors
import com.sbro.emucorec.ui.common.appSwitchColors
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import com.sbro.emucorec.ui.theme.style.Button
import com.sbro.emucorec.ui.common.AppAlertDialog as AlertDialog
import com.sbro.emucorec.ui.theme.style.CircularProgressIndicator
import com.sbro.emucorec.ui.theme.style.FilterChip
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.Switch
import androidx.compose.material3.Text
import com.sbro.emucorec.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.view.InputDevice
import android.widget.Toast
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import com.sbro.emucorec.ui.common.appFilterChipColors
import com.sbro.emucorec.R
import com.sbro.emucorec.core.AndroidGyroscopeInput
import com.sbro.emucorec.core.GpuDriverCompatibility
import com.sbro.emucorec.core.InstalledGpuDriver
import com.sbro.emucorec.core.Ps3CoreConfig
import com.sbro.emucorec.core.Ps3StorageLocation
import com.sbro.emucorec.core.input.InputDeviceClassifier
import com.sbro.emucorec.data.AppLanguage
import com.sbro.emucorec.data.ProfileDeviceInfoProvider
import com.sbro.emucorec.ui.common.SectionCard
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import kotlin.math.roundToInt
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.theme.neon.neonButtonShape
import com.sbro.emucorec.ui.common.fadingVerticalScroll

internal val SettingsSectionContentPadding = 14.dp
internal val SettingsSectionRowPadding = ScreenHorizontalPadding
private val SettingsCardInnerPadding = 14.dp
private const val EmuCoreRepositoryUrl = "https://github.com/sashkinbro/EmuCoreC"
private const val EmuCoreWebsiteUrl = "https://emucorec.web.app"
private const val EmuCoreSupportUrl = "https://www.patreon.com/c/emucore/membership"
private const val SashkinAppsPlayStoreUrl = "https://play.google.com/store/apps/dev?id=7136622298887775989"
private const val EccSourceUrl = "$EmuCoreRepositoryUrl/tree/master/core"
private const val PrivacyPolicyUrl = "https://emucorec.web.app/privacy.html"

/** A tab as one column of whole cards: what a TV shows. */
@Composable
fun SettingsTabContent(
    secondaryDisplay: Display? = null,
    selectedTab: SettingsTab,
    uiState: SettingsUiState,
    defaults: Ps3CoreConfig,
    viewModel: SettingsViewModel,
    onOpenLanguageSettings: () -> Unit,
    onOpenFileManager: () -> Unit = {},
    onOpenGpuDriverSettings: () -> Unit = {},
    onOpenTouchControlsEditor: () -> Unit = {},
    onAddGameFolder: () -> Unit = {},
    createBackupClick: () -> Unit,
    restoreBackupClick: () -> Unit
) {
    val blocks = settingsTabBlocks(
        secondaryDisplay, selectedTab, uiState, defaults, viewModel, onOpenLanguageSettings, onOpenFileManager,
        onOpenGpuDriverSettings, onOpenTouchControlsEditor, onAddGameFolder, createBackupClick, restoreBackupClick
    )
    SettingsBlocksColumn(blocks)
}

/** What a tab holds; its dialogs and everything that has to outlive a scrolled away row are remembered here. */
@Composable
internal fun settingsTabBlocks(
    secondaryDisplay: Display? = null,
    selectedTab: SettingsTab,
    uiState: SettingsUiState,
    defaults: Ps3CoreConfig,
    viewModel: SettingsViewModel,
    onOpenLanguageSettings: () -> Unit,
    onOpenFileManager: () -> Unit = {},
    onOpenGpuDriverSettings: () -> Unit = {},
    onOpenTouchControlsEditor: () -> Unit = {},
    onAddGameFolder: () -> Unit = {},
    createBackupClick: () -> Unit,
    restoreBackupClick: () -> Unit
): List<SettingsBlock> = when (selectedTab) {
    SettingsTab.General -> generalBlocks(uiState, viewModel, onOpenLanguageSettings) +
        ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.General)
    SettingsTab.Customization -> customizationBlocks(uiState.customization, viewModel)
    SettingsTab.Graphics -> graphicsBlocks(uiState, defaults, viewModel, onOpenGpuDriverSettings) +
        ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Graphics)
    SettingsTab.Overlay -> ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Overlay)
    SettingsTab.Audio -> ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Audio)
    SettingsTab.Controls -> controlsBlocks(uiState, defaults, viewModel, onOpenTouchControlsEditor) +
        ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Controls)
    SettingsTab.Storage -> storageBlocks(
        uiState = uiState,
        viewModel = viewModel,
        onOpenFileManager = onOpenFileManager,
        selectStorageLocation = viewModel::selectStorageLocation,
        dismissStorageMigrationDialog = viewModel::dismissStorageMigrationDialog,
        onAddGameFolder = onAddGameFolder,
        createBackupClick = createBackupClick,
        restoreBackupClick = restoreBackupClick
    ) + ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Storage)
    SettingsTab.Network -> ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Network)
    SettingsTab.Advanced -> ps3CoreSettingsBlocks(Ps3CoreSettingsCategory.Advanced)
    SettingsTab.About -> aboutBlocks()
    SettingsTab.DualScreen -> {
        val session = LocalSecondaryDisplaySession.current
        settingsBlocks {
            secondaryDisplay?.let { display ->
                val terms = listOfNotNull(
                    searchAs(R.string.settings_dual_screen_gameplay, R.string.help_dual_show_game).takeIf { session != null },
                    searchAs(R.string.dual_start_on_second, R.string.help_dual_start_on_second),
                    searchAs(
                        R.string.settings_companion_display_mode,
                        R.string.settings_companion_display_mode_desc,
                        R.string.help_dual_mode
                    ),
                    searchAs(R.string.nav_play_time, R.string.settings_companion_show_performance_desc),
                    searchAs(R.string.dual_keep_main_overlay, R.string.help_dual_keep_main_overlay),
                    searchAs(R.string.dual_touchpad_sensitivity, R.string.help_dual_touchpad_sensitivity)
                ).toTypedArray()
                block("dual-screen", *terms) { SecondaryDisplaySettingsRows(display, Modifier.padding(16.dp)) }
            }
        }
    }
    SettingsTab.Updates -> settingsBlocks {
        block("updates", searchAs(R.string.settings_updates_history_title, R.string.settings_updates_history_body)) {
            AppUpdateTab(
                state = uiState.appUpdate,
                onLoadReleaseHistory = { forceRefresh ->
                    viewModel.loadAppReleaseHistory(showErrors = true, forceRefresh = forceRefresh)
                }
            )
        }
    }
}

/** What one swipe of the home screen opens, by the names the side menu gives the screens. */
@Composable
private fun HomeSwipeRow(title: Int, chosen: DrawerItemId?, usual: DrawerItemId?, onChosen: (DrawerItemId?) -> Unit) {
    SettingChoiceRow(
        title = stringResource(title),
        description = stringResource(R.string.settings_help_home_swipes),
        onResetDefault = { onChosen(usual) }
    ) {
        (HomeSwipes.TARGETS.map { it to drawerItemLabel(it) } + (null to stringResource(R.string.settings_gyro_off))).forEach { (place, label) ->
            FilterChip(
                modifier = Modifier.tvChosen(chosen == place),
                colors = appFilterChipColors(),
                shape = neonChipShape(),
                selected = chosen == place,
                onClick = { onChosen(place) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
private fun generalBlocks(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenLanguageSettings: () -> Unit
): List<SettingsBlock> {
    val title = stringResource(R.string.settings_tab_general)
    // Two taps on the game screen show the quick bar.
    val touch = touchSettingsShown()
    val tv = LocalTvUiEnvironment.current.enabled
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val swipes by remember(preferences) { preferences.homeSwipesFlow }.collectAsState(initial = preferences.homeSwipes)
    return settingsBlocks {
        section("general", title, name = R.string.settings_tab_general) {
            row("language", searchAs(R.string.settings_app_language, R.string.help_app_language)) {
                AppLanguageSettingRow(
                    selectedLanguage = uiState.appLanguage,
                    onClick = onOpenLanguageSettings
                )
            }
            row("keep-screen-on", searchAs(R.string.settings_keep_screen_on, R.string.settings_keep_screen_on_summary)) {
                KeepScreenOnSettingRow(
                    keepScreenOn = uiState.keepScreenOn,
                    onCheckedChange = viewModel::updateKeepScreenOn
                )
            }
            row(
                "tv",
                searchAs(R.string.settings_tv_interface, R.string.settings_help_tv_interface, R.string.settings_tv_interface_auto, R.string.settings_tv_interface_standard, R.string.settings_tv_interface_tv)
            ) {
                TvInterfaceRow()
            }
            if (!tv) {
                val wayTerms = arrayOf(searchAs(R.string.settings_home_swipe_left), searchAs(R.string.settings_home_swipe_right))
                if (!swipes.on) hidden("home-swipes", *wayTerms)
                row("home-swipes", searchAs(R.string.settings_home_swipes, R.string.settings_help_home_swipes)) {
                    Toggle(
                        icon = Icons.Rounded.Swipe,
                        title = stringResource(R.string.settings_home_swipes),
                        description = stringResource(R.string.settings_help_home_swipes),
                        checked = swipes.on,
                        onCheckedChange = { preferences.homeSwipes = swipes.copy(on = it) },
                        onResetDefault = { preferences.homeSwipes = HomeSwipes() }
                    )
                }
                if (swipes.on) {
                    row("home-swipe-left", searchAs(R.string.settings_home_swipe_left)) {
                        HomeSwipeRow(R.string.settings_home_swipe_left, swipes.left, HomeSwipes().left) { preferences.homeSwipes = swipes.copy(left = it) }
                    }
                    row("home-swipe-right", searchAs(R.string.settings_home_swipe_right)) {
                        HomeSwipeRow(R.string.settings_home_swipe_right, swipes.right, HomeSwipes().right) { preferences.homeSwipes = swipes.copy(right = it) }
                    }
                }
            }
            if (touch) {
                row("quick-bar", searchAs(R.string.settings_show_quick_bar, R.string.settings_help_show_quick_bar)) {
                    Toggle(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.settings_show_quick_bar),
                        description = stringResource(R.string.settings_help_show_quick_bar),
                        checked = uiState.showEmulationQuickBar,
                        onCheckedChange = viewModel::updateShowEmulationQuickBar,
                        onResetDefault = { viewModel.updateShowEmulationQuickBar(false) }
                    )
                }
            }
        }
        if (touch) {
            block(
                "edge-handle",
                searchAs(R.string.game_menu_edge_handle, R.string.game_menu_edge_handle_help),
                searchAs(R.string.game_menu_handle_style),
                searchAs(R.string.game_menu_handle_gestures, R.string.game_menu_handle_gestures_help),
                searchAs(R.string.game_menu_handle_side, R.string.help_input_handle_side),
                searchAs(R.string.game_menu_handle_size, R.string.help_input_handle_size),
                searchAs(R.string.game_menu_handle_opacity, R.string.help_input_handle_opacity)
            ) { GameMenuEdgeHandleSection() }
        }
    }
}

@Composable
private fun TvInterfaceRow() {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val mode by preferences.tvInterfaceModeFlow.collectAsState(initial = preferences.tvInterfaceMode)
    SettingChoiceRow(
        title = stringResource(R.string.settings_tv_interface),
        description = stringResource(R.string.settings_help_tv_interface),
        onResetDefault = { preferences.tvInterfaceMode = TvInterfaceMode.AUTO }
    ) {
        listOf(
            TvInterfaceMode.AUTO to R.string.settings_tv_interface_auto,
            TvInterfaceMode.STANDARD to R.string.settings_tv_interface_standard,
            TvInterfaceMode.TV to R.string.settings_tv_interface_tv
        ).forEach { (option, label) ->
            FilterChip(
                modifier = Modifier.tvChosen(mode == option),
                colors = com.sbro.emucorec.ui.common.appFilterChipColors(),
                shape = neonChipShape(),
                selected = mode == option,
                onClick = { preferences.tvInterfaceMode = option },
                label = { Text(stringResource(label)) }
            )
        }
    }
}

@Composable
private fun graphicsBlocks(
    uiState: SettingsUiState,
    defaults: Ps3CoreConfig,
    viewModel: SettingsViewModel,
    onOpenGpuDriverSettings: () -> Unit
): List<SettingsBlock> {
    val selectedDriver = uiState.installedGpuDrivers.firstOrNull { it.name == uiState.coreConfig.customDriverName }
    val customDriversSupported = remember { GpuDriverCompatibility.supportsAdrenoToolsCustomDrivers() }
    val title = stringResource(R.string.settings_tab_graphics)
    return settingsBlocks {
        section("graphics", title, name = R.string.settings_tab_graphics) {
            if (customDriversSupported) {
                row(
                    "driver",
                    searchAs(R.string.settings_gpu_driver, R.string.settings_help_gpu_driver),
                    searchAs(R.string.settings_gpu_driver_manage)
                ) {
                    Chips(
                        title = stringResource(R.string.settings_gpu_driver),
                        description = stringResource(R.string.settings_help_gpu_driver),
                        onResetDefault = { viewModel.updateCoreSettings { it.copy(customDriverName = defaults.customDriverName) } }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GpuDriverStatus(
                                selectedDriver = selectedDriver,
                                configuredName = uiState.coreConfig.customDriverName,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                shape = neonButtonShape(),
                                onClick = onOpenGpuDriverSettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.settings_gpu_driver_manage))
                            }
                        }
                    }
                }
            }
            if (customDriversSupported) row("driver-note") {
                Text(
                    text = stringResource(R.string.settings_gpu_driver_manager_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                )
            }
            row(
                "display-resolution",
                searchAs(R.string.settings_display_resolution, R.string.settings_help_display_resolution)
            ) {
                Chips(
                    title = stringResource(R.string.settings_display_resolution),
                    description = stringResource(R.string.settings_help_display_resolution),
                    onResetDefault = { viewModel.updateCoreSettings { it.copy(displayResolution = defaults.displayResolution) } }
                ) {
                    DisplayResolution.options(stringResource(R.string.settings_display_resolution_screen)).forEach { (value, label) ->
                        IntChip(value, label, uiState.coreConfig.displayResolution, viewModel) { config, chosen -> config.copy(displayResolution = chosen) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GpuDriverStatus(
    selectedDriver: InstalledGpuDriver?,
    configuredName: String,
    modifier: Modifier = Modifier
) {
    val text = when {
        selectedDriver == null && configuredName.isNotBlank() -> stringResource(R.string.settings_gpu_driver_status_broken, configuredName)
        selectedDriver == null -> stringResource(R.string.settings_gpu_driver_status_system)
        !selectedDriver.isUsable -> stringResource(R.string.settings_gpu_driver_status_broken, selectedDriver.name)
        else -> stringResource(R.string.settings_gpu_driver_status_active, selectedDriver.name)
    }
    val supporting = when {
        selectedDriver == null && configuredName.isNotBlank() -> stringResource(R.string.settings_gpu_driver_status_broken_desc)
        selectedDriver == null -> stringResource(R.string.settings_gpu_driver_status_system_desc)
        !selectedDriver.isUsable -> stringResource(R.string.settings_gpu_driver_status_broken_desc)
        else -> stringResource(R.string.settings_gpu_driver_status_active_desc)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun controlsBlocks(
    uiState: SettingsUiState,
    defaults: Ps3CoreConfig,
    viewModel: SettingsViewModel,
    onOpenTouchControlsEditor: () -> Unit
): List<SettingsBlock> {
    val context = LocalContext.current
    val gamepadConnected = remember {
        InputDevice.getDeviceIds().any { id ->
            InputDeviceClassifier.isPhysicalGameController(id)
        }
    }
    val touch = touchSettingsShown()
    val gyro = gyroSettingsShown()
    val touchTitle = stringResource(R.string.settings_touch_controls_section)
    val gamepadTitle = stringResource(R.string.settings_gamepad_section)
    val vibrationTitle = stringResource(R.string.settings_vibration_section)
    val gyroTitle = stringResource(R.string.settings_gyro_mode)
    val config = uiState.coreConfig
    return settingsBlocks {
        if (touch) section("touch", touchTitle, name = R.string.settings_touch_controls_section) {
            row("edit-touch", searchAs(R.string.settings_edit_touch_controls, R.string.settings_help_edit_touch_controls)) {
                ActionRow(
                    title = stringResource(R.string.settings_edit_touch_controls),
                    description = stringResource(R.string.settings_help_edit_touch_controls),
                    onClick = onOpenTouchControlsEditor
                )
            }
            row("overlay", searchAs(R.string.settings_core_gamepad_overlay, R.string.settings_help_gamepad_overlay)) {
                Toggle(stringResource(R.string.settings_core_gamepad_overlay), stringResource(R.string.settings_help_gamepad_overlay), uiState.coreConfig.enableGamepadOverlay, { enabled -> viewModel.updateCoreSettings { it.copy(enableGamepadOverlay = enabled) } }, { viewModel.updateCoreSettings { it.copy(enableGamepadOverlay = defaults.enableGamepadOverlay) } })
            }
            row("overlay-scale", searchAs(R.string.settings_core_overlay_scale_label, R.string.settings_help_overlay_scale)) {
                SliderRow(stringResource(R.string.settings_core_overlay_scale_label), stringResource(R.string.settings_help_overlay_scale), stringResource(R.string.settings_core_overlay_scale_value, uiState.coreConfig.overlayScale), { viewModel.updateCoreSettings { it.copy(overlayScale = defaults.overlayScale) } }) {
                    SyncedSlider(colors = appSliderColors(), value = uiState.coreConfig.overlayScale, onValueChange = { value -> viewModel.updateCoreSettings { it.copy(overlayScale = (value * 10).roundToInt() / 10f) } }, valueRange = 0.5f..2f, steps = 14)
                }
            }
            row("overlay-opacity", searchAs(R.string.settings_core_overlay_opacity_label, R.string.settings_help_overlay_opacity)) {
                SliderRow(stringResource(R.string.settings_core_overlay_opacity_label), stringResource(R.string.settings_help_overlay_opacity), stringResource(R.string.settings_core_overlay_opacity_value, uiState.coreConfig.overlayOpacity), { viewModel.updateCoreSettings { it.copy(overlayOpacity = defaults.overlayOpacity) } }) {
                    SyncedSlider(colors = appSliderColors(), value = uiState.coreConfig.overlayOpacity.toFloat(), onValueChange = { value -> viewModel.updateCoreSettings { it.copy(overlayOpacity = value.roundToInt()) } }, valueRange = 10f..100f, steps = 8)
                }
            }
            row("haptics", searchAs(R.string.settings_touch_haptics, R.string.settings_help_touch_haptics)) {
                Toggle(
                    stringResource(R.string.settings_touch_haptics),
                    stringResource(R.string.settings_help_touch_haptics),
                    uiState.coreConfig.touchHaptics,
                    { enabled -> viewModel.updateCoreSettings { it.copy(touchHaptics = enabled) } },
                    { viewModel.updateCoreSettings { it.copy(touchHaptics = defaults.touchHaptics) } }
                )
            }
            // Preset, strength and the test only matter while touch haptics are on.
            if (config.touchHaptics) {
                row("haptics-preset", searchAs(R.string.settings_touch_haptics_preset, R.string.settings_help_touch_haptics_preset, R.string.settings_touch_haptics_preset_soft, R.string.settings_touch_haptics_preset_balanced, R.string.settings_touch_haptics_preset_crisp, R.string.settings_touch_haptics_preset_strong)) {
                    Chips(
                        stringResource(R.string.settings_touch_haptics_preset),
                        stringResource(R.string.settings_help_touch_haptics_preset),
                        { viewModel.updateCoreSettings { it.copy(touchHapticsPreset = defaults.touchHapticsPreset) } }
                    ) {
                        IntChip(Ps3CoreConfig.TOUCH_HAPTICS_PRESET_SOFT, stringResource(R.string.settings_touch_haptics_preset_soft), uiState.coreConfig.touchHapticsPreset, viewModel, enabled = uiState.coreConfig.touchHaptics) { config, value -> config.copy(touchHapticsPreset = value) }
                        IntChip(Ps3CoreConfig.TOUCH_HAPTICS_PRESET_BALANCED, stringResource(R.string.settings_touch_haptics_preset_balanced), uiState.coreConfig.touchHapticsPreset, viewModel, enabled = uiState.coreConfig.touchHaptics) { config, value -> config.copy(touchHapticsPreset = value) }
                        IntChip(Ps3CoreConfig.TOUCH_HAPTICS_PRESET_CRISP, stringResource(R.string.settings_touch_haptics_preset_crisp), uiState.coreConfig.touchHapticsPreset, viewModel, enabled = uiState.coreConfig.touchHaptics) { config, value -> config.copy(touchHapticsPreset = value) }
                        IntChip(Ps3CoreConfig.TOUCH_HAPTICS_PRESET_STRONG, stringResource(R.string.settings_touch_haptics_preset_strong), uiState.coreConfig.touchHapticsPreset, viewModel, enabled = uiState.coreConfig.touchHaptics) { config, value -> config.copy(touchHapticsPreset = value) }
                    }
                }
                row("haptics-strength", searchAs(R.string.settings_touch_haptics_strength, R.string.settings_help_touch_haptics_strength)) {
                    SliderRow(
                        stringResource(R.string.settings_touch_haptics_strength),
                        stringResource(R.string.settings_help_touch_haptics_strength),
                        stringResource(R.string.settings_gamepad_percent_value, uiState.coreConfig.touchHapticsStrength),
                        { viewModel.updateCoreSettings { it.copy(touchHapticsStrength = defaults.touchHapticsStrength) } }
                    ) {
                        SyncedSlider(colors = appSliderColors(),
                            enabled = uiState.coreConfig.touchHaptics,
                            value = uiState.coreConfig.touchHapticsStrength.toFloat(),
                            onValueChange = { value -> viewModel.updateCoreSettings { it.copy(touchHapticsStrength = value.roundToInt().coerceIn(10, 100)) } },
                            valueRange = 10f..100f,
                            steps = 17
                        )
                    }
                }
                row("haptics-test", searchAs(R.string.settings_touch_haptics_test, R.string.settings_help_touch_haptics_test)) {
                    VibrationTestRow(
                        title = stringResource(R.string.settings_touch_haptics_test),
                        description = stringResource(R.string.settings_help_touch_haptics_test),
                        enabled = uiState.coreConfig.touchHaptics,
                        onClick = viewModel::testTouchHaptics
                    )
                }
            } else {
                hidden("haptics", searchAs(R.string.settings_touch_haptics_preset, R.string.settings_help_touch_haptics_preset, R.string.settings_touch_haptics_preset_soft, R.string.settings_touch_haptics_preset_balanced, R.string.settings_touch_haptics_preset_crisp, R.string.settings_touch_haptics_preset_strong))
                hidden("haptics", searchAs(R.string.settings_touch_haptics_strength, R.string.settings_help_touch_haptics_strength))
                hidden("haptics", searchAs(R.string.settings_touch_haptics_test, R.string.settings_help_touch_haptics_test))
            }
            row("remap", searchAs(R.string.controls_remap_title, R.string.controls_remap_desc), searchAs(R.string.settings_gamepad_hide_overlay, R.string.settings_help_hide_overlay_on_gamepad), searchAs(R.string.controls_floating_left_stick, R.string.controls_floating_stick_desc), searchAs(R.string.controls_floating_right_stick, R.string.controls_floating_stick_desc), searchAs(R.string.controls_touch_stick_deadzone, R.string.controls_touch_stick_deadzone_help), searchAs(R.string.controls_touch_stick_response, R.string.controls_touch_stick_response_help), searchAs(R.string.controls_touch_stick_snap8, R.string.controls_touch_stick_snap8_desc), searchAs(R.string.controls_overlay_auto_dim, R.string.controls_overlay_auto_dim_help), searchAs(R.string.controls_overlay_dim_opacity, R.string.help_input_overlay_dim_opacity)) {
                RemapAndTouchFeelRows(
                    config = uiState.coreConfig,
                    defaults = defaults,
                    onUpdate = viewModel::updateCoreSettings,
                    rows = SettingsControlRows
                )
            }
        }
        block(
            "keyboard-mouse",
            searchAs(R.string.settings_keyboard_mouse_section),
            searchAs(R.string.settings_keyboard_input, R.string.settings_keyboard_input_desc),
            searchAs(R.string.settings_mouse_input, R.string.settings_mouse_input_desc),
            name = R.string.settings_keyboard_mouse_section
        ) { GlobalKeyboardMouseSettingsSection() }
        section("gamepad", gamepadTitle, name = R.string.settings_gamepad_section) {
            row("pad-state") {
                Text(
                    text = stringResource(
                        if (gamepadConnected) R.string.settings_gamepad_connected
                        else R.string.settings_gamepad_disconnected
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                )
            }
            row("analog", searchAs(R.string.settings_core_analog_multiplier_label, R.string.settings_help_analog_multiplier)) {
                SliderRow(stringResource(R.string.settings_core_analog_multiplier_label), stringResource(R.string.settings_help_analog_multiplier), stringResource(R.string.settings_core_analog_multiplier_value, uiState.coreConfig.analogMultiplier), { viewModel.updateCoreSettings { it.copy(analogMultiplier = defaults.analogMultiplier) } }) {
                    SyncedSlider(colors = appSliderColors(), value = uiState.coreConfig.analogMultiplier, onValueChange = { value -> viewModel.updateCoreSettings { it.copy(analogMultiplier = (value * 10).roundToInt() / 10f) } }, valueRange = 0.5f..2f, steps = 14)
                }
            }
            row("deadzone", searchAs(R.string.settings_gamepad_deadzone, R.string.settings_help_gamepad_deadzone)) {
                SliderRow(stringResource(R.string.settings_gamepad_deadzone), stringResource(R.string.settings_help_gamepad_deadzone), stringResource(R.string.settings_gamepad_percent_value, (uiState.coreConfig.gamepadDeadzone * 100f).toInt()), { viewModel.updateCoreSettings { it.copy(gamepadDeadzone = defaults.gamepadDeadzone) } }) {
                    SyncedSlider(colors = appSliderColors(), enabled = gamepadConnected, value = uiState.coreConfig.gamepadDeadzone, onValueChange = { value -> viewModel.updateCoreSettings { it.copy(gamepadDeadzone = (value * 100).roundToInt() / 100f) } }, valueRange = 0f..0.45f, steps = 8)
                }
            }
            row("trigger", searchAs(R.string.settings_gamepad_trigger_threshold, R.string.settings_help_gamepad_trigger_threshold)) {
                SliderRow(stringResource(R.string.settings_gamepad_trigger_threshold), stringResource(R.string.settings_help_gamepad_trigger_threshold), stringResource(R.string.settings_gamepad_percent_value, (uiState.coreConfig.gamepadTriggerThreshold * 100f).toInt()), { viewModel.updateCoreSettings { it.copy(gamepadTriggerThreshold = defaults.gamepadTriggerThreshold) } }) {
                    SyncedSlider(colors = appSliderColors(), enabled = gamepadConnected, value = uiState.coreConfig.gamepadTriggerThreshold, onValueChange = { value -> viewModel.updateCoreSettings { it.copy(gamepadTriggerThreshold = (value * 100).roundToInt() / 100f) } }, valueRange = 0f..0.9f, steps = 8)
                }
            }
            row("profile", searchAs(R.string.settings_gamepad_button_profile, R.string.settings_help_gamepad_button_profile, R.string.settings_gamepad_profile_standard, R.string.settings_gamepad_profile_swap_cross_circle, R.string.settings_gamepad_profile_nintendo_face)) {
                Chips(stringResource(R.string.settings_gamepad_button_profile), stringResource(R.string.settings_help_gamepad_button_profile), { viewModel.updateCoreSettings { it.copy(gamepadButtonProfile = defaults.gamepadButtonProfile) } }) {
                    TextChip(Ps3CoreConfig.GAMEPAD_PROFILE_STANDARD, stringResource(R.string.settings_gamepad_profile_standard), uiState.coreConfig.gamepadButtonProfile, viewModel, enabled = gamepadConnected) { config, value -> config.copy(gamepadButtonProfile = value) }
                    TextChip(Ps3CoreConfig.GAMEPAD_PROFILE_SWAP_CROSS_CIRCLE, stringResource(R.string.settings_gamepad_profile_swap_cross_circle), uiState.coreConfig.gamepadButtonProfile, viewModel, enabled = gamepadConnected) { config, value -> config.copy(gamepadButtonProfile = value) }
                    TextChip(Ps3CoreConfig.GAMEPAD_PROFILE_NINTENDO_FACE, stringResource(R.string.settings_gamepad_profile_nintendo_face), uiState.coreConfig.gamepadButtonProfile, viewModel, enabled = gamepadConnected) { config, value -> config.copy(gamepadButtonProfile = value) }
                }
            }
            row("swap-sticks", searchAs(R.string.settings_gamepad_swap_sticks, R.string.settings_help_gamepad_swap_sticks)) {
                Toggle(stringResource(R.string.settings_gamepad_swap_sticks), stringResource(R.string.settings_help_gamepad_swap_sticks), uiState.coreConfig.gamepadSwapSticks, { enabled -> if (gamepadConnected) viewModel.updateCoreSettings { it.copy(gamepadSwapSticks = enabled) } }, { viewModel.updateCoreSettings { it.copy(gamepadSwapSticks = defaults.gamepadSwapSticks) } })
            }
            row("invert-left", searchAs(R.string.settings_gamepad_invert_left_y, R.string.settings_help_gamepad_invert_y)) {
                Toggle(stringResource(R.string.settings_gamepad_invert_left_y), stringResource(R.string.settings_help_gamepad_invert_y), uiState.coreConfig.gamepadInvertLeftY, { enabled -> if (gamepadConnected) viewModel.updateCoreSettings { it.copy(gamepadInvertLeftY = enabled) } }, { viewModel.updateCoreSettings { it.copy(gamepadInvertLeftY = defaults.gamepadInvertLeftY) } })
            }
            row("invert-right", searchAs(R.string.settings_gamepad_invert_right_y, R.string.settings_help_gamepad_invert_y)) {
                Toggle(stringResource(R.string.settings_gamepad_invert_right_y), stringResource(R.string.settings_help_gamepad_invert_y), uiState.coreConfig.gamepadInvertRightY, { enabled -> if (gamepadConnected) viewModel.updateCoreSettings { it.copy(gamepadInvertRightY = enabled) } }, { viewModel.updateCoreSettings { it.copy(gamepadInvertRightY = defaults.gamepadInvertRightY) } })
            }
            // On a TV there is no touch section that has the buttons' remapping.
            if (!touch) {
                row("remap", searchAs(R.string.controls_remap_title, R.string.controls_remap_desc)) {
                    RemapAndTouchFeelRows(
                    config = uiState.coreConfig,
                    defaults = defaults,
                    onUpdate = viewModel::updateCoreSettings,
                    rows = SettingsControlRows
                )
                }
            }
            row("stick-tuning", searchAs(R.string.settings_gamepad_left_stick_negative_deadzone, R.string.settings_help_gamepad_stick_negative_deadzone), searchAs(R.string.settings_gamepad_right_stick_negative_deadzone, R.string.settings_help_gamepad_stick_negative_deadzone), searchAs(R.string.settings_gamepad_left_stick_anti_deadzone, R.string.settings_help_gamepad_stick_anti_deadzone), searchAs(R.string.settings_gamepad_right_stick_anti_deadzone, R.string.settings_help_gamepad_stick_anti_deadzone), searchAs(R.string.settings_gamepad_left_stick_curve, R.string.settings_help_gamepad_stick_curve), searchAs(R.string.settings_gamepad_right_stick_curve, R.string.settings_help_gamepad_stick_curve)) {
                GamepadStickTuningRows(
                    config = uiState.coreConfig,
                    defaults = defaults,
                    onUpdate = viewModel::updateCoreSettings,
                    rows = SettingsControlRows,
                    enabled = gamepadConnected
                )
            }
            row("hotkeys", searchAs(R.string.controls_hotkeys, R.string.controls_hotkeys_help), searchAs(R.string.controls_hotkeys_configure, R.string.controls_hotkeys_configure_desc)) {
                GamepadHotkeyRows(rows = SettingsControlRows)
            }
        }
        section("vibration", vibrationTitle, name = R.string.settings_vibration_section) {
            row("vibration", searchAs(R.string.settings_vibration_enable, R.string.settings_help_vibration_enable)) {
                Toggle(
                    stringResource(R.string.settings_vibration_enable),
                    stringResource(R.string.settings_help_vibration_enable),
                    uiState.coreConfig.gamepadVibration,
                    { enabled -> viewModel.updateCoreSettings { it.copy(gamepadVibration = enabled) } },
                    { viewModel.updateCoreSettings { it.copy(gamepadVibration = defaults.gamepadVibration) } }
                )
            }
            row("vibration-strength", searchAs(R.string.settings_vibration_strength, R.string.settings_help_vibration_strength)) {
                SliderRow(
                    stringResource(R.string.settings_vibration_strength),
                    stringResource(R.string.settings_help_vibration_strength),
                    stringResource(R.string.settings_gamepad_percent_value, uiState.coreConfig.gamepadVibrationStrength),
                    { viewModel.updateCoreSettings { it.copy(gamepadVibrationStrength = defaults.gamepadVibrationStrength) } }
                ) {
                    SyncedSlider(colors = appSliderColors(),
                        enabled = uiState.coreConfig.gamepadVibration,
                        value = uiState.coreConfig.gamepadVibrationStrength.toFloat(),
                        onValueChange = { value -> viewModel.updateCoreSettings { it.copy(gamepadVibrationStrength = value.roundToInt().coerceIn(0, 100)) } },
                        valueRange = 0f..100f,
                        steps = 19
                    )
                }
            }
            row("vibration-test", searchAs(R.string.settings_test_vibration, R.string.settings_help_test_vibration)) {
                VibrationTestRow(
                    title = stringResource(R.string.settings_test_vibration),
                    description = stringResource(R.string.settings_help_test_vibration),
                    enabled = uiState.coreConfig.gamepadVibration && uiState.coreConfig.gamepadVibrationStrength > 0,
                    onClick = {
                        viewModel.testVibration()
                    }
                )
            }
            row("vibration-fallback", searchAs(R.string.settings_device_vibration_fallback, R.string.settings_help_device_vibration_fallback)) {
                Toggle(
                    stringResource(R.string.settings_device_vibration_fallback),
                    stringResource(R.string.settings_help_device_vibration_fallback),
                    uiState.coreConfig.deviceVibrationFallback,
                    { enabled -> viewModel.updateCoreSettings { it.copy(deviceVibrationFallback = enabled) } },
                    { viewModel.updateCoreSettings { it.copy(deviceVibrationFallback = defaults.deviceVibrationFallback) } }
                )
            }
        }
        if (gyro) section("gyro", gyroTitle, name = R.string.settings_gyro_mode) {
            row("gyro-mode", searchAs(R.string.settings_gyro_mode, R.string.settings_help_gyro_mode, R.string.settings_gyro_off, R.string.settings_gyro_aim, R.string.settings_gyro_steering)) {
                Chips(
                    stringResource(R.string.settings_gyro_mode),
                    stringResource(R.string.settings_help_gyro_mode),
                    { viewModel.updateCoreSettings { it.copy(gyroMode = defaults.gyroMode) } }
                ) {
                    IntChip(Ps3CoreConfig.GYRO_MODE_OFF, stringResource(R.string.settings_gyro_off), uiState.coreConfig.gyroMode, viewModel) { config, value -> config.copy(gyroMode = value) }
                    IntChip(Ps3CoreConfig.GYRO_MODE_AIM, stringResource(R.string.settings_gyro_aim), uiState.coreConfig.gyroMode, viewModel) { config, value -> config.copy(gyroMode = value) }
                    IntChip(Ps3CoreConfig.GYRO_MODE_STEERING, stringResource(R.string.settings_gyro_steering), uiState.coreConfig.gyroMode, viewModel) { config, value -> config.copy(gyroMode = value) }
                }
            }
            if (config.gyroMode != Ps3CoreConfig.GYRO_MODE_OFF &&
                !AndroidGyroscopeInput.isModeAvailable(context, config.gyroMode)
            ) {
                row("gyro-unavailable") {
                        Text(
                            text = stringResource(R.string.settings_gyro_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                        )
                }
            }
            if (config.gyroMode != Ps3CoreConfig.GYRO_MODE_OFF) {
                row("gyro-sensitivity", searchAs(R.string.settings_gyro_sensitivity, R.string.settings_help_gyro_sensitivity)) {
                    SliderRow(
                        stringResource(R.string.settings_gyro_sensitivity),
                        stringResource(R.string.settings_help_gyro_sensitivity),
                        stringResource(R.string.settings_gamepad_percent_value, uiState.coreConfig.gyroSensitivity),
                        { viewModel.updateCoreSettings { it.copy(gyroSensitivity = defaults.gyroSensitivity) } }
                    ) {
                        SyncedSlider(colors = appSliderColors(), value = uiState.coreConfig.gyroSensitivity.toFloat(), onValueChange = { value -> viewModel.updateCoreSettings { it.copy(gyroSensitivity = value.roundToInt()) } }, valueRange = 25f..300f, steps = 10)
                    }
                }
                row("gyro-smoothing", searchAs(R.string.settings_gyro_smoothing, R.string.settings_help_gyro_smoothing)) {
                    SliderRow(
                        stringResource(R.string.settings_gyro_smoothing),
                        stringResource(R.string.settings_help_gyro_smoothing),
                        stringResource(R.string.settings_gamepad_percent_value, uiState.coreConfig.gyroSmoothing),
                        { viewModel.updateCoreSettings { it.copy(gyroSmoothing = defaults.gyroSmoothing) } }
                    ) {
                        SyncedSlider(colors = appSliderColors(), value = uiState.coreConfig.gyroSmoothing.toFloat(), onValueChange = { value -> viewModel.updateCoreSettings { it.copy(gyroSmoothing = value.roundToInt()) } }, valueRange = 0f..90f, steps = 8)
                    }
                }
                row("gyro-invert-x", searchAs(R.string.settings_gyro_invert_x, R.string.settings_gyro_invert_x_desc)) {
                    Toggle(stringResource(R.string.settings_gyro_invert_x), stringResource(R.string.settings_gyro_invert_x_desc), uiState.coreConfig.gyroInvertX, { enabled -> viewModel.updateCoreSettings { it.copy(gyroInvertX = enabled) } }, { viewModel.updateCoreSettings { it.copy(gyroInvertX = defaults.gyroInvertX) } })
                }
                if (config.gyroMode == Ps3CoreConfig.GYRO_MODE_AIM) {
                    row("gyro-invert-y", searchAs(R.string.settings_gyro_invert_y, R.string.settings_gyro_invert_y_desc)) {
                        Toggle(stringResource(R.string.settings_gyro_invert_y), stringResource(R.string.settings_gyro_invert_y_desc), uiState.coreConfig.gyroInvertY, { enabled -> viewModel.updateCoreSettings { it.copy(gyroInvertY = enabled) } }, { viewModel.updateCoreSettings { it.copy(gyroInvertY = defaults.gyroInvertY) } })
                    }
                }
            } else {
                hidden("gyro-mode", searchAs(R.string.settings_gyro_sensitivity, R.string.settings_help_gyro_sensitivity))
                hidden("gyro-mode", searchAs(R.string.settings_gyro_smoothing, R.string.settings_help_gyro_smoothing))
                hidden("gyro-mode", searchAs(R.string.settings_gyro_invert_x, R.string.settings_gyro_invert_x_desc))
            }
        }
    }
}

@Composable
private fun storageBlocks(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenFileManager: () -> Unit,
    selectStorageLocation: (String) -> Unit,
    dismissStorageMigrationDialog: () -> Unit,
    onAddGameFolder: () -> Unit,
    createBackupClick: () -> Unit,
    restoreBackupClick: () -> Unit
): List<SettingsBlock> {
    val context = LocalContext.current
    val preferences = remember(context) { com.sbro.emucorec.data.AppPreferences(context) }
    var gameFolders by remember { mutableStateOf(preferences.gameDirectories.toList()) }
    LaunchedEffect(preferences) {
        // A folder is added by the screen around this tab.
        com.sbro.emucorec.core.InstallStateBus.events.collect { gameFolders = preferences.gameDirectories.toList() }
    }
    val tv = LocalTvUiEnvironment.current.enabled
    var folderToRemove by remember { mutableStateOf<String?>(null) }
    val addFolderFocus = remember { FocusRequester() }
    fun removeFolder(uri: String) {
        preferences.removeGameDirectory(uri)
        gameFolders = preferences.gameDirectories.toList()
        com.sbro.emucorec.core.InstallStateBus.notifyCompleted()
        Toast.makeText(context, R.string.settings_library_folder_removed, Toast.LENGTH_SHORT).show()
    }
    folderToRemove?.let { uri ->
        AlertDialog(
            onDismissRequest = { folderToRemove = null },
            title = { Text(stringResource(R.string.settings_library_remove_folder)) },
            text = { Text(com.sbro.emucorec.core.DocumentPathResolver.getDisplayName(context, uri)) },
            confirmButton = {
                Button(shape = neonButtonShape(), onClick = {
                    addFolderFocus.requestFocus()
                    folderToRemove = null
                    removeFolder(uri)
                }) { Text(stringResource(R.string.settings_library_remove_folder)) }
            },
            dismissButton = { TextButton(onClick = { folderToRemove = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }

    var storagePickerVisible by rememberSaveable { mutableStateOf(false) }
    var pendingStorageRootPath by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingStorageLocation = uiState.storageLocations.firstOrNull { it.rootPath == pendingStorageRootPath }

    SettingsStorageDialog(
        visible = storagePickerVisible,
        storageLocations = uiState.storageLocations,
        enabled = !uiState.storageChangeInProgress,
        onSelected = { location ->
            if (!location.selected) {
                pendingStorageRootPath = location.rootPath
            }
            storagePickerVisible = false
        },
        onDismiss = { storagePickerVisible = false }
    )
    pendingStorageLocation?.let { location ->
        StorageChangeConfirmDialog(
            location = location,
            index = uiState.storageLocations.indexOf(location),
            onConfirm = {
                pendingStorageRootPath = null
                selectStorageLocation(location.rootPath)
            },
            onDismiss = { pendingStorageRootPath = null }
        )
    }
    StorageMigrationDialog(
        state = uiState.storageMigration,
        inProgress = uiState.storageChangeInProgress,
        onDismiss = dismissStorageMigrationDialog
    )
    val foldersTitle = stringResource(R.string.settings_library_folders_title)
    val storageTitle = stringResource(R.string.settings_storage_title)
    val backupTitle = stringResource(R.string.settings_backup_title)
    return settingsBlocks {
        section("folders", foldersTitle, name = R.string.settings_library_folders_title) {
            row("folders", searchAs(R.string.settings_library_add_folder, R.string.settings_library_folders_desc)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_library_folders_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (gameFolders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_library_no_folders),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    } else {
                        gameFolders.forEach { folderUri ->
                            val displayName = com.sbro.emucorec.core.DocumentPathResolver.getDisplayName(context, folderUri)
                            Surface(
                                shape = neonShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val resolvedPath = com.sbro.emucorec.core.DocumentPathResolver.resolveDirectoryPath(context, folderUri)
                                            ?: com.sbro.emucorec.core.DocumentPathResolver.resolveFilePath(context, folderUri)
                                        if (resolvedPath != null && resolvedPath != displayName) {
                                            Text(
                                                text = resolvedPath,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    androidx.compose.material3.IconButton(
                                        // A remote stops at this button first, so there it asks.
                                        onClick = { if (tv) folderToRemove = folderUri else removeFolder(folderUri) }
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.settings_library_remove_folder),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(shape = neonButtonShape(),
                        onClick = onAddGameFolder,
                        modifier = Modifier.fillMaxWidth().focusRequester(addFolderFocus)
                    ) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_library_add_folder))
                    }
                }
            }
        }
        section("storage", storageTitle, name = R.string.settings_storage_title) {
            row("location", searchAs(R.string.settings_change_storage, R.string.settings_storage_body, R.string.settings_storage_change_note)) {
                Column {
                    Text(text = stringResource(R.string.settings_storage_body), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f))
                    if (uiState.storageLocations.size > 1) {
                        Text(
                            text = stringResource(R.string.settings_storage_change_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    Text(text = uiState.storagePath, modifier = Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.primary)
                    if (uiState.storageChangeInProgress) {
                        Text(
                            text = stringResource(R.string.settings_storage_migrating),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Button(shape = neonButtonShape(),
                        onClick = { storagePickerVisible = true },
                        enabled = !uiState.storageChangeInProgress,
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        Text(stringResource(R.string.settings_change_storage))
                    }
                }
            }
        }
        block("file-manager", searchAs(R.string.files_title, R.string.files_desc, R.string.files_help)) {
            FileManagerSettingRow(onClick = onOpenFileManager)
        }
        section("backup", backupTitle, name = R.string.settings_backup_title) {
            row(
                "backup",
                searchAs(R.string.settings_backup_create, R.string.settings_backup_body),
                searchAs(R.string.settings_backup_restore, R.string.settings_backup_body)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.settings_backup_body),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                    )
                    Button(shape = neonButtonShape(), onClick = restoreBackupClick, modifier = Modifier.padding(top = 12.dp)) {
                        Text(stringResource(R.string.settings_backup_restore))
                    }
                    Button(shape = neonButtonShape(), onClick = createBackupClick, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.settings_backup_create))
                    }
                }
            }
        }
        block(
            "clear-cache",
            searchAs(R.string.settings_clear_cache_title, R.string.settings_clear_cache_body),
            name = R.string.settings_clear_cache_title
        ) { ClearCacheSection(cacheSizeBytes = uiState.cacheSizeBytes, viewModel = viewModel) }
        block(
            "clear-cover-cache",
            searchAs(R.string.settings_clear_cover_cache_title, R.string.settings_clear_cover_cache_body),
            name = R.string.settings_clear_cover_cache_title
        ) { ClearCoverCacheSection(coverCacheSizeBytes = uiState.coverCacheSizeBytes, viewModel = viewModel) }
    }
}

@Composable
private fun ClearCacheSection(
    cacheSizeBytes: Long,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var confirmVisible by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val formattedSize = remember(cacheSizeBytes) {
        android.text.format.Formatter.formatShortFileSize(context, cacheSizeBytes)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    SectionCard(
        title = stringResource(R.string.settings_clear_cache_title),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(SettingsSectionContentPadding)
    ) {
        Text(
            text = stringResource(R.string.settings_clear_cache_body),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
        )
        Text(
            text = stringResource(R.string.settings_clear_cache_size, formattedSize),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        Button(shape = neonButtonShape(),
            onClick = { confirmVisible = true },
            enabled = !clearing && cacheSizeBytes > 0L,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(stringResource(R.string.settings_clear_cache_action))
        }
        if (cacheSizeBytes <= 0L) {
            Text(
                text = stringResource(R.string.settings_clear_cache_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (confirmVisible) {
        AlertDialog(
            onDismissRequest = { if (!clearing) confirmVisible = false },
            title = { Text(stringResource(R.string.settings_clear_cache_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_cache_confirm_message, formattedSize)) },
            confirmButton = {
                Button(shape = neonButtonShape(),
                    enabled = !clearing,
                    onClick = {
                        clearing = true
                        viewModel.clearCaches { result ->
                            clearing = false
                            confirmVisible = false
                            val message = result.fold(
                                onSuccess = { cleared ->
                                    resources.getString(
                                        R.string.settings_clear_cache_done,
                                        android.text.format.Formatter.formatShortFileSize(context, cleared.bytesFreed)
                                    )
                                },
                                onFailure = { resources.getString(R.string.settings_clear_cache_failed) }
                            )
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_clear_cache_confirm_action))
                }
            },
            dismissButton = {
                TextButton(enabled = !clearing, onClick = { confirmVisible = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun StorageChangeConfirmDialog(
    location: Ps3StorageLocation,
    index: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_storage_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.settings_storage_confirm_body, storageLocationLabel(location, index)))
                Text(
                    text = location.ps3Path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(shape = neonButtonShape(), onClick = onConfirm) {
                Text(stringResource(R.string.settings_storage_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
private fun StorageMigrationDialog(
    state: StorageMigrationUiState,
    inProgress: Boolean,
    onDismiss: () -> Unit
) {
    if (!state.visible) return

    val animatedProgress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "storage-migration-progress"
    )
    val hasError = state.errorMessage != null
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp.dp - 36.dp).coerceAtLeast(220.dp)

    Dialog(
        onDismissRequest = {
            if (!inProgress) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !inProgress,
            dismissOnClickOutside = !inProgress
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp)
                .heightIn(max = maxDialogHeight),
            shape = neonShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f))
        ) {
            Column(
                modifier = Modifier
                    .fadingVerticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (hasError) {
                        stringResource(R.string.settings_storage_migration_failed)
                    } else {
                        stringResource(R.string.settings_storage_migration_title)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                if (!hasError) {
                    Text(
                        text = stringResource(R.string.settings_storage_migration_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)
                )
                Text(
                    text = stringResource(
                        R.string.settings_storage_migration_count,
                        state.copiedFiles + state.skippedFiles,
                        state.totalFiles
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.currentPath?.takeIf { it.isNotBlank() }?.let { currentPath ->
                    Text(
                        text = currentPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!inProgress) {
                    Button(shape = neonButtonShape(),
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsStorageDialog(
    visible: Boolean,
    storageLocations: List<Ps3StorageLocation>,
    enabled: Boolean,
    onSelected: (Ps3StorageLocation) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = neonShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_change_storage),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (storageLocations.size > 1) {
                        stringResource(R.string.settings_storage_change_note)
                    } else {
                        stringResource(R.string.onboarding_storage_only_default)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                storageLocations.forEachIndexed { index, location ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = neonShape(18.dp),
                        color = if (location.selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (location.selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            }
                        ),
                        onClick = { if (enabled) onSelected(location) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = storageLocationLabel(location, index),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (location.selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = location.ps3Path,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (location.selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.common_close))
                }
            }
        }
    }
}

@Composable
private fun storageLocationLabel(location: Ps3StorageLocation, index: Int): String = when {
    location.removable -> stringResource(R.string.settings_storage_location_sd)
    index == 0 -> stringResource(R.string.settings_storage_location_internal)
    else -> stringResource(R.string.settings_storage_location_external)
}

@Composable
private fun aboutBlocks(): List<SettingsBlock> {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val packageInfo = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: Exception) {
            null
        }
    }
    val versionName = packageInfo?.versionName ?: "1.0.0"

    val aboutTitle = stringResource(R.string.settings_about_title)
    val communityTitle = stringResource(R.string.settings_about_community_title)
    val developerTitle = stringResource(R.string.settings_developer)
    val sourceTitle = stringResource(R.string.settings_core_source_code)
    return settingsBlocks {
        section("about", aboutTitle, name = R.string.settings_about_title) {
            row("version", searchAs(R.string.settings_about_version)) {
                LinkItem(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_about_version),
                    subtitle = stringResource(R.string.settings_about_version_value, versionName),
                    enabled = false,
                )
            }
            row("core", searchAs(R.string.settings_emulation_core)) {
                LinkItem(
                    icon = Icons.Rounded.Memory,
                    title = stringResource(R.string.settings_emulation_core),
                    subtitle = ProfileDeviceInfoProvider.CORE_VERSION,
                    enabled = false,
                )
            }
            row("body") {
                Text(
                    text = stringResource(R.string.settings_about_body_extended),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                )
            }
        }
        section("community", communityTitle, name = R.string.settings_about_community_title) {
            row("website", searchAs(R.string.settings_about_website, R.string.settings_about_website_desc)) {
                LinkItem(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.settings_about_website),
                    subtitle = stringResource(R.string.settings_about_website_desc),
                    onClick = { uriHandler.openUri(EmuCoreWebsiteUrl) }
                )
            }
            row("repository", searchAs(R.string.settings_about_repository, R.string.settings_about_repository_desc)) {
                LinkItem(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.settings_about_repository),
                    subtitle = stringResource(R.string.settings_about_repository_desc),
                    onClick = { uriHandler.openUri(EmuCoreRepositoryUrl) }
                )
            }
            row("support", searchAs(R.string.settings_about_support, R.string.settings_about_support_desc)) {
                LinkItem(
                    icon = Icons.Rounded.Favorite,
                    title = stringResource(R.string.settings_about_support),
                    subtitle = stringResource(R.string.settings_about_support_desc),
                    onClick = { uriHandler.openUri(EmuCoreSupportUrl) }
                )
            }
            row("privacy", searchAs(R.string.settings_about_privacy_policy, R.string.settings_about_privacy_policy_desc)) {
                LinkItem(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_about_privacy_policy),
                    subtitle = stringResource(R.string.settings_about_privacy_policy_desc),
                    onClick = { uriHandler.openUri(PrivacyPolicyUrl) }
                )
            }
        }
        section("developer", developerTitle, name = R.string.settings_developer) {
            row("made-by") {
                Text(
                    text = stringResource(R.string.settings_created_by_sbro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                )
            }
            row("store", searchAs(R.string.settings_play_store_profile, R.string.settings_play_store_profile_desc)) {
                LinkItem(
                    icon = Icons.Rounded.Link,
                    title = stringResource(R.string.settings_play_store_profile),
                    subtitle = stringResource(R.string.settings_play_store_profile_desc),
                    onClick = { uriHandler.openUri(SashkinAppsPlayStoreUrl) }
                )
            }
        }
        section("source", sourceTitle, name = R.string.settings_core_source_code) {
            row("source-note") {
                Text(
                    text = stringResource(R.string.settings_core_source_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
                )
            }
            row("ecc", searchAs(R.string.settings_core_source_code, R.string.settings_core_source_description)) {
                LinkItem(
                    icon = Icons.Rounded.Link,
                    title = "ECC",
                    subtitle = stringResource(R.string.settings_about_repository_desc),
                    onClick = { uriHandler.openUri(EccSourceUrl) }
                )
            }
        }
    }
}

@Composable
private fun LinkItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit = {},
    enabled: Boolean = true,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        onClick = onClick,
        enabled = enabled,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(neonShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Toggle(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onResetDefault: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null
) = SettingToggleRow(
    title = title,
    description = description,
    checked = checked,
    onCheckedChange = onCheckedChange,
    onResetDefault = onResetDefault,
    enabled = enabled,
    icon = icon
)

@Composable
private fun Chips(title: String, description: String, onResetDefault: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    SettingChoiceRow(title = title, description = description, onResetDefault = onResetDefault, content = content)

@Composable
private fun SliderRow(title: String, description: String, valueText: String, onResetDefault: () -> Unit, content: @Composable () -> Unit) =
    SettingSliderRow(title = title, description = description, valueText = valueText, onResetDefault = onResetDefault, slider = content)

@Composable
internal fun ActionRow(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().settingsJumpAnchor(title),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun VibrationTestRow(
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsSectionRowPadding)
            .settingsJumpAnchor(title),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(shape = neonButtonShape(),
                onClick = onClick,
                enabled = enabled
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_test_vibration_button))
            }
        }
    }
}

@Composable
private fun FileManagerSettingRow(onClick: () -> Unit) {
    val aside = remember { HelpAside() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .helpAside(aside, true)
            .padding(horizontal = SettingsSectionRowPadding)
            .settingsJumpAnchor(stringResource(R.string.files_title)),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(neonShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderCopy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleWithHelp(
                        text = stringResource(R.string.files_title),
                        helpText = stringResource(R.string.files_help),
                        focusRequester = aside.button,
                        returnFocusRequester = aside.row,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = stringResource(R.string.files_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppLanguageSettingRow(
    selectedLanguage: AppLanguage,
    onClick: () -> Unit
) {
    val aside = remember { HelpAside() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .helpAside(aside, true)
            .padding(horizontal = SettingsSectionRowPadding)
            .settingsJumpAnchor(stringResource(R.string.settings_app_language)),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(neonShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleWithHelp(
                        text = stringResource(R.string.settings_app_language),
                        helpText = stringResource(R.string.help_app_language),
                        focusRequester = aside.button,
                        returnFocusRequester = aside.row,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = appLanguageLabel(selectedLanguage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KeepScreenOnSettingRow(
    keepScreenOn: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsSectionRowPadding)
            .settingsJumpAnchor(stringResource(R.string.settings_keep_screen_on)),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        onClick = { onCheckedChange(!keepScreenOn) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsCardInnerPadding, vertical = SettingsCardInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(neonShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.StayCurrentPortrait,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_keep_screen_on),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings_keep_screen_on_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(colors = appSwitchColors(),
                checked = keepScreenOn,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun ClearCoverCacheSection(
    coverCacheSizeBytes: Long,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var confirmVisible by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val formattedSize = remember(coverCacheSizeBytes) {
        android.text.format.Formatter.formatShortFileSize(context, coverCacheSizeBytes)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCoverCacheSize()
    }

    SectionCard(
        title = stringResource(R.string.settings_clear_cover_cache_title),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(SettingsSectionContentPadding)
    ) {
        Text(
            text = stringResource(R.string.settings_clear_cover_cache_body),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
        )
        Text(
            text = stringResource(R.string.settings_clear_cover_cache_size, formattedSize),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        Button(shape = neonButtonShape(),
            onClick = { confirmVisible = true },
            enabled = !clearing && coverCacheSizeBytes > 0L,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(stringResource(R.string.settings_clear_cover_cache_action))
        }
        if (coverCacheSizeBytes <= 0L) {
            Text(
                text = stringResource(R.string.settings_clear_cover_cache_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (confirmVisible) {
        AlertDialog(
            onDismissRequest = { if (!clearing) confirmVisible = false },
            title = { Text(stringResource(R.string.settings_clear_cover_cache_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_cover_cache_confirm_message, formattedSize)) },
            confirmButton = {
                Button(shape = neonButtonShape(),
                    enabled = !clearing,
                    onClick = {
                        clearing = true
                        viewModel.clearCoverCache { result ->
                            clearing = false
                            confirmVisible = false
                            val message = result.fold(
                                onSuccess = { freed ->
                                    resources.getString(
                                        R.string.settings_clear_cover_cache_done,
                                        android.text.format.Formatter.formatShortFileSize(context, freed)
                                    )
                                },
                                onFailure = { resources.getString(R.string.settings_clear_cover_cache_failed) }
                            )
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_clear_cover_cache_confirm_action))
                }
            },
            dismissButton = {
                TextButton(enabled = !clearing, onClick = { confirmVisible = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun appLanguageLabel(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.settings_app_language_system)
    AppLanguage.ENGLISH -> stringResource(R.string.settings_app_language_english)
    AppLanguage.RUSSIAN -> stringResource(R.string.settings_app_language_russian)
    AppLanguage.UKRAINIAN -> stringResource(R.string.settings_app_language_ukrainian)
    AppLanguage.SPANISH -> stringResource(R.string.settings_app_language_spanish)
    AppLanguage.FRENCH -> stringResource(R.string.settings_app_language_french)
    AppLanguage.GERMAN -> stringResource(R.string.settings_app_language_german)
    AppLanguage.PORTUGUESE -> stringResource(R.string.settings_app_language_portuguese)
    AppLanguage.CHINESE -> stringResource(R.string.settings_app_language_chinese_traditional)
    AppLanguage.HINDI -> stringResource(R.string.settings_app_language_hindi)
    AppLanguage.ITALIAN -> stringResource(R.string.settings_app_language_italian)
    AppLanguage.TURKISH -> stringResource(R.string.settings_app_language_turkish)
    AppLanguage.ARABIC -> stringResource(R.string.settings_app_language_arabic)
    AppLanguage.CZECH -> stringResource(R.string.settings_app_language_czech)
    AppLanguage.PERSIAN -> stringResource(R.string.settings_app_language_persian)
    AppLanguage.INDONESIAN -> stringResource(R.string.settings_app_language_indonesian)
    AppLanguage.JAPANESE -> stringResource(R.string.settings_app_language_japanese)
    AppLanguage.KOREAN -> stringResource(R.string.settings_app_language_korean)
    AppLanguage.POLISH -> stringResource(R.string.settings_app_language_polish)
}

@Composable
private fun IntChip(
    value: Int,
    label: String,
    current: Int,
    viewModel: SettingsViewModel,
    enabled: Boolean = true,
    transform: (Ps3CoreConfig, Int) -> Ps3CoreConfig
) {
    FilterChip(modifier = Modifier.tvChosen(current == value), shape = neonChipShape(),
        selected = current == value,
        enabled = enabled,
        onClick = { viewModel.updateCoreSettings { config -> transform(config, value) } },
        colors = appFilterChipColors(),
        label = { Text(label) }
    )
}

@Composable
private fun TextChip(
    value: String,
    current: String,
    viewModel: SettingsViewModel,
    transform: (Ps3CoreConfig, String) -> Ps3CoreConfig
) = TextChip(
    value = value,
    label = value,
    current = current,
    viewModel = viewModel,
    transform = transform
)

@Composable
private fun TextChip(
    value: String,
    label: String,
    current: String,
    viewModel: SettingsViewModel,
    enabled: Boolean = true,
    transform: (Ps3CoreConfig, String) -> Ps3CoreConfig
) {
    FilterChip(modifier = Modifier.tvChosen(current == value), shape = neonChipShape(),
        selected = current == value,
        onClick = { viewModel.updateCoreSettings { config -> transform(config, value) } },
        enabled = enabled,
        colors = appFilterChipColors(),
        label = { Text(label) }
    )
}
