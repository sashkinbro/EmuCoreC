// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Speed
import com.sbro.emucorec.core.MotionKind
import com.sbro.emucorec.core.AnimationSpeeds
import com.sbro.emucorec.ui.common.sliderHelp
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.ui.common.sliderGroup
import com.sbro.emucorec.ui.common.SliderFocus
import com.sbro.emucorec.ui.common.DestructiveConfirmDialog
import com.sbro.emucorec.ui.common.SyncedSlider
import com.sbro.emucorec.ui.common.appSliderColors
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ZoomIn
import com.sbro.emucorec.ui.theme.style.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.material3.Text
import com.sbro.emucorec.ui.theme.style.TextButton
import com.sbro.emucorec.ui.common.appFilterChipColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sbro.emucorec.R
import com.sbro.emucorec.core.staysWhenScaled
import com.sbro.emucorec.data.AppFont
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.CustomizationSettings
import com.sbro.emucorec.ui.common.COVER_ART_ASPECT_RATIO
import com.sbro.emucorec.ui.common.SectionCard
import com.sbro.emucorec.ui.common.TitleWithHelp
import com.sbro.emucorec.ui.store.StoreEntryButton
import com.sbro.emucorec.ui.theme.ThemeMode
import com.sbro.emucorec.ui.library.LibraryGridSizing
import java.io.File
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonPillShape
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.common.safeLaunch
import com.sbro.emucorec.ui.common.showNoDocumentPickerMessage

@Composable
internal fun customizationBlocks(
    settings: CustomizationSettings,
    viewModel: SettingsViewModel
): List<SettingsBlock> {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val themeMode by preferences.themeModeFlow.collectAsState(initial = preferences.themeMode)
    val themePackageId by preferences.themePackageIdFlow.collectAsState(initial = preferences.themePackageId)
    val installedThemePackages by remember(context) {
        com.sbro.emucorec.data.theme.ThemePackageRepository.getInstance(context)
    }.installed.collectAsState()
    val themeLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language ?: "en"
    val backgroundImported = stringResource(R.string.customization_background_imported)
    val backgroundFailed = stringResource(R.string.customization_background_failed)
    val fontImported = stringResource(R.string.customization_font_imported)
    val fontFailed = stringResource(R.string.customization_font_failed)
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        viewModel.importCustomizationBackground(uri) { result ->
            Toast.makeText(
                context,
                if (result.isSuccess) backgroundImported else backgroundFailed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        viewModel.importCustomFont(uri) { result ->
            Toast.makeText(
                context,
                if (result.isSuccess) fontImported else fontFailed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val touch = touchSettingsShown()
    if (showResetDialog) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.customization_reset_confirm_title),
            message = stringResource(R.string.customization_reset_confirm_body),
            confirmLabel = stringResource(R.string.customization_reset_action),
            onConfirm = {
                viewModel.resetCustomization()
                showResetDialog = false
            },
            onDismissRequest = { showResetDialog = false },
            icon = Icons.Rounded.Restore
        )
    }
    val speeds by viewModel.animationSpeeds.collectAsState()
    return settingsBlocks {
        block("preview") {
            CustomizationPreview(settings)
        }
        block("theme", searchAs(R.string.settings_theme, R.string.customization_theme_help, R.string.help_app_theme, R.string.settings_theme_system, R.string.settings_theme_light, R.string.settings_theme_dark, R.string.settings_theme_neon), searchAs(R.string.settings_live_theme_background, R.string.settings_live_theme_background_help), name = R.string.settings_theme) {
            SectionCard(
                title = stringResource(R.string.settings_theme),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                TitleWithHelp(
                    text = stringResource(R.string.customization_theme_help),
                    helpText = stringResource(R.string.help_app_theme),
                    helpTitle = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeChip(
                        selected = themeMode == ThemeMode.SYSTEM,
                        label = stringResource(R.string.settings_theme_system),
                        onClick = { preferences.themeMode = ThemeMode.SYSTEM }
                    )
                    ThemeChip(
                        selected = themeMode == ThemeMode.LIGHT,
                        label = stringResource(R.string.settings_theme_light),
                        onClick = { preferences.themeMode = ThemeMode.LIGHT }
                    )
                    ThemeChip(
                        selected = themeMode == ThemeMode.DARK,
                        label = stringResource(R.string.settings_theme_dark),
                        onClick = { preferences.themeMode = ThemeMode.DARK }
                    )
                    ThemeChip(
                        selected = themeMode == ThemeMode.NEON,
                        label = stringResource(R.string.settings_theme_neon),
                        onClick = { preferences.themeMode = ThemeMode.NEON }
                    )
                    installedThemePackages.filter { it.isSupported }.forEach { pkg ->
                        ThemeChip(
                            selected = themeMode == ThemeMode.PACKAGE && themePackageId == pkg.id,
                            label = pkg.spec.displayName(themeLocale),
                            onClick = { preferences.applyThemePackage(pkg.id) }
                        )
                    }
                }
                StoreEntryButton(tab = "themes")
                LiveThemeBackgroundsToggle()
            }
        }
        block("background", searchAs(R.string.customization_home_background, R.string.customization_background_help, R.string.customization_background_select), name = R.string.customization_home_background) {
            SectionCard(
                title = stringResource(R.string.customization_home_background),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                CustomizationActionRow(
                    icon = if (settings.backgroundPath == null) {
                        Icons.Rounded.Image
                    } else {
                        Icons.Rounded.CheckCircle
                    },
                    title = stringResource(
                        if (settings.backgroundPath == null) {
                            R.string.customization_background_select
                        } else {
                            R.string.customization_background_selected
                        }
                    ),
                    subtitle = settings.backgroundPath?.let { File(it).name }
                        ?: stringResource(R.string.customization_background_default),
                    selected = settings.backgroundPath != null,
                    onClick = { backgroundPicker.safeLaunch(arrayOf("image/*", "video/*")) { context.showNoDocumentPickerMessage() } }
                )
                CustomizationHelpText(stringResource(R.string.customization_background_help))
                StoreEntryButton(tab = "wallpapers")
            }
        }
        block("library-layout", searchAs(R.string.customization_cover_size, R.string.customization_cover_size_help), name = R.string.customization_library_layout) {
            SectionCard(
                title = stringResource(R.string.customization_library_layout),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                CustomizationSlider(
                    title = stringResource(R.string.customization_cover_size),
                    help = stringResource(R.string.customization_cover_size_help),
                    valueLabel = stringResource(
                        R.string.customization_percent_value,
                        settings.coverSizePercent
                    ),
                    value = settings.coverSizePercent,
                    range = CustomizationSettings.MIN_COVER_SIZE_PERCENT..
                        CustomizationSettings.MAX_COVER_SIZE_PERCENT,
                    onValueChange = viewModel::updateCoverSizePercent
                )
            }
        }
        if (touch) block("touch-style", searchAs(R.string.settings_customization_touch_controls_style, R.string.settings_customization_touch_controls_help), searchAs(R.string.settings_customization_touch_press_effect, R.string.settings_customization_touch_press_effect_help), name = R.string.settings_customization_touch_controls_section) {
                TouchControlStyleSection(
                    settings = settings,
                    onStyleSelected = viewModel::updateTouchControlVisualStyle,
                    onPressEffectSelected = viewModel::updateTouchControlPressEffect
                )
                StoreEntryButton(tab = "controls")
        }
        block(
            "drawer-style",
            searchAs(R.string.settings_customization_drawer_style, R.string.settings_customization_drawer_help),
            searchAs(
                R.string.settings_customization_drawer_section, R.string.nav_library, R.string.nav_ps3_mode, R.string.nav_setup,
                R.string.nav_catalog, R.string.hub_title, R.string.nav_achievements, R.string.nav_profile, R.string.discord_title,
                R.string.shell_launch_system_menu, R.string.shell_install_content, R.string.nav_game_manager,
                R.string.nav_play_time, R.string.nav_save_manager, R.string.nav_save_states, R.string.nav_patches,
                R.string.nav_settings, R.string.projects_title, R.string.feedback_title,
                R.string.settings_customization_drawer_summary
            ),
            name = R.string.settings_customization_drawer_section
        ) {
            DrawerStyleSection(
                selected = settings.drawerVisualStyle,
                onSelected = viewModel::updateDrawerVisualStyle
            ) {
                DrawerItemsEditor(
                    hidden = settings.hiddenDrawerItems,
                    order = settings.drawerItemOrder,
                    onVisibleChange = viewModel::setDrawerItemVisible,
                    onSwap = viewModel::swapDrawerItems
                )
            }
        }
        block("menu-style", searchAs(R.string.settings_game_menu_tab, R.string.settings_game_menu_layout_help), name = R.string.settings_game_menu_tab) {
            GameMenuStyleSection(
                selected = settings.gameMenuLayoutStyle,
                onSelected = viewModel::updateGameMenuLayoutStyle
            )
        }
        block("menu-motion", searchAs(R.string.game_menu_motion, R.string.game_menu_motion_help)) {
            GameMenuMotionPicker()
        }
        block("fonts", searchAs(R.string.customization_app_font, R.string.customization_font_help, R.string.customization_font_system), searchAs(R.string.customization_import_font, R.string.customization_import_font_hint), searchAs(R.string.customization_text_size, R.string.customization_text_size_help), searchAs(R.string.customization_interface_scale, R.string.customization_interface_scale_help), name = R.string.customization_text_and_fonts) {
            SectionCard(
                title = stringResource(R.string.customization_text_and_fonts),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                TitleWithHelp(
                    text = stringResource(R.string.customization_app_font),
                    helpText = stringResource(R.string.customization_font_help),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FontChip(
                        selected = settings.appFont == AppFont.SYSTEM,
                        label = stringResource(R.string.customization_font_system),
                        onClick = { viewModel.updateAppFont(AppFont.SYSTEM) }
                    )
                    FontChip(
                        selected = settings.appFont == AppFont.RUBIK,
                        label = "Rubik",
                        onClick = { viewModel.updateAppFont(AppFont.RUBIK) }
                    )
                    FontChip(
                        selected = settings.appFont == AppFont.EXO2,
                        label = "Exo 2",
                        onClick = { viewModel.updateAppFont(AppFont.EXO2) }
                    )
                    if (settings.customFontPath != null) {
                        FontChip(
                            selected = settings.appFont == AppFont.CUSTOM,
                            label = stringResource(R.string.customization_font_custom),
                            onClick = { viewModel.updateAppFont(AppFont.CUSTOM) }
                        )
                    }
                }
                CustomizationActionRow(
                    icon = Icons.Rounded.Folder,
                    title = stringResource(R.string.customization_import_font),
                    subtitle = stringResource(R.string.customization_import_font_hint),
                    onClick = { fontPicker.safeLaunch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype")) { context.showNoDocumentPickerMessage() } }
                )
                StoreEntryButton(tab = "fonts")
                CustomizationSlider(
                    title = stringResource(R.string.customization_text_size),
                    help = stringResource(R.string.customization_text_size_help),
                    valueLabel = stringResource(
                        R.string.customization_percent_value,
                        settings.textSizePercent
                    ),
                    value = settings.textSizePercent,
                    range = CustomizationSettings.MIN_TEXT_SIZE_PERCENT..
                        CustomizationSettings.MAX_TEXT_SIZE_PERCENT,
                    onValueChange = viewModel::updateTextSizePercent
                )
                InterfaceScaleSlider(settings.interfaceScalePercent, viewModel::updateInterfaceScalePercent)
            }
        }
        block(
            "animations",
            searchAs(R.string.settings_animation_speed, R.string.settings_animation_speed_help),
            searchAs(
                R.string.settings_animation_separate, R.string.settings_animation_screens, R.string.settings_animation_pages,
                R.string.settings_animation_windows, R.string.settings_animation_game_menu, R.string.settings_animation_decorations
            ),
            name = R.string.settings_animations_section
        ) {
            SectionCard(
                title = stringResource(R.string.settings_animations_section),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                val names = listOf(
                    R.string.settings_animation_off, R.string.settings_animation_very_fast, R.string.settings_animation_fast,
                    R.string.settings_animation_normal, R.string.settings_animation_slow, R.string.settings_animation_very_slow
                )
                SettingChoiceRow(
                    title = stringResource(R.string.settings_animation_speed),
                    description = stringResource(R.string.settings_animation_speed_help),
                    onResetDefault = { viewModel.setAnimationSpeed(AnimationSpeeds.NORMAL) }
                ) {
                    AnimationSpeeds.PRESETS.forEachIndexed { index, preset ->
                        FontChip(
                            selected = speeds.all == preset,
                            label = stringResource(names[index]),
                            onClick = { viewModel.setAnimationSpeed(preset) }
                        )
                    }
                }
                val changed = MotionKind.entries.count { speeds.of(it) != AnimationSpeeds.NORMAL }
                FoldingListCard(
                    key = "animation-separate",
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.settings_animation_separate),
                    summary = if (changed == 0) stringResource(R.string.settings_animation_separate_none)
                    else stringResource(R.string.settings_animation_separate_changed, changed)
                ) {
                    val off = stringResource(R.string.settings_animation_off)
                    Column(Modifier.padding(horizontal = 14.dp)) {
                        MotionKind.entries.forEach { kind ->
                            val speed = speeds.of(kind)
                            SettingSliderRow(
                                title = stringResource(kind.title),
                                description = stringResource(kind.help),
                                valueText = if (speed == 0f) off else "${formatTimes(speed)}x",
                                onResetDefault = { viewModel.setAnimationSpeed(kind, AnimationSpeeds.NORMAL) }
                            ) {
                                SyncedSlider(
                                    colors = appSliderColors(),
                                    value = speed,
                                    onValueChange = { viewModel.setAnimationSpeed(kind, it) },
                                    valueRange = 0f..AnimationSpeeds.MAX,
                                    steps = 11
                                )
                            }
                        }
                    }
                }
            }
        }
        block("reset", searchAs(R.string.customization_reset, R.string.customization_reset_description), name = R.string.customization_reset_section) {
            SectionCard(
                title = stringResource(R.string.customization_reset_section),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                CustomizationActionRow(
                    icon = Icons.Rounded.Restore,
                    title = stringResource(R.string.customization_reset),
                    subtitle = stringResource(R.string.customization_reset_description),
                    onClick = { showResetDialog = true }
                )
            }
        }
    }
}

private val MotionKind.title: Int
    get() = when (this) {
        MotionKind.SCREENS -> R.string.settings_animation_screens
        MotionKind.PAGES -> R.string.settings_animation_pages
        MotionKind.WINDOWS -> R.string.settings_animation_windows
        MotionKind.GAME_MENU -> R.string.settings_animation_game_menu
        MotionKind.DECORATIONS -> R.string.settings_animation_decorations
    }

private val MotionKind.help: Int
    get() = when (this) {
        MotionKind.SCREENS -> R.string.settings_animation_screens_help
        MotionKind.PAGES -> R.string.settings_animation_pages_help
        MotionKind.WINDOWS -> R.string.settings_animation_windows_help
        MotionKind.GAME_MENU -> R.string.settings_animation_game_menu_help
        MotionKind.DECORATIONS -> R.string.settings_animation_decorations_help
    }

/** 0.5, 1, 1.25: the number without the zeros a float would carry. */
private fun formatTimes(value: Float): String =
    ((value * 100).roundToInt() / 100.0).toBigDecimal().stripTrailingZeros().toPlainString()

@Composable
private fun CustomizationHelpText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ThemeChip(
    selected: Boolean,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    FilterChip(modifier = Modifier.tvChosen(selected), colors = appFilterChipColors(), shape = neonChipShape(),
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) }
    )
}

@Composable
private fun CustomizationPreview(settings: CustomizationSettings) {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val containerWidthDp = with(density) { windowInfo.containerSize.width.toDp() }
    val coverScale = settings.coverSizePercent / 100f
    val columns = remember(containerWidthDp, settings.coverSizePercent) {
        LibraryGridSizing.columnsForWidth(
            containerWidthDp.value,
            settings.coverSizePercent
        )
    }
    SectionCard(
        title = stringResource(R.string.customization_preview_title),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            shape = neonShape(26.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.app_name_emucorec),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = neonPillShape(),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.customization_games_per_row,
                                columns,
                                columns
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.customization_preview_subtitle),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        8.dp,
                        Alignment.CenterHorizontally
                    ),
                    verticalAlignment = Alignment.Bottom
                ) {
                    repeat(columns) { index ->
                        val colors = listOf(
                            Color(0xFF17345E),
                            Color(0xFF30255C),
                            Color(0xFF704054),
                            Color(0xFF225C55)
                        )
                        Surface(
                            modifier = Modifier
                                .width(52.dp * coverScale)
                                .aspectRatio(COVER_ART_ASPECT_RATIO),
                            shape = neonShape(12.dp),
                            color = colors[index % colors.size]
                        ) {}
                    }
                }
            }
        }
    }
}

/** Everything on the screen changes with it, so the new size comes when the slider is let go. */
@Composable
private fun InterfaceScaleSlider(value: Int, onValueChange: (Int) -> Unit) {
    var shown by remember(value) { mutableIntStateOf(value) }
    Box(Modifier.staysWhenScaled()) {
        CustomizationSlider(
            title = stringResource(R.string.customization_interface_scale),
            help = stringResource(R.string.customization_interface_scale_help),
            valueLabel = stringResource(R.string.customization_percent_value, shown),
            value = shown,
            range = CustomizationSettings.MIN_INTERFACE_SCALE_PERCENT..CustomizationSettings.MAX_INTERFACE_SCALE_PERCENT,
            onValueChange = { shown = it },
            icon = Icons.Rounded.ZoomIn,
            onValueChangeFinished = { if (shown != value) onValueChange(shown) }
        )
    }
}

@Composable
private fun CustomizationSlider(
    title: String,
    help: String,
    valueLabel: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.TextFields
) {
    val sliderFocus = remember { SliderFocus() }
    Column(modifier = Modifier.sliderGroup(sliderFocus), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                TitleWithHelp(
                    text = title,
                    helpText = help,
                    modifier = Modifier.sliderHelp(sliderFocus),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(valueLabel, color = MaterialTheme.colorScheme.primary)
            }
        }
        SyncedSlider(colors = appSliderColors(),
            value = value.toFloat(),
            onValueChange = { raw ->
                val stepped = ((raw.toInt() + 2) / 5) * 5
                onValueChange(stepped.coerceIn(range))
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = ((range.last - range.first) / 5 - 1).coerceAtLeast(0),
            onValueChangeFinished = onValueChangeFinished
        )
    }
}

@Composable
private fun FontChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    FilterChip(modifier = Modifier.tvChosen(selected), colors = appFilterChipColors(), shape = neonChipShape(),
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}

@Composable
private fun CustomizationActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(22.dp),
        color = if (selected) {
            accent.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        },
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) accent.copy(alpha = 0.72f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = neonShape(16.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                )
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
