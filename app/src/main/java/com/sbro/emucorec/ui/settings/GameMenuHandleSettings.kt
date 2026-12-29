// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sbro.emucorec.ui.common.focusFrame
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.graphicsLayer
import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.ui.common.tvChosen
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.common.tvFocusFrame
import com.sbro.emucorec.ui.common.tvFocusGroup
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sbro.emucorec.R
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.QuickDockActionId
import com.sbro.emucorec.data.QuickDockConfig
import com.sbro.emucorec.data.QuickDockEntry
import com.sbro.emucorec.ui.common.FadingLazyRow
import com.sbro.emucorec.ui.common.SectionCard
import com.sbro.emucorec.ui.common.SyncedSlider
import com.sbro.emucorec.ui.common.appFilterChipColors
import com.sbro.emucorec.ui.common.appSliderColors
import com.sbro.emucorec.ui.common.appSwitchColors
import com.sbro.emucorec.ui.emulation.GameMenuHandleGlyph
import com.sbro.emucorec.ui.emulation.GameMenuHandleLook
import com.sbro.emucorec.ui.emulation.rememberGameMenuHandleSkin
import com.sbro.emucorec.ui.emulation.quickDockIcon
import com.sbro.emucorec.ui.emulation.quickDockLabel
import com.sbro.emucorec.ui.store.StoreEntryButton
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.style.FilterChip
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.Switch
import com.sbro.emucorec.ui.theme.style.TextButton
import kotlin.math.roundToInt

private val HandleStyleNames = listOf(
    AppPreferences.GAME_MENU_HANDLE_STYLE_PILL to R.string.game_menu_handle_style_pill,
    AppPreferences.GAME_MENU_HANDLE_STYLE_GLASS to R.string.game_menu_handle_style_glass,
    AppPreferences.GAME_MENU_HANDLE_STYLE_NEON to R.string.game_menu_handle_style_neon,
    AppPreferences.GAME_MENU_HANDLE_STYLE_TAB to R.string.game_menu_handle_style_tab,
    AppPreferences.GAME_MENU_HANDLE_STYLE_DOTS to R.string.game_menu_handle_style_dots
)

/** Settings → General: the game-menu edge tab, its quick-actions dock, look and position. */
@Composable
internal fun GameMenuEdgeHandleSection() {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val enabled by remember(preferences) { preferences.gameMenuEdgeHandleFlow }.collectAsState(initial = preferences.gameMenuEdgeHandle)
    val style by remember(preferences) { preferences.gameMenuHandleStyleFlow }.collectAsState(initial = preferences.gameMenuHandleStyle)
    val size by remember(preferences) { preferences.gameMenuHandleSizeFlow }.collectAsState(initial = preferences.gameMenuHandleSize)
    val opacity by remember(preferences) { preferences.gameMenuHandleOpacityFlow }.collectAsState(initial = preferences.gameMenuHandleOpacity)
    val left by remember(preferences) { preferences.gameMenuHandleLeftFlow }.collectAsState(initial = preferences.gameMenuHandleLeft)
    val gestures by remember(preferences) { preferences.gameMenuHandleGesturesFlow }.collectAsState(initial = preferences.gameMenuHandleGestures)
    val dockEntries by remember(preferences) { preferences.quickDockActionsFlow }.collectAsState(initial = preferences.quickDockActions)
    val position by remember(preferences) { preferences.gameMenuHandlePositionFlow }.collectAsState(initial = preferences.gameMenuHandlePosition)
    val skinId by remember(preferences) { preferences.gameMenuHandleSkinFlow }.collectAsState(initial = preferences.gameMenuHandleSkin)
    val storeSkin = rememberGameMenuHandleSkin(skinId)

    SectionCard(
        title = stringResource(R.string.game_menu_edge_handle),
        contentPadding = PaddingValues(SettingsSectionContentPadding)
    ) {
        SettingToggleRow(
            icon = Icons.Rounded.Menu,
            title = stringResource(R.string.game_menu_edge_handle),
            description = stringResource(R.string.game_menu_edge_handle_help),
            checked = enabled,
            onCheckedChange = preferences::setGameMenuEdgeHandle,
            onResetDefault = { preferences.setGameMenuEdgeHandle(true) }
        )
        if (!enabled) return@SectionCard

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.game_menu_handle_style),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
            )
            FadingLazyRow(
                modifier = Modifier.fillMaxWidth().tvFocusGroup(),
                contentPadding = PaddingValues(horizontal = SettingsSectionRowPadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // An applied Store skin replaces the built-in styles; picking a style switches back to it.
                if (storeSkin != null) {
                    item(key = "store") {
                        HandleStylePreview(
                            look = GameMenuHandleLook(style = style, sizePercent = size, opacityPercent = opacity, left = left, skin = storeSkin),
                            label = stringResource(R.string.game_menu_store_item),
                            selected = true,
                            onClick = {}
                        )
                    }
                }
                items(HandleStyleNames) { (value, label) ->
                    HandleStylePreview(
                        look = GameMenuHandleLook(style = value, sizePercent = size, opacityPercent = opacity, left = left),
                        label = stringResource(label),
                        selected = storeSkin == null && value == style,
                        onClick = {
                            preferences.setGameMenuHandleStyle(value)
                            preferences.setGameMenuHandleSkin(null)
                        }
                    )
                }
            }
            StoreEntryButton(tab = "gamemenu")
        }
        HandleChoiceRow(
            title = stringResource(R.string.game_menu_handle_gestures),
            description = stringResource(R.string.game_menu_handle_gestures_help),
            options = listOf(
                AppPreferences.GAME_MENU_HANDLE_GESTURES_TAP_DOCK to stringResource(R.string.game_menu_handle_gestures_tap_dock),
                AppPreferences.GAME_MENU_HANDLE_GESTURES_PULL_DOCK to stringResource(R.string.game_menu_handle_gestures_pull_dock),
                AppPreferences.GAME_MENU_HANDLE_GESTURES_MENU_ONLY to stringResource(R.string.game_menu_handle_gestures_menu_only),
                AppPreferences.GAME_MENU_HANDLE_GESTURES_DOCK_ONLY to stringResource(R.string.game_menu_handle_gestures_dock_only)
            ),
            selected = gestures,
            onReset = { preferences.setGameMenuHandleGestures(AppPreferences.GAME_MENU_HANDLE_GESTURES_TAP_DOCK) },
            onSelect = preferences::setGameMenuHandleGestures
        )
        if (gestures != AppPreferences.GAME_MENU_HANDLE_GESTURES_MENU_ONLY) {
            QuickDockActionsEditor(
                entries = dockEntries,
                menuLocked = gestures == AppPreferences.GAME_MENU_HANDLE_GESTURES_DOCK_ONLY,
                onChange = preferences::setQuickDockActions
            )
        }
        HandleChoiceRow(
            title = stringResource(R.string.game_menu_handle_side),
            description = stringResource(R.string.help_input_handle_side),
            options = listOf(
                0 to stringResource(R.string.game_menu_handle_side_right),
                1 to stringResource(R.string.game_menu_handle_side_left)
            ),
            selected = if (left) 1 else 0,
            onReset = { preferences.setGameMenuHandleLeft(false) },
            onSelect = { preferences.setGameMenuHandleLeft(it == 1) }
        )
        SettingSliderRow(
            title = stringResource(R.string.game_menu_handle_size),
            description = stringResource(R.string.help_input_handle_size),
            valueText = stringResource(R.string.settings_gamepad_percent_value, size),
            onResetDefault = { preferences.setGameMenuHandleSize(AppPreferences.DEFAULT_GAME_MENU_HANDLE_SIZE) }
        ) {
            SyncedSlider(
                colors = appSliderColors(),
                value = size.toFloat(),
                onValueChange = { preferences.setGameMenuHandleSize((it / 10f).roundToInt() * 10) },
                valueRange = AppPreferences.MIN_GAME_MENU_HANDLE_SIZE.toFloat()..AppPreferences.MAX_GAME_MENU_HANDLE_SIZE.toFloat(),
                steps = (AppPreferences.MAX_GAME_MENU_HANDLE_SIZE - AppPreferences.MIN_GAME_MENU_HANDLE_SIZE) / 10 - 1
            )
        }
        SettingSliderRow(
            title = stringResource(R.string.game_menu_handle_opacity),
            description = stringResource(R.string.help_input_handle_opacity),
            valueText = stringResource(R.string.settings_gamepad_percent_value, opacity),
            onResetDefault = { preferences.setGameMenuHandleOpacity(AppPreferences.DEFAULT_GAME_MENU_HANDLE_OPACITY) }
        ) {
            SyncedSlider(
                colors = appSliderColors(),
                value = opacity.toFloat(),
                onValueChange = { preferences.setGameMenuHandleOpacity((it / 5f).roundToInt() * 5) },
                valueRange = AppPreferences.MIN_GAME_MENU_HANDLE_OPACITY.toFloat()..AppPreferences.MAX_GAME_MENU_HANDLE_OPACITY.toFloat(),
                steps = (AppPreferences.MAX_GAME_MENU_HANDLE_OPACITY - AppPreferences.MIN_GAME_MENU_HANDLE_OPACITY) / 5 - 1
            )
        }
        Column(modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)) {
            Text(
                text = stringResource(R.string.game_menu_handle_move_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (position != AppPreferences.DEFAULT_GAME_MENU_HANDLE_POSITION) {
                TextButton(onClick = {
                    preferences.setGameMenuHandlePosition(AppPreferences.DEFAULT_GAME_MENU_HANDLE_POSITION)
                }) { Text(stringResource(R.string.game_menu_handle_reset_position)) }
            }
        }
    }
}

@Composable
private fun HandleChoiceRow(
    title: String,
    description: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onReset: () -> Unit,
    onSelect: (Int) -> Unit
) = SettingChoiceRow(title = title, description = description, onResetDefault = onReset) {
    options.forEach { (value, label) ->
        FilterChip(
            modifier = Modifier.tvChosen(value == selected),
            shape = neonChipShape(),
            selected = value == selected,
            onClick = { onSelect(value) },
            colors = appFilterChipColors(),
            label = { Text(label) }
        )
    }
}

/** A tiny "game screen" with the handle drawn on its edge, so each style can be judged before choosing it. */
@Composable
private fun HandleStylePreview(
    look: GameMenuHandleLook,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = neonShape(16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(width = 76.dp, height = 96.dp)
                .tvChosen(selected)
                .tvFocusFrame(shape, outlined = selected)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.6f)
            )
        ) {
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF1B2433), Color(0xFF0B0E14), Color(0xFF1E1A2B)))
                    ),
                contentAlignment = if (look.left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
            ) {
                // Previews draw at a fixed size so the cards stay comparable; the size slider still shows live.
                GameMenuHandleGlyph(look = look.copy(sizePercent = look.sizePercent.coerceAtMost(110)), progress = 0f)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
}

/** Which buttons the quick-actions dock shows and in what order (one column, at most five). */
@Composable
private fun QuickDockActionsEditor(
    entries: List<QuickDockEntry>,
    menuLocked: Boolean,
    onChange: (List<QuickDockEntry>) -> Unit
) {
    val tv = LocalTvUiEnvironment.current.enabled
    val enabledCount = entries.count { it.enabled }
    val description: @Composable () -> Unit = {
        Text(
            text = stringResource(R.string.game_dock_actions_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
        )
    }
    val buttons: @Composable () -> Unit = {
        entries.forEachIndexed { index, entry ->
            // With "quick actions only" the dock is the handle's only way to the menu, so it stays.
            val locked = menuLocked && entry.id == QuickDockActionId.MENU
            DockEditorRow(
                icon = quickDockIcon(entry.id),
                title = quickDockLabel(entry.id),
                visible = entry.enabled || locked,
                required = locked || (entry.enabled && enabledCount <= 1),
                canMoveUp = index > 0,
                canMoveDown = index < entries.lastIndex,
                onVisibleChange = { onChange(QuickDockConfig.setEnabled(entries, entry.id, it)) },
                onMoveUp = { onChange(QuickDockConfig.move(entries, index, -1)) },
                onMoveDown = { onChange(QuickDockConfig.move(entries, index, 1)) },
                // A sixth button cannot be switched on; turn another one off first.
                switchEnabled = entry.enabled || enabledCount < QuickDockConfig.MAX_VISIBLE
            )
        }
        if (entries != QuickDockConfig.DEFAULT) {
            TextButton(
                onClick = { onChange(QuickDockConfig.DEFAULT) },
                modifier = Modifier.padding(horizontal = 8.dp)
            ) { Text(stringResource(R.string.game_dock_actions_reset)) }
        }
    }
    if (!tv) {
        FoldingListCard(
            key = "quick-dock",
            icon = Icons.Rounded.Bolt,
            title = stringResource(R.string.game_dock_actions_title),
            summary = stringResource(R.string.game_dock_actions_count, enabledCount, QuickDockConfig.MAX_VISIBLE),
            modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
        ) {
            description()
            buttons()
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.game_dock_actions_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
        )
        description()
        Text(
            text = stringResource(R.string.game_dock_actions_count, enabledCount, QuickDockConfig.MAX_VISIBLE),
            style = MaterialTheme.typography.labelMedium,
            color = if (enabledCount >= QuickDockConfig.MAX_VISIBLE) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SettingsSectionRowPadding)
        )
        buttons()
    }
}

/** A card with a list that would take a whole screen: a press unfolds it, and it stays as it was left. */
@Composable
internal fun FoldingListCard(
    key: String,
    icon: ImageVector,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    var open by rememberSaveable(key) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "fold")
    val shape = neonShape(20.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusFrame(shape)
                    .clip(shape)
                    .clickable { open = !open }
                    .semantics { stateDescription = summary }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    Icons.Rounded.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = turn }
                )
            }
            AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun DockEditorRow(
    icon: ImageVector,
    title: String,
    visible: Boolean,
    required: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onVisibleChange: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    switchEnabled: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(title, modifier = Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = onMoveUp, enabled = canMoveUp) { Icon(Icons.Rounded.KeyboardArrowUp, null) }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) { Icon(Icons.Rounded.KeyboardArrowDown, null) }
            if (required) {
                Icon(
                    Icons.Rounded.Lock,
                    stringResource(R.string.settings_game_menu_required),
                    modifier = Modifier.padding(12.dp).size(20.dp)
                )
            } else {
                Switch(colors = appSwitchColors(), checked = visible, onCheckedChange = onVisibleChange, enabled = switchEnabled)
            }
        }
    }
}
