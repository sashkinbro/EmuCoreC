// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.sbro.emucorec.ui.emulation

import com.sbro.emucorec.ui.common.AppAlertDialog as AlertDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.sbro.emucorec.ui.theme.style.DropdownMenu
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.Button
import com.sbro.emucorec.ui.theme.style.OutlinedButton
import com.sbro.emucorec.ui.theme.style.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sbro.emucorec.R
import com.sbro.emucorec.ui.common.fadingHorizontalScroll
import com.sbro.emucorec.ui.theme.neon.neonShape

/** The same toolbar / Tune-card hierarchy as EmuCoreX's ControlsEditorScreen. */
@Composable
internal fun TouchControlEditorChrome(
    selectedLabel: String, selectedVisible: Boolean, selectedScalePercent: Int,
    analogMode: TouchAnalogMode?, touchAreaWidthPercent: Int, touchAreaHeightPercent: Int,
    onReset: () -> Unit, onVisibilityToggle: () -> Unit,
    onSizeDecrease: () -> Unit, onSizeIncrease: () -> Unit, onAnalogModeToggle: () -> Unit,
    onTouchAreaWidthDecrease: () -> Unit, onTouchAreaWidthIncrease: () -> Unit,
    onTouchAreaHeightDecrease: () -> Unit, onTouchAreaHeightIncrease: () -> Unit,
    onDone: () -> Unit, showDimensions: Boolean,
    canDuplicate: Boolean, canDelete: Boolean, canCombo: Boolean, canCreate: Boolean,
    showGrid: Boolean, snapToGrid: Boolean,
    onDuplicate: () -> Unit, onDelete: () -> Unit, onCombo: () -> Unit, onCreate: () -> Unit,
    onResetSelected: () -> Unit, onGridToggle: () -> Unit, onSnapToggle: () -> Unit,
    selectedOpacityPercent: Int = 100,
    onOpacityDecrease: () -> Unit = {},
    onOpacityIncrease: () -> Unit = {},
    groupSelected: Boolean = false,
    groupScalePercent: Int = 100,
    onGroupScaleDecrease: () -> Unit = {},
    onGroupScaleIncrease: () -> Unit = {},
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onOpenLayouts: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showAdjust by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    // Captured before the editor's fixed dark scheme: the accent, menus and dialogs follow the app theme.
    val appColorScheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalEditorAppColorScheme provides appColorScheme) {
    MaterialTheme(colorScheme = touchControlEditorColorScheme()) {
    Column(
        modifier.fillMaxWidth().testTag("controls_editor_panel").padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(modifier = Modifier.padding(horizontal = 16.dp), color = editorAccent().copy(alpha = .9f), shape = neonShape(16.dp)) {
            Text(
                text = stringResource(R.string.emulation_controls_editor_title),
                color = editorOnAccent(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        val toolbarScroll = rememberScrollState()
        Row(verticalAlignment = Alignment.CenterVertically) {
        // One row: the tools scroll right up to the screen edges when they do not fit, while Done
        // stays pinned on the right so it never scrolls out of reach.
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .testTag("controls_editor_toolbar")
                .fadingHorizontalScroll(toolbarScroll)
                .padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorTool(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.controls_editor_undo), "undo", onUndo, canUndo)
            EditorTool(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.controls_editor_redo), "redo", onRedo, canRedo)
            EditorTool(Icons.Rounded.RestartAlt, stringResource(R.string.controls_editor_reset_selected), "reset_selected", onResetSelected)
            if (!groupSelected) {
                EditorTool(if (selectedVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    stringResource(R.string.emulation_controls_editor_visible), "visibility", onVisibilityToggle)
                EditorTool(Icons.Rounded.Add, stringResource(R.string.controls_editor_create_combo), "create_combo", onCreate, canCreate)
                EditorTool(Icons.Rounded.ContentCopy, stringResource(R.string.controls_editor_duplicate), "duplicate", onDuplicate, canDuplicate)
            }
            EditorTool(Icons.Rounded.Tune, stringResource(R.string.emulation_controls_editor_size), "adjust", { showAdjust = !showAdjust }, active = showAdjust)
            if (analogMode != null) {
                EditorTool(Icons.Rounded.TouchApp, stringResource(R.string.emulation_controls_editor_touch_area_mode), "analog_mode", onAnalogModeToggle,
                    active = analogMode == TouchAnalogMode.TouchArea)
            }
            EditorTool(Icons.Rounded.GridOn, stringResource(R.string.controls_editor_grid), "grid", onGridToggle, active = showGrid)
            EditorTool(Icons.Rounded.Grid4x4, stringResource(R.string.controls_editor_snap), "snap", onSnapToggle, active = snapToGrid)
            Box {
                EditorTool(Icons.Rounded.MoreVert, stringResource(R.string.controls_editor_more), "more", { moreOpen = true }, active = moreOpen)
                AppThemed {
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.controls_editor_layouts)) },
                        leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                        onClick = { moreOpen = false; onOpenLayouts() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.controls_editor_reset_all)) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                        onClick = { moreOpen = false; confirmResetAll = true }
                    )
                }
                }
            }
        }
        Button(onClick = onDone, modifier = Modifier.padding(end = 16.dp).testTag("controls_editor_done"), shape = neonShape(16.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = editorAccent(), contentColor = editorOnAccent())) {
            Text(stringResource(R.string.emulation_controls_editor_done))
        }
        }
        if (showAdjust) {
            Surface(modifier = Modifier.weight(1f, fill = false).padding(horizontal = 12.dp),
                color = Color(0xFF111827).copy(alpha = .92f), shape = neonShape(16.dp)) {
                Column(Modifier.widthIn(max = 340.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selectedLabel, Modifier.weight(1f), color = Color.White, maxLines = 1,
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { showAdjust = false }, modifier = Modifier.size(26.dp).testTag("controls_editor_adjust_close")) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.emulation_controls_editor_done), tint = Color.White)
                        }
                    }
                    if (groupSelected) {
                        EditorStepper(stringResource(R.string.emulation_controls_editor_percent, groupScalePercent),
                            onGroupScaleDecrease, onGroupScaleIncrease,
                            minusEnabled = groupScalePercent > GROUP_SCALE_MIN_PERCENT,
                            plusEnabled = groupScalePercent < GROUP_SCALE_MAX_PERCENT)
                    } else {
                        EditorStepper(stringResource(R.string.emulation_controls_editor_percent, selectedScalePercent),
                            onSizeDecrease, onSizeIncrease, minusEnabled = selectedScalePercent > 35, plusEnabled = selectedScalePercent < 250)
                        if (showDimensions) {
                            EditorStepper(stringResource(R.string.emulation_controls_editor_width) + " $touchAreaWidthPercent%",
                                onTouchAreaWidthDecrease, onTouchAreaWidthIncrease, minusEnabled = touchAreaWidthPercent > 50, plusEnabled = touchAreaWidthPercent < 300)
                            EditorStepper(stringResource(R.string.emulation_controls_editor_height) + " $touchAreaHeightPercent%",
                                onTouchAreaHeightDecrease, onTouchAreaHeightIncrease, Modifier.testTag("controls_editor_height_row"),
                                minusEnabled = touchAreaHeightPercent > 50, plusEnabled = touchAreaHeightPercent < 300)
                        }
                        EditorStepper(stringResource(R.string.controls_editor_opacity_value, selectedOpacityPercent),
                            onOpacityDecrease, onOpacityIncrease,
                            minusEnabled = selectedOpacityPercent > CONTROL_OPACITY_MIN,
                            plusEnabled = selectedOpacityPercent < CONTROL_OPACITY_MAX)
                    }
                }
            }
        } else if (canCombo) {
            Surface(modifier = Modifier.padding(horizontal = 12.dp), color = Color(0xFF111827).copy(alpha = .82f), shape = neonShape(16.dp)) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCombo, modifier = Modifier.testTag("controls_editor_combo"), shape = neonShape(14.dp),
                        colors = editorButtonColors()) { Text(stringResource(R.string.controls_editor_combo)) }
                    if (canDelete) {
                        EditorTool(Icons.Rounded.Delete, stringResource(R.string.controls_editor_delete), "delete", { confirmDelete = true })
                    }
                }
            }
        }
    }
    if (confirmDelete && canDelete) AppThemed {
        AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text(stringResource(R.string.controls_editor_delete)) },
            text = { Text(selectedLabel) }, confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }, modifier = Modifier.testTag("controls_editor_confirm_delete_custom")) {
                    Text(stringResource(R.string.controls_editor_delete))
                }
            }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } })
    }
    if (confirmResetAll) AppThemed {
        AlertDialog(onDismissRequest = { confirmResetAll = false }, title = { Text(stringResource(R.string.controls_editor_reset_all)) },
            text = { Text(stringResource(R.string.controls_editor_reset_all_confirm)) }, confirmButton = {
                TextButton(onClick = { confirmResetAll = false; onReset() }, modifier = Modifier.testTag("controls_editor_confirm_reset_all")) {
                    Text(stringResource(R.string.emulation_controls_editor_reset))
                }
            }, dismissButton = { TextButton(onClick = { confirmResetAll = false }) { Text(stringResource(R.string.common_cancel)) } })
    }
    }
    }
}

private val LocalEditorAppColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

/** Menus and dialogs are app UI: they take the app theme, not the editor's fixed dark scheme. */
@Composable
private fun AppThemed(content: @Composable () -> Unit) {
    val scheme = LocalEditorAppColorScheme.current ?: MaterialTheme.colorScheme
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

@Composable
private fun editorAccent(): Color = LocalEditorAppColorScheme.current?.primary ?: Color(0xFF3565FF)

@Composable
private fun editorOnAccent(): Color = LocalEditorAppColorScheme.current?.onPrimary ?: Color.White

/**
 * The editor is a dark overlay drawn over gameplay with its own fixed palette, so it gets a fixed dark color scheme:
 * theme-aware widgets inside it (chips, buttons, switches) would otherwise take a light theme's dark text and vanish
 * on the dark panels. Shapes and UI style still follow the active theme.
 */
private fun touchControlEditorColorScheme() = darkColorScheme(
    primary = Color(0xFF7C9BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3565FF),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF9DB3FF),
    onSecondary = Color(0xFF0D1424),
    secondaryContainer = Color(0xFF3565FF),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF86D7FF),
    onTertiary = Color(0xFF0D1424),
    background = Color(0xFF0D1424),
    onBackground = Color.White,
    surface = Color(0xFF111827),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color.White.copy(alpha = 0.74f),
    surfaceContainerLowest = Color(0xFF0A101C),
    surfaceContainerLow = Color(0xFF0F1626),
    surfaceContainer = Color(0xFF141C2E),
    surfaceContainerHigh = Color(0xFF1A2338),
    surfaceContainerHighest = Color(0xFF212B42),
    outline = Color.White.copy(alpha = 0.34f),
    outlineVariant = Color.White.copy(alpha = 0.18f)
)

@Composable
private fun editorButtonColors(active: Boolean = false) = ButtonDefaults.outlinedButtonColors(
    containerColor = if (active) editorAccent().copy(alpha = .78f) else Color.White.copy(alpha = .08f),
    contentColor = if (active) editorOnAccent() else Color.White, disabledContentColor = Color.White.copy(alpha = .38f)
)

@Composable
private fun EditorTool(icon: ImageVector, label: String, tag: String, onClick: () -> Unit, enabled: Boolean = true, active: Boolean = false) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag("controls_editor_$tag"),
        shape = neonShape(16.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), colors = editorButtonColors(active)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun EditorStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier,
                          minusEnabled: Boolean = true, plusEnabled: Boolean = true) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onMinus, enabled = minusEnabled, shape = neonShape(14.dp), colors = editorButtonColors(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = "−", modifier = Modifier.size(16.dp))
        }
        Text(value, Modifier.weight(1f).padding(horizontal = 8.dp), color = Color.White,
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onClick = onPlus, enabled = plusEnabled, shape = neonShape(14.dp), colors = editorButtonColors(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = "+", modifier = Modifier.size(16.dp))
        }
    }
}
