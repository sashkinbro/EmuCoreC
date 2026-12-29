// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import com.sbro.emucorec.ui.common.helpAside
import com.sbro.emucorec.ui.common.HelpAside
import com.sbro.emucorec.tv.LocalTvFilePicker
import com.sbro.emucorec.tv.TvFilePurpose
import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.ui.common.focusFrame
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.sbro.emucorec.ui.common.tvFocusGroup
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.ui.common.tvBackToTabs
import com.sbro.emucorec.ui.common.sliderHelp
import com.sbro.emucorec.ui.common.sliderCardFocus
import com.sbro.emucorec.ui.common.nameFocus
import com.sbro.emucorec.ui.common.followSelected
import com.sbro.emucorec.ui.common.SliderFocus
import com.sbro.emucorec.ui.common.ProvideGamepadShoulderActions
import com.sbro.emucorec.tv.TvPageStart
import com.sbro.emucorec.ui.common.NameAndChoices
import com.sbro.emucorec.ui.common.DestructiveConfirmDialog
import com.sbro.emucorec.ui.common.FadingLazyRow
import com.sbro.emucorec.ui.common.fadingHorizontalScroll
import com.sbro.emucorec.ui.emulation.rememberSecondaryDisplay
import androidx.compose.material.icons.rounded.OndemandVideo
import com.sbro.emucorec.ui.common.appSwitchColors
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import com.sbro.emucorec.core.InstallStateBus
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.ui.common.AppAlertDialog as AlertDialog
import com.sbro.emucorec.ui.theme.style.Button
import com.sbro.emucorec.ui.theme.style.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.sbro.emucorec.ui.theme.style.FilterChip
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.Switch
import androidx.compose.material3.Text
import com.sbro.emucorec.ui.theme.style.TextButton
import com.sbro.emucorec.ui.common.appFilterChipColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorec.R
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.material.icons.rounded.Search
import com.sbro.emucorec.ui.profile.CloudProfilesDialog
import com.sbro.emucorec.ui.common.AppMenuDivider
import com.sbro.emucorec.ui.common.AppMenuItem
import com.sbro.emucorec.ui.common.AppMenu
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.BackHandler
import com.sbro.emucorec.core.Ps3CoreConfig
import com.sbro.emucorec.ui.common.StickyTabHeader
import com.sbro.emucorec.ui.common.stickyTabTopInset
import com.sbro.emucorec.ui.common.rememberStickyTabHeaderPinned
import com.sbro.emucorec.ui.common.NavigationBackButton
import com.sbro.emucorec.ui.common.TitleWithHelp
import com.sbro.emucorec.ui.common.rememberDebouncedClick
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.theme.neon.neonButtonShape
import com.sbro.emucorec.ui.common.safeLaunch
import com.sbro.emucorec.ui.common.showNoDocumentPickerMessage
import com.sbro.emucorec.ui.common.FadingLazyColumn

private val SettingsRowHorizontalPadding = ScreenHorizontalPadding
private val SettingsRowInnerHorizontalPadding = 14.dp
private val SettingsRowInnerVerticalPadding = 10.dp

enum class SettingsTab(@param:StringRes val titleRes: Int, val icon: ImageVector) {
    General(R.string.settings_tab_general, Icons.Rounded.Tune),
    Customization(R.string.settings_tab_customization, Icons.Rounded.Palette),
    Graphics(R.string.settings_tab_graphics, Icons.Rounded.GraphicEq),
    Overlay(R.string.settings_tab_overlay, Icons.Rounded.Vibration),
    Audio(R.string.settings_tab_audio, Icons.AutoMirrored.Rounded.VolumeUp),
    Controls(R.string.settings_tab_controls, Icons.Rounded.Gamepad),
    Storage(R.string.settings_tab_storage, Icons.Rounded.Storage),
    Network(R.string.settings_tab_network, Icons.Rounded.Public),
    Advanced(R.string.settings_tab_advanced, Icons.Rounded.SettingsSuggest),
    DualScreen(R.string.settings_dual_screen_tab, Icons.Rounded.OndemandVideo),
    Updates(R.string.settings_tab_updates, Icons.Rounded.SystemUpdateAlt),
    About(R.string.settings_tab_about, Icons.Rounded.Info),
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    initialTab: SettingsTab = SettingsTab.General,
    onBackClick: () -> Unit,
    onOpenLanguageSettings: () -> Unit,
    onOpenFileManager: () -> Unit = {},
    onOpenGpuDriverSettings: () -> Unit = {},
    onOpenTouchControlsEditor: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val defaults = remember { Ps3CoreConfig() }
    val secondaryDisplay = rememberSecondaryDisplay()
    val tvUi = LocalTvUiEnvironment.current.enabled
    val preferences = remember(context) { AppPreferences(context) }
    val lookValue by preferences.settingsLookFlow.collectAsState(initial = preferences.settingsLook)
    // A TV has the tabs alone.
    val look = if (tvUi) SettingsLook.TABS else SettingsLook.of(lookValue)
    val tabs = remember(secondaryDisplay != null) {
        SettingsTab.entries.filter { it != SettingsTab.DualScreen || secondaryDisplay != null }
    }
    val pages = rememberSettingsPagesState(tabs, initialTab, direct = initialTab != SettingsTab.General)
    // The pages get them before they are laid out, so that a tab this device does not have never shows.
    remember(pages, tabs) { pages.tabs.update(tabs) }
    val scope = rememberCoroutineScope()
    val tabFocus = remember { FocusRequester() }
    TvPageStart { tabFocus.requestFocus() }
    fun openTab(tab: SettingsTab) {
        if (tvUi) pages.tabs.snapTo(tab) else pages.tabs.goTo(tab, scope)
    }
    fun openSection(tab: SettingsTab) {
        pages.tabs.snapTo(tab)
        pages.openedDirectly = false
        pages.sectionOpen = true
    }
    /** From outside the tabs: in the list of sections it opens the section too. */
    fun jumpTo(tab: SettingsTab) {
        if (look == SettingsLook.SECTIONS && !pages.sectionOpen) openSection(tab) else openTab(tab)
    }
    fun step(by: Int) {
        val at = tabs.indexOf(pages.tabs.aimedAt).coerceAtLeast(0)
        // From inside a page the focus goes up first, to the tabs.
        if (!tvUi && look == SettingsLook.TABS) { runCatching { tabFocus.requestFocus() } }

        openTab(tabs[(at + by + tabs.size) % tabs.size])
    }
    // Over the list of sections there is nothing to turn.
    ProvideGamepadShoulderActions(
        enabled = look == SettingsLook.TABS || pages.sectionOpen,
        everywhere = true,
        onPrevious = { step(-1) },
        onNext = { step(1) }
    )

    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val backupCreatedMessage = stringResource(R.string.settings_backup_created)

    val tvFiles = LocalTvFilePicker.current
    val gameFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val prefs = AppPreferences(context)
            prefs.addGameDirectory(uri.toString())
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            InstallStateBus.notifyCompleted()
            Toast.makeText(context, R.string.settings_library_folder_added, Toast.LENGTH_SHORT).show()
        }
    }
    val backupFailedMessage = stringResource(R.string.settings_backup_failed)
    val restoreCompletedMessage = stringResource(R.string.settings_backup_restored)
    val restoreFailedMessage = stringResource(R.string.settings_backup_restore_failed)

    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        viewModel.exportSettingsBackup(uri) { result ->
            Toast.makeText(
                context,
                if (result.isSuccess) backupCreatedMessage else backupFailedMessage,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        viewModel.restoreSettingsBackup(uri) { result ->
            Toast.makeText(
                context,
                if (result.isSuccess) restoreCompletedMessage else restoreFailedMessage,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val createBackupClick = rememberDebouncedClick { backupPicker.safeLaunch("emucorec-settings-backup.json") { context.showNoDocumentPickerMessage() } }
    val backClick = rememberDebouncedClick(onClick = onBackClick)
    val resetSettingsClick = rememberDebouncedClick(onClick = viewModel::resetCoreSettingsToDefaults)
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showRestoreBackupDialog by rememberSaveable { mutableStateOf(false) }
    var showDriveBackupDialog by rememberSaveable { mutableStateOf(false) }
    // Null while the search is closed.
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var searchJump by remember { mutableStateOf<SettingsJump?>(null) }
    val addGameFolder: () -> Unit = {
        tvFiles?.expect(TvFilePurpose.GAMES)
        gameFolderLauncher.safeLaunch(null) { context.showNoDocumentPickerMessage() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val stickyInset = stickyTabTopInset()
        // A section another screen led to goes back to that screen; one opened here goes back to the list.
        val toSections = look == SettingsLook.SECTIONS && pages.sectionOpen && !pages.openedDirectly
        val closeSection = { pages.sectionOpen = false }
        BackHandler(enabled = toSections) { closeSection() }
        val sectionList = look == SettingsLook.SECTIONS && !pages.sectionOpen
        val topBar = @Composable {
            val current = stringResource(pages.tabs.current.titleRes)
            val settings = stringResource(R.string.settings_title)
            SettingsCompactTopBar(
                title = if (look == SettingsLook.SECTIONS && !sectionList) current else settings,
                subtitle = when {
                    sectionList -> stringResource(R.string.settings_sections_hint)
                    look == SettingsLook.SECTIONS -> settings
                    else -> current
                },
                topInset = (topInset - stickyInset).coerceAtLeast(0.dp),
                onBackClick = if (toSections) closeSection else backClick,
                onResetSettingsClick = { showResetDialog = true },
                onOpenSearch = if (tvUi) null else ({ searchQuery = "" }),
                menu = if (tvUi) null else SettingsMenuActions(
                    language = onOpenLanguageSettings,
                    backup = createBackupClick,
                    restore = { showRestoreBackupDialog = true },
                    drive = { showDriveBackupDialog = true },
                    updates = { jumpTo(SettingsTab.Updates) },
                    about = { jumpTo(SettingsTab.About) }
                ),
                look = if (tvUi) null else look,
                onLookChange = { chosen ->
                    // From the tabs to the list of sections, and back to the tab that was open in it.
                    pages.sectionOpen = false
                    pages.bar.show()
                    preferences.settingsLook = chosen.preferenceValue
                }
            )
        }
        val blocks: @Composable (SettingsTab) -> List<SettingsBlock> = { tab ->
            settingsTabBlocks(
                secondaryDisplay = secondaryDisplay,
                selectedTab = tab,
                uiState = uiState,
                defaults = defaults,
                viewModel = viewModel,
                onOpenLanguageSettings = onOpenLanguageSettings,
                onOpenFileManager = onOpenFileManager,
                onOpenGpuDriverSettings = onOpenGpuDriverSettings,
                onOpenTouchControlsEditor = onOpenTouchControlsEditor,
                onAddGameFolder = addGameFolder,
                createBackupClick = createBackupClick,
                restoreBackupClick = { showRestoreBackupDialog = true }
            )
        }
        if (tvUi) {
            val selectedTab = pages.tabs.current
            val listState = rememberLazyListState()
            val tabsPinned = rememberStickyTabHeaderPinned(listState, "settings-tabs")
            var previousTab by remember { mutableStateOf(selectedTab) }
            LaunchedEffect(selectedTab) {
                if (previousTab != selectedTab) {
                    previousTab = selectedTab
                    // Keep an expanded header expanded; otherwise start below the pinned tabs.
                    listState.scrollToItem(if (listState.firstVisibleItemIndex == 0) 0 else 1)
                }
            }
            FadingLazyColumn(
                state = listState,
                modifier = Modifier
                    .testTag("settings-scroll")
                    .fillMaxSize()
                    .padding(top = stickyInset)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 110.dp)
            ) {
                item(key = "settings-header") {
                    Box(Modifier.testTag("settings-header")) { topBar() }
                }
                stickyHeader(key = "settings-tabs") {
                    StickyTabHeader(showDivider = tabsPinned, modifier = Modifier.testTag("settings-tabs")) {
                        SettingsTabRow(tabs = tabs, selectedTab = selectedTab, selectedTabFocusRequester = tabFocus, onSelected = ::openTab)
                    }
                }
                item(key = "settings-content-$selectedTab") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        SettingsTabContent(
                            secondaryDisplay = secondaryDisplay,
                            selectedTab = selectedTab,
                            uiState = uiState,
                            defaults = defaults,
                            viewModel = viewModel,
                            onOpenLanguageSettings = onOpenLanguageSettings,
                            onOpenFileManager = onOpenFileManager,
                            onOpenGpuDriverSettings = onOpenGpuDriverSettings,
                            onOpenTouchControlsEditor = onOpenTouchControlsEditor,
                            onAddGameFolder = addGameFolder,
                            createBackupClick = createBackupClick,
                            restoreBackupClick = { showRestoreBackupDialog = true }
                        )
                    }
                }
            }
        } else {
            SettingsPages(
                state = pages,
                look = look,
                onTab = ::openTab,
                onOpenSection = ::openSection,
                focusRequester = tabFocus,
                jump = searchJump,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(top = stickyInset),
                topBar = topBar,
                content = blocks
            )
        }

        val query = searchQuery
        if (query != null && !tvUi) {
            SettingsSearch(
                tabs = tabs,
                query = query,
                preferences = preferences,
                blocks = blocks,
                onQueryChange = { searchQuery = it },
                onOpen = { entry, key ->
                    searchJump = SettingsJump(entry.tab, key, entry.title)
                    pages.tabs.snapTo(entry.tab)
                    pages.openedDirectly = false
                    pages.sectionOpen = true
                },
                onDismiss = { searchQuery = null }
            )
        }

        if (showDriveBackupDialog) {
            CloudProfilesDialog(
                onDismiss = { showDriveBackupDialog = false },
                firebaseAvailable = false,
                initialDrive = true
            )
        }

        if (showResetDialog) {
            DestructiveConfirmDialog(
                title = stringResource(R.string.settings_reset_defaults_title),
                message = stringResource(R.string.settings_reset_defaults_message),
                confirmLabel = stringResource(R.string.settings_reset_defaults_confirm),
                onConfirm = {
                    showResetDialog = false
                    resetSettingsClick()
                },
                onDismissRequest = { showResetDialog = false },
                icon = Icons.Rounded.Restore
            )
        }

        if (showRestoreBackupDialog) {
            AlertDialog(
                onDismissRequest = { showRestoreBackupDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null
                    )
                },
                title = { Text(stringResource(R.string.settings_backup_restore_title)) },
                text = { Text(stringResource(R.string.settings_backup_restore_message)) },
                confirmButton = {
                    Button(shape = neonButtonShape(),
                        onClick = {
                            showRestoreBackupDialog = false
                            restorePicker.safeLaunch(arrayOf("application/json", "text/json", "*/*")) { context.showNoDocumentPickerMessage() }
                        }
                    ) {
                        Text(stringResource(R.string.settings_backup_restore_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreBackupDialog = false }) {
                        Text(stringResource(R.string.settings_updates_cancel))
                    }
                }
            )
        }
    }
}

fun settingsTabFromRoute(value: String?): SettingsTab {
    return SettingsTab.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SettingsTab.General
}

/**
 * The open search. The tabs are built, without making any of their rows, only while it is open: what they hold now is
 * what can be found.
 */
@Composable
private fun SettingsSearch(
    tabs: List<SettingsTab>,
    query: String,
    preferences: AppPreferences,
    blocks: @Composable (SettingsTab) -> List<SettingsBlock>,
    onQueryChange: (String) -> Unit,
    /** [key] is the list item to lead to, null for a whole tab. */
    onOpen: (SettingsSearchEntry, key: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val outlines = tabs.map { tab -> key(tab) { tab to outlineSettings(blocks(tab)) } }
    val locales = LocalConfiguration.current.locales
    // Read in English too, away from the frame that opens the sheet.
    val index by produceState<SettingsSearchIndex?>(null, outlines, locales) {
        value = withContext(Dispatchers.Default) { SettingsSearchIndex.build(context, outlines) }
    }
    val hits = remember(index, query) { index?.find(query) }
    var found by remember { mutableStateOf(preferences.settingsFound) }
    SettingsSearchSheet(
        query = query,
        onQueryChange = onQueryChange,
        hits = hits,
        recent = remember(index, found) {
            found.mapNotNull { ref -> index?.entries?.find { it.ref == ref } }
        },
        names = remember(index) { index?.entries?.map { it.title }.orEmpty() },
        onForgetRecent = {
            found = emptyList()
            preferences.settingsFound = found
        },
        onOpen = { entry ->
            found = (listOf(entry.ref) + (found - entry.ref)).take(FOUND_SETTINGS_KEPT)
            preferences.settingsFound = found
            onOpen(entry, entry.key)
        },
        onDismiss = onDismiss
    )
}

private const val FOUND_SETTINGS_KEPT = 8

@Composable
private fun SettingsCompactTopBar(
    title: String,
    subtitle: String,
    topInset: androidx.compose.ui.unit.Dp,
    onBackClick: () -> Unit,
    onResetSettingsClick: () -> Unit,
    /** Null on a TV, which has no search. */
    onOpenSearch: (() -> Unit)?,
    /** Null on a TV, which keeps the short menu. */
    menu: SettingsMenuActions?,
    look: SettingsLook?,
    onLookChange: (SettingsLook) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    com.sbro.emucorec.ui.theme.style.HeaderSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ScreenHorizontalPadding,
                end = ScreenHorizontalPadding,
                top = topInset,
                bottom = 4.dp
            ),
        shape = neonShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationBackButton(
                onClick = onBackClick,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 8.dp)
            ) {
                Text(
                    text = com.sbro.emucorec.ui.theme.style.themedTitleCase(title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    // Next to the buttons a long word is made smaller rather than cut.
                    autoSize = if (look == null) null else TextAutoSize.StepBased(
                        minFontSize = 13.sp,
                        maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                        stepSize = 1.sp
                    ),
                    overflow = TextOverflow.Ellipsis
                )
                if (look != null) Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onOpenSearch != null) {
                SettingsHeaderIconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.settings_search),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (look != null) {
                val other = if (look == SettingsLook.TABS) SettingsLook.SECTIONS else SettingsLook.TABS
                SettingsHeaderIconButton(onClick = { onLookChange(other) }) {
                    Icon(
                        imageVector = if (other == SettingsLook.SECTIONS) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewCarousel,
                        contentDescription = stringResource(
                            if (other == SettingsLook.SECTIONS) R.string.settings_look_sections else R.string.settings_look_tabs
                        ),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box {
                SettingsHeaderIconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.settings_options_content_description),
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (menu != null) {
                    SettingsMenu(menuExpanded, { menuExpanded = false }, menu, onResetSettingsClick)
                } else {
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_reset_defaults_menu)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onResetSettingsClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** What the menu of the settings leads to. */
private class SettingsMenuActions(
    val language: () -> Unit,
    val backup: () -> Unit,
    val restore: () -> Unit,
    val drive: () -> Unit,
    val updates: () -> Unit,
    val about: () -> Unit
)

@Composable
private fun SettingsMenu(expanded: Boolean, onDismiss: () -> Unit, actions: SettingsMenuActions, onReset: () -> Unit) {
    AppMenu(expanded = expanded, onDismissRequest = onDismiss) {
        @Composable
        fun line(text: Int, icon: ImageVector, action: () -> Unit, danger: Boolean = false) = AppMenuItem(
            text = stringResource(text),
            icon = icon,
            danger = danger,
            onClick = {
                onDismiss()
                action()
            }
        )
        line(R.string.settings_app_language, Icons.Rounded.Language, actions.language)
        AppMenuDivider()
        line(R.string.settings_backup_create, Icons.Rounded.Save, actions.backup)
        line(R.string.settings_backup_restore, Icons.Rounded.SettingsBackupRestore, actions.restore)
        line(R.string.drive_title, Icons.Rounded.CloudSync, actions.drive)
        AppMenuDivider()
        line(R.string.settings_tab_updates, Icons.Rounded.SystemUpdateAlt, actions.updates)
        line(R.string.settings_tab_about, Icons.Rounded.Info, actions.about)
        AppMenuDivider()
        line(R.string.settings_reset_defaults_menu, Icons.Rounded.RestartAlt, onReset, danger = true)
    }
}

@Composable
private fun SettingsHeaderIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = rememberDebouncedClick(onClick = onClick),
        modifier = Modifier.size(40.dp)
    ) { content() }
}

@Composable
private fun SettingsTabRow(
    tabs: List<SettingsTab>,
    selectedTab: SettingsTab,
    selectedTabFocusRequester: FocusRequester,
    onSelected: (SettingsTab) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedTab) {
        val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
        var selectedItem = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == selectedIndex }
        if (selectedItem == null) {
            listState.scrollToItem(selectedIndex)
            withFrameNanos { }
            selectedItem = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == selectedIndex }
        }

        selectedItem?.let { item ->
            val layoutInfo = listState.layoutInfo
            val delta = centeredTabScrollDelta(
                itemOffset = item.offset,
                itemSize = item.size,
                viewportStart = layoutInfo.viewportStartOffset,
                viewportEnd = layoutInfo.viewportEndOffset
            )
            if (kotlin.math.abs(delta) > 1f) {
                listState.animateScrollBy(delta)
            }
        }
    }
    FadingLazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusGroup()
            .followSelected(selectedTab, selectedTabFocusRequester)
            .tvBackToTabs(selectedTabFocusRequester)
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = ScreenHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = tabs, key = { it.name }) { tab ->
            FilterChip(modifier = if (selectedTab == tab) Modifier.tvChosen(true).focusRequester(selectedTabFocusRequester) else Modifier, shape = neonChipShape(),
                selected = selectedTab == tab,
                onClick = { onSelected(tab) },
                colors = appFilterChipColors(),
                label = { Text(stringResource(tab.titleRes), maxLines = 1, softWrap = false) },
                leadingIcon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
    }
}





private fun Modifier.horizontalBleed(bleed: Dp): Modifier = layout { measurable, constraints ->
    val bleedPx = bleed.roundToPx()
    val looseConstraints = constraints.copy(
        maxWidth = (constraints.maxWidth + bleedPx * 2).coerceAtLeast(0)
    )
    val placeable = measurable.measure(looseConstraints)
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-bleedPx, 0)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onResetDefault: () -> Unit,
    enabled: Boolean = true,
    compact: Boolean = false,
    // X's settings-screen toggle rows lead with an icon tile; the compact in-game rows do not.
    icon: ImageVector? = null
) {
    val aside = remember { HelpAside() }
    val context = LocalContext.current
    val resetToastMessage = stringResource(R.string.settings_reset_toast, title)
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .helpAside(aside, true)
            .settingsJumpAnchor(title)
            .focusFrame(neonShape(if (compact) 16.dp else 18.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { if (enabled) onCheckedChange(!checked) },
                onLongClick = {
                    if (enabled) {
                        onResetDefault()
                        Toast.makeText(context, resetToastMessage, Toast.LENGTH_SHORT).show()
                    }
                }
            ),
        shape = neonShape(if (compact) 16.dp else 18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (compact) 0.35f else 0.22f),
        border = BorderStroke(1.dp, if (compact) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 16.dp else SettingsRowInnerHorizontalPadding, vertical = if (compact) 12.dp else SettingsRowInnerVerticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null && !compact) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(neonShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.10f else 0.05f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TitleWithHelp(
                        text = title,
                        helpText = description,
                        focusRequester = aside.button,
                        returnFocusRequester = aside.row,
                        onResetToDefault = onResetDefault,
                        style = if (compact) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium) else MaterialTheme.typography.bodyLarge,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Switch(colors = appSwitchColors(),
                checked = checked,
                onCheckedChange = if (compact || LocalTvUiEnvironment.current.enabled) null else onCheckedChange,
                enabled = enabled,
                modifier = Modifier.padding(start = 4.dp).then(if (compact) Modifier.scale(0.85f) else Modifier)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingChoiceRow(
    title: String,
    description: String,
    onResetDefault: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val context = LocalContext.current
    val resetToastMessage = stringResource(R.string.settings_reset_toast, title)
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    NameAndChoices(8.dp, Modifier.settingsJumpAnchor(title, (-8).dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .nameFocus(description)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {},
                    onLongClick = {
                        onResetDefault()
                        Toast.makeText(context, resetToastMessage, Toast.LENGTH_SHORT).show()
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleWithHelp(
                text = title,
                helpText = description,
                onResetToDefault = onResetDefault,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusGroup()
                .horizontalBleed(14.dp)
                .fadingHorizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingSliderRow(
    title: String,
    description: String,
    valueText: String,
    onResetDefault: () -> Unit,
    slider: @Composable () -> Unit
) {
    val context = LocalContext.current
    val resetToastMessage = stringResource(R.string.settings_reset_toast, title)
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val sliderFocus = remember { SliderFocus() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .settingsJumpAnchor(title, (-8).dp)
            .sliderCardFocus(sliderFocus)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
                onLongClick = {
                    onResetDefault()
                    Toast.makeText(context, resetToastMessage, Toast.LENGTH_SHORT).show()
                }
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TitleWithHelp(
                        text = title,
                        helpText = description,
                        onResetToDefault = onResetDefault,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).sliderHelp(sliderFocus)
                    )
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Box(modifier = Modifier.padding(top = 4.dp)) {
            slider()
        }
    }
}
