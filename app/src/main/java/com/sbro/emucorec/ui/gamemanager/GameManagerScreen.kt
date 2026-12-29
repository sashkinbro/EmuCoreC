// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.gamemanager

import com.sbro.emucorec.core.DisplayResolution
import com.sbro.emucorec.ui.settings.gyroSettingsShown
import com.sbro.emucorec.ui.settings.touchSettingsShown
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.ui.common.sliderHelp
import com.sbro.emucorec.ui.common.sliderGroup
import com.sbro.emucorec.ui.common.SliderFocus
import com.sbro.emucorec.ui.common.tvFocusGroup
import com.sbro.emucorec.ui.common.NameAndChoices
import com.sbro.emucorec.ui.common.FadingLazyRow
import com.sbro.emucorec.ui.common.SyncedSlider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SportsEsports
import com.sbro.emucorec.ui.theme.style.FilterChip
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.OutlinedButton
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.Switch
import androidx.compose.material3.Text
import com.sbro.emucorec.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorec.R
import com.sbro.emucorec.ui.common.ProvideGamepadShoulderActions
import com.sbro.emucorec.ui.common.rememberTabbedScreen
import com.sbro.emucorec.ui.common.SwipedPages
import com.sbro.emucorec.ui.common.SwipedPageList
import com.sbro.emucorec.ui.common.PagedTabStrip
import com.sbro.emucorec.ui.common.GamePickerButton
import com.sbro.emucorec.ui.common.CollapsingHeaderLayout
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.imePadding
import androidx.annotation.StringRes
import com.sbro.emucorec.core.GpuDriverCompatibility
import com.sbro.emucorec.core.InstalledGpuDriver
import com.sbro.emucorec.core.Ps3CoreConfig
import com.sbro.emucorec.core.input.KeyboardMouseManager
import com.sbro.emucorec.data.InstalledPs3Game
import com.sbro.emucorec.ui.common.COVER_ART_ASPECT_RATIO
import com.sbro.emucorec.ui.common.EmptyStateCard
import com.sbro.emucorec.ui.common.EmuCoreLoadingAnimation
import com.sbro.emucorec.ui.common.LocalImage
import com.sbro.emucorec.ui.common.ScreenTopBar
import com.sbro.emucorec.ui.common.SectionCard
import com.sbro.emucorec.ui.common.TitleWithHelp
import com.sbro.emucorec.ui.common.StickyTabHeader
import com.sbro.emucorec.ui.common.UrlImage
import com.sbro.emucorec.ui.common.appFilterChipColors
import com.sbro.emucorec.ui.common.appSliderColors
import com.sbro.emucorec.ui.common.appSwitchColors
import com.sbro.emucorec.ui.common.rememberDelayedLoading
import com.sbro.emucorec.ui.common.rememberStickyTabHeaderPinned
import com.sbro.emucorec.ui.common.stickyTabTopInset
import com.sbro.emucorec.ui.settings.ControlSettingRows
import com.sbro.emucorec.ui.settings.GamepadStickTuningRows
import com.sbro.emucorec.ui.settings.RemapAndTouchFeelRows
import com.sbro.emucorec.ui.settings.PerGameKeyboardMouseSettingsSection
import com.sbro.emucorec.ui.settings.Ps3CoreSettingsCategory
import com.sbro.emucorec.ui.settings.Ps3CoreSettingsScope
import com.sbro.emucorec.ui.settings.Ps3CoreSettingsSection
import com.sbro.emucorec.ui.settings.Ps3CoreSettingsSurface
import com.sbro.emucorec.ui.settings.animateScrollToCenterItem
import com.sbro.emucorec.ui.theme.CardContentPadding
import com.sbro.emucorec.ui.theme.ScreenContentBottomPadding
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import com.sbro.emucorec.ui.theme.neon.neonButtonShape
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.theme.neon.neonShape
import kotlin.math.roundToInt
import com.sbro.emucorec.ui.common.FadingLazyColumn

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun GameManagerScreen(
    initialTitleId: String? = null,
    onMenuClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    onOpenGpuDriverManager: (String?) -> Unit = {},
    onOpenTouchControlsEditor: (String?) -> Unit = {},
    viewModel: GameManagerViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val globalKeyboardMouseSettings by KeyboardMouseManager.globalSettings.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val resumeTitleId by rememberUpdatedState(initialTitleId ?: uiState.selectedTitleId)
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val tvUi = LocalTvUiEnvironment.current.enabled
    val touch = touchSettingsShown()
    val tabs = remember(touch) { GameManagerTab.entries.filter { touch || it != GameManagerTab.Controls } }
    val tabbed = rememberTabbedScreen(tabs, GameManagerTab.General)
    remember(tabbed, tabs) { tabbed.tabs.update(tabs) }

    androidx.compose.runtime.LaunchedEffect(initialTitleId) {
        initialTitleId?.takeIf(String::isNotBlank)?.let(viewModel::selectGame)
    }

    DisposableEffect(lifecycleOwner, initialTitleId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh(resumeTitleId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listState = rememberLazyListState()
    val stickyInset = stickyTabTopInset()
    val tabsPinned = rememberStickyTabHeaderPinned(listState, "game-manager-tabs")
    // A TV keeps one long list: switching tabs used to leave it at whatever scroll offset the
    // previous tab was read at, so the new tab's content appeared mid-screen.
    // Bring the (sticky) tab header back to the top on every change instead.
    var lastSelectedTab by remember { mutableStateOf(tabbed.tabs.current) }
    LaunchedEffect(tabbed.tabs.current, uiState.games.size) {
        if (tvUi && lastSelectedTab != tabbed.tabs.current) {
            lastSelectedTab = tabbed.tabs.current
            if (listState.layoutInfo.totalItemsCount > GAME_MANAGER_TABS_ITEM_INDEX) {
                listState.animateScrollToItem(GAME_MANAGER_TABS_ITEM_INDEX)
            }
        }
    }

    /** What [tab] holds. */
    @Composable
    fun GameManagerTabContent(tab: GameManagerTab) {
        when (tab) {
            GameManagerTab.General -> GameCoreSettings(Ps3CoreSettingsCategory.General, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
            GameManagerTab.Graphics -> {
                GraphicsProfileSection(
                    config = uiState.config,
                    defaults = uiState.defaults,
                    installedGpuDrivers = uiState.installedGpuDrivers,
                    customDriverOverride = uiState.customDriverOverride,
                    onOpenGpuDriverManager = { onOpenGpuDriverManager(uiState.selectedTitleId) },
                    onDriverOverrideSelected = viewModel::selectCustomDriverOverride
                )
                DisplayResolutionSection(uiState.config, uiState.defaults, viewModel::updateSelected)
                GameCoreSettings(
                    Ps3CoreSettingsCategory.Graphics,
                    uiState.selectedTitleId,
                    viewModel::refreshCustomProfileFlag,
                )
            }
            GameManagerTab.Overlay -> GameCoreSettings(Ps3CoreSettingsCategory.Overlay, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
            GameManagerTab.Audio -> GameCoreSettings(Ps3CoreSettingsCategory.Audio, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
            GameManagerTab.Controls -> {
                GamepadProfileSection(
                    uiState.config,
                    uiState.defaults,
                    viewModel::updateSelected,
                    onOpenTouchControlsEditor = {
                        onOpenTouchControlsEditor(uiState.selectedTitleId)
                    }
                )
                PerGameKeyboardMouseSettingsSection(
                    override = uiState.keyboardMouse,
                    globalSettings = globalKeyboardMouseSettings,
                    onOverrideChange = viewModel::updateKeyboardMouse
                )
                GameCoreSettings(Ps3CoreSettingsCategory.Controls, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
            }
            GameManagerTab.Network -> GameCoreSettings(Ps3CoreSettingsCategory.Network, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
            GameManagerTab.Advanced -> GameCoreSettings(Ps3CoreSettingsCategory.Advanced, uiState.selectedTitleId, viewModel::refreshCustomProfileFlag)
        }
    }

    val showLoading = rememberDelayedLoading(uiState.isLoading && !uiState.hasLoadedOnce)

    // A phone or a tablet: the bar with the chosen game scrolls away, the tabs stay and their pages are swiped.
    if (!tvUi && !showLoading && uiState.games.isNotEmpty()) {
        val scope = rememberCoroutineScope()
        val tabFocus = remember { FocusRequester() }
        LaunchedEffect(tabbed) { snapshotFlow { tabbed.tabs.settled }.collect(tabbed.tabs::rewindOthers) }
        fun step(by: Int) {
            val at = tabs.indexOf(tabbed.tabs.aimedAt).coerceAtLeast(0)
            // From inside a page the focus goes up first, to the tabs.
            runCatching { tabFocus.requestFocus() }
            tabbed.tabs.goTo(tabs[(at + by + tabs.size) % tabs.size], scope)
        }
        ProvideGamepadShoulderActions(everywhere = true, onPrevious = { step(-1) }, onNext = { step(1) })
        CollapsingHeaderLayout(
            state = tabbed.bar,
            list = { tabbed.tabs.list(tabbed.tabs.current) },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .padding(top = stickyInset),
            bar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = (topInset + 12.dp - stickyInset).coerceAtLeast(0.dp), bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ScreenTopBar(
                        title = stringResource(R.string.game_manager_title),
                        onBackClick = onBackClick,
                        onMenuClick = onMenuClick,
                        modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GamePickerButton(
                            games = uiState.games,
                            selectedTitleId = uiState.selectedTitleId,
                            onSelected = { viewModel.selectGame(it.titleId) },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::resetSelectedToGlobal, enabled = uiState.hasCustomProfile) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = stringResource(R.string.game_manager_reset_global)
                            )
                        }
                    }
                }
            },
            strip = {
                StickyTabHeader(showDivider = tabbed.bar.pinned) {
                    PagedTabStrip(
                        state = tabbed.tabs,
                        onSelected = { tabbed.tabs.goTo(it, scope) },
                        label = { stringResource(it.title) },
                        icon = null,
                        selectedTabFocusRequester = tabFocus,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            },
            pages = {
                SwipedPages(tabbed.tabs) { tab, pageModifier ->
                    SwipedPageList(
                        list = tabbed.tabs.list(tab),
                        modifier = pageModifier,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            top = 8.dp,
                            bottom = ScreenContentBottomPadding
                        )
                    ) {
                        item(key = "content") {
                            Column(
                                modifier = Modifier.fillMaxWidth().imePadding(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) { GameManagerTabContent(tab) }
                        }
                    }
                }
            }
        )
    } else FadingLazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = stickyInset)
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            top = (topInset + 12.dp - stickyInset).coerceAtLeast(0.dp),
            bottom = ScreenContentBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenTopBar(
                title = stringResource(R.string.game_manager_title),
                onBackClick = onBackClick,
                onMenuClick = onMenuClick,
                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
            )
        }

        if (showLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmuCoreLoadingAnimation()
                }
            }
        } else if (uiState.games.isEmpty() && !uiState.isLoading) {
            item {
                EmptyGameManagerState()
            }
        } else if (uiState.games.isNotEmpty()) {
            item {
                GamePicker(
                    games = uiState.games,
                    selectedTitleId = uiState.selectedTitleId,
                    selectedGame = uiState.selectedGame,
                    hasCustomProfile = uiState.hasCustomProfile,
                    onReset = viewModel::resetSelectedToGlobal,
                    onSelect = viewModel::selectGame
                )
            }
            stickyHeader(key = "game-manager-tabs") {
                StickyTabHeader(showDivider = tabsPinned) {
                    GameManagerTabs(tabbed.tabs.current, tabs, onSelected = tabbed.tabs::snapTo)
                }
            }
            item {
                GameManagerTabContent(tabbed.tabs.current)
            }
        }
    }
}

// LazyColumn layout: 0 = top bar, 1 = game picker, 2 = (sticky) tab header.
private const val GAME_MANAGER_TABS_ITEM_INDEX = 2

private enum class GameManagerTab(@param:StringRes val title: Int) {
    General(R.string.settings_tab_general),
    Graphics(R.string.settings_tab_graphics),
    Overlay(R.string.settings_tab_overlay),
    Audio(R.string.settings_tab_audio),
    Controls(R.string.settings_tab_controls),
    Network(R.string.settings_tab_network),
    Advanced(R.string.settings_tab_advanced)
}

@Composable
private fun GameCoreSettings(
    category: Ps3CoreSettingsCategory,
    titleId: String?,
    onOverridesChanged: () -> Unit,
    additionalCategories: Set<Ps3CoreSettingsCategory> = emptySet(),
) {
    Ps3CoreSettingsSection(
        category = category,
        additionalCategories = additionalCategories,
        scope = Ps3CoreSettingsScope.Game,
        surface = Ps3CoreSettingsSurface.GameProfile,
        titleId = titleId,
        onOverridesChanged = onOverridesChanged,
    )
}

@Composable
private fun GameManagerTabs(
    selectedTab: GameManagerTab,
    tabs: List<GameManagerTab>,
    onSelected: (GameManagerTab) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedTab) {
        val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
        listState.animateScrollToCenterItem(selectedIndex)
    }
    FadingLazyRow(
        modifier = Modifier.tvFocusGroup(),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = ScreenHorizontalPadding)
    ) {
        items(tabs, key = { it.name }) { tab ->
            FilterChip(modifier = Modifier.tvChosen(selectedTab == tab), shape = neonChipShape(),
                selected = selectedTab == tab,
                onClick = { onSelected(tab) },
                colors = appFilterChipColors(),
                label = { Text(text = stringResource(tab.title), maxLines = 1, softWrap = false) }
            )
        }
    }
}

@Composable
private fun EmptyGameManagerState() {
    EmptyStateCard(
        icon = Icons.Rounded.SportsEsports,
        title = stringResource(R.string.game_manager_empty_title),
        body = stringResource(R.string.game_manager_empty_body),
        modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
    )
}

@Composable
private fun GamePicker(
    games: List<InstalledPs3Game>,
    selectedTitleId: String?,
    selectedGame: InstalledPs3Game?,
    hasCustomProfile: Boolean,
    onReset: () -> Unit,
    onSelect: (String) -> Unit
) {
    NameAndChoices(10.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.game_manager_choose_game),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = selectedGame?.let { "${it.title} · ${it.titleId}" }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onReset,
                enabled = hasCustomProfile
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = stringResource(R.string.game_manager_reset_global)
                )
            }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(selectedTitleId, games) {
            val selectedIndex = games.indexOfFirst { it.titleId.equals(selectedTitleId, ignoreCase = true) }
            if (selectedIndex >= 0) {
                listState.animateScrollToCenterItem(selectedIndex)
            }
        }
        FadingLazyRow(
            modifier = Modifier.tvFocusGroup(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = ScreenHorizontalPadding)
        ) {
            items(games, key = { it.titleId }) { game ->
                val selected = game.titleId == selectedTitleId
                Surface(
                    modifier = Modifier.tvChosen(selected),
                    onClick = { onSelect(game.titleId) },
                    shape = neonShape(18.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.width(48.dp),
                            shape = neonShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            val artworkModifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(COVER_ART_ASPECT_RATIO)
                            if (!game.catalogCoverUrl.isNullOrBlank()) {
                UrlImage(
                    imageUrl = game.catalogCoverUrl,
                    contentDescription = game.title,
                    fallbackLabel = game.title,
                    fallbackPath = game.iconPath,
                    modifier = artworkModifier,
                    decodeEdgePx = 256,
                )
                            } else {
                                LocalImage(
                                    path = game.iconPath,
                                    contentDescription = game.title,
                                    fallbackLabel = game.title,
                                    modifier = artworkModifier
                                )
                            }
                        }
                        Column(modifier = Modifier.widthIn(min = 120.dp, max = 160.dp).height(46.dp)) {
                            Text(
                                text = game.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = game.titleId,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayResolutionSection(
    config: Ps3CoreConfig,
    defaults: Ps3CoreConfig,
    onUpdate: ((Ps3CoreConfig) -> Ps3CoreConfig) -> Unit
) {
    SectionCard(title = stringResource(R.string.settings_tab_graphics)) {
        IntChoiceRow(
            title = stringResource(R.string.settings_display_resolution),
            description = stringResource(R.string.settings_help_display_resolution),
            selected = config.displayResolution,
            options = DisplayResolution.options(stringResource(R.string.settings_display_resolution_screen)),
            onReset = { onUpdate { it.copy(displayResolution = defaults.displayResolution) } }
        ) { value -> onUpdate { it.copy(displayResolution = value) } }
    }
}

@Composable
private fun GraphicsProfileSection(
    config: Ps3CoreConfig,
    defaults: Ps3CoreConfig,
    installedGpuDrivers: List<InstalledGpuDriver>,
    customDriverOverride: String?,
    onOpenGpuDriverManager: () -> Unit,
    onDriverOverrideSelected: (String?) -> Unit
) {
    if (remember { GpuDriverCompatibility.supportsAdrenoToolsCustomDrivers() }) {
        SectionCard(title = stringResource(R.string.settings_gpu_driver), helpText = stringResource(R.string.settings_help_gpu_driver)) {
            GpuDriverChoiceRow(
                effectiveDriverName = config.customDriverName,
                globalDriverName = defaults.customDriverName,
                customDriverOverride = customDriverOverride,
                installedGpuDrivers = installedGpuDrivers,
                onOpenGpuDriverManager = onOpenGpuDriverManager,
                onReset = { onDriverOverrideSelected(null) }
            )
        }
    }
}

@Composable
private fun GpuDriverChoiceRow(
    effectiveDriverName: String,
    globalDriverName: String,
    customDriverOverride: String?,
    installedGpuDrivers: List<InstalledGpuDriver>,
    onOpenGpuDriverManager: () -> Unit,
    onReset: () -> Unit
) {
    val selectedDriver = installedGpuDrivers.firstOrNull { it.name == effectiveDriverName }
    val status = when {
        customDriverOverride == null && globalDriverName.isBlank() -> stringResource(R.string.settings_gpu_driver_status_global_system)
        customDriverOverride == null -> stringResource(R.string.settings_gpu_driver_status_global, globalDriverName)
        customDriverOverride.isBlank() -> stringResource(R.string.settings_gpu_driver_status_game_system)
        selectedDriver == null -> stringResource(R.string.settings_gpu_driver_status_broken, effectiveDriverName)
        !selectedDriver.isUsable -> stringResource(R.string.settings_gpu_driver_status_broken, selectedDriver.name)
        else -> stringResource(R.string.settings_gpu_driver_status_game_active, selectedDriver.name)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onReset) { Text(stringResource(R.string.settings_reset_defaults_menu)) }
        }
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (installedGpuDrivers.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_gpu_driver_none_installed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(shape = neonButtonShape(),
            onClick = onOpenGpuDriverManager,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_gpu_driver_manage))
        }
    }
}

@Composable
private fun GamepadProfileSection(
    config: Ps3CoreConfig,
    defaults: Ps3CoreConfig,
    onUpdate: ((Ps3CoreConfig) -> Ps3CoreConfig) -> Unit,
    onOpenTouchControlsEditor: () -> Unit
) {
    if (touchSettingsShown()) SectionCard(title = stringResource(R.string.settings_touch_controls_section)) {
        TouchControlsEditRow(onOpenTouchControlsEditor)
        ToggleRow(
            stringResource(R.string.settings_core_gamepad_overlay),
            config.enableGamepadOverlay,
            stringResource(R.string.settings_help_gamepad_overlay),
            { onUpdate { it.copy(enableGamepadOverlay = defaults.enableGamepadOverlay) } }
        ) { enabled -> onUpdate { it.copy(enableGamepadOverlay = enabled) } }
        SliderRow(
            title = stringResource(R.string.settings_core_overlay_scale_label),
            description = stringResource(R.string.settings_help_overlay_scale),
            valueText = stringResource(R.string.settings_core_overlay_scale_value, config.overlayScale),
            value = config.overlayScale,
            valueRange = 0.5f..2f,
            steps = 14,
            onReset = { onUpdate { it.copy(overlayScale = defaults.overlayScale) } },
            onChange = { value -> onUpdate { it.copy(overlayScale = (value * 10).roundToInt() / 10f) } }
        )
        SliderRow(
            title = stringResource(R.string.settings_core_overlay_opacity_label),
            description = stringResource(R.string.settings_help_overlay_opacity),
            valueText = stringResource(R.string.settings_core_overlay_opacity_value, config.overlayOpacity),
            value = config.overlayOpacity.toFloat(),
            valueRange = 10f..100f,
            steps = 8,
            onReset = { onUpdate { it.copy(overlayOpacity = defaults.overlayOpacity) } },
            onChange = { value -> onUpdate { it.copy(overlayOpacity = value.roundToInt()) } }
        )
        ToggleRow(
            stringResource(R.string.settings_touch_haptics),
            config.touchHaptics,
            stringResource(R.string.settings_help_touch_haptics),
            { onUpdate { it.copy(touchHaptics = defaults.touchHaptics) } }
        ) { enabled -> onUpdate { it.copy(touchHaptics = enabled) } }
        if (config.touchHaptics) {
            IntChoiceRow(
                title = stringResource(R.string.settings_touch_haptics_preset),
                description = stringResource(R.string.settings_help_touch_haptics_preset),
                selected = config.touchHapticsPreset,
                options = listOf(
                    Ps3CoreConfig.TOUCH_HAPTICS_PRESET_SOFT to stringResource(R.string.settings_touch_haptics_preset_soft),
                    Ps3CoreConfig.TOUCH_HAPTICS_PRESET_BALANCED to stringResource(R.string.settings_touch_haptics_preset_balanced),
                    Ps3CoreConfig.TOUCH_HAPTICS_PRESET_CRISP to stringResource(R.string.settings_touch_haptics_preset_crisp),
                    Ps3CoreConfig.TOUCH_HAPTICS_PRESET_STRONG to stringResource(R.string.settings_touch_haptics_preset_strong)
                ),
                enabled = config.touchHaptics,
                onReset = { onUpdate { it.copy(touchHapticsPreset = defaults.touchHapticsPreset) } }
            ) { value -> onUpdate { it.copy(touchHapticsPreset = value) } }
            SliderRow(
                title = stringResource(R.string.settings_touch_haptics_strength),
                description = stringResource(R.string.settings_help_touch_haptics_strength),
                valueText = stringResource(R.string.settings_gamepad_percent_value, config.touchHapticsStrength),
                value = config.touchHapticsStrength.toFloat(),
                valueRange = 10f..100f,
                steps = 17,
                enabled = config.touchHaptics,
                onReset = { onUpdate { it.copy(touchHapticsStrength = defaults.touchHapticsStrength) } },
                onChange = { value -> onUpdate { it.copy(touchHapticsStrength = value.roundToInt()) } }
            )
        }
        RemapAndTouchFeelRows(config = config, defaults = defaults, onUpdate = onUpdate, rows = GameManagerControlRows)
    }
    SectionCard(title = stringResource(R.string.settings_gamepad_section)) {
        SliderRow(
            title = stringResource(R.string.settings_gamepad_deadzone),
            description = stringResource(R.string.settings_help_gamepad_deadzone),
            valueText = stringResource(R.string.settings_gamepad_percent_value, (config.gamepadDeadzone * 100).toInt()),
            value = config.gamepadDeadzone,
            valueRange = 0f..0.45f,
            steps = 8,
            onReset = { onUpdate { it.copy(gamepadDeadzone = defaults.gamepadDeadzone) } },
            onChange = { value -> onUpdate { it.copy(gamepadDeadzone = value) } }
        )
        SliderRow(
            title = stringResource(R.string.settings_core_analog_multiplier_label),
            description = stringResource(R.string.settings_help_analog_multiplier),
            valueText = stringResource(R.string.settings_core_analog_multiplier_value, config.analogMultiplier),
            value = config.analogMultiplier,
            valueRange = 0.5f..2f,
            steps = 14,
            onReset = { onUpdate { it.copy(analogMultiplier = defaults.analogMultiplier) } },
            onChange = { value -> onUpdate { it.copy(analogMultiplier = (value * 10).toInt() / 10f) } }
        )
        SliderRow(
            title = stringResource(R.string.settings_gamepad_trigger_threshold),
            description = stringResource(R.string.settings_help_gamepad_trigger_threshold),
            valueText = stringResource(R.string.settings_gamepad_percent_value, (config.gamepadTriggerThreshold * 100).toInt()),
            value = config.gamepadTriggerThreshold,
            valueRange = 0f..0.9f,
            steps = 8,
            onReset = { onUpdate { it.copy(gamepadTriggerThreshold = defaults.gamepadTriggerThreshold) } },
            onChange = { value -> onUpdate { it.copy(gamepadTriggerThreshold = value) } }
        )
        // On a TV there is no touch section that has the buttons' remapping.
        if (!touchSettingsShown()) {
            RemapAndTouchFeelRows(config = config, defaults = defaults, onUpdate = onUpdate, rows = GameManagerControlRows)
        }
        ChoiceRow(
            title = stringResource(R.string.settings_gamepad_button_profile),
            description = stringResource(R.string.settings_help_gamepad_button_profile),
            selected = config.gamepadButtonProfile,
            options = listOf(
                Ps3CoreConfig.GAMEPAD_PROFILE_STANDARD to stringResource(R.string.settings_gamepad_profile_standard),
                Ps3CoreConfig.GAMEPAD_PROFILE_SWAP_CROSS_CIRCLE to stringResource(R.string.settings_gamepad_profile_swap_cross_circle),
                Ps3CoreConfig.GAMEPAD_PROFILE_NINTENDO_FACE to stringResource(R.string.settings_gamepad_profile_nintendo_face)
            ),
            onReset = { onUpdate { it.copy(gamepadButtonProfile = defaults.gamepadButtonProfile) } }
        ) {
            onUpdate { cfg -> cfg.copy(gamepadButtonProfile = it) }
        }
        ToggleRow(stringResource(R.string.settings_vibration_enable), config.gamepadVibration, stringResource(R.string.settings_help_vibration_enable), { onUpdate { it.copy(gamepadVibration = defaults.gamepadVibration) } }) { onUpdate { cfg -> cfg.copy(gamepadVibration = it) } }
        SliderRow(
            title = stringResource(R.string.settings_vibration_strength),
            description = stringResource(R.string.settings_help_vibration_strength),
            valueText = stringResource(R.string.settings_gamepad_percent_value, config.gamepadVibrationStrength),
            value = config.gamepadVibrationStrength.toFloat(),
            valueRange = 0f..100f,
            steps = 19,
            onReset = { onUpdate { it.copy(gamepadVibrationStrength = defaults.gamepadVibrationStrength) } },
            onChange = { value -> onUpdate { it.copy(gamepadVibrationStrength = value.toInt().coerceIn(0, 100)) } }
        )
        ToggleRow(stringResource(R.string.settings_device_vibration_fallback), config.deviceVibrationFallback, stringResource(R.string.settings_help_device_vibration_fallback), { onUpdate { it.copy(deviceVibrationFallback = defaults.deviceVibrationFallback) } }) { onUpdate { cfg -> cfg.copy(deviceVibrationFallback = it) } }
        ToggleRow(stringResource(R.string.settings_gamepad_swap_sticks), config.gamepadSwapSticks, stringResource(R.string.settings_help_gamepad_swap_sticks), { onUpdate { it.copy(gamepadSwapSticks = defaults.gamepadSwapSticks) } }) { onUpdate { cfg -> cfg.copy(gamepadSwapSticks = it) } }
        ToggleRow(stringResource(R.string.game_manager_invert_left_x), config.gamepadInvertLeftX, stringResource(R.string.settings_help_gamepad_invert_x), { onUpdate { it.copy(gamepadInvertLeftX = defaults.gamepadInvertLeftX) } }) { onUpdate { cfg -> cfg.copy(gamepadInvertLeftX = it) } }
        ToggleRow(stringResource(R.string.settings_gamepad_invert_left_y), config.gamepadInvertLeftY, stringResource(R.string.settings_help_gamepad_invert_y), { onUpdate { it.copy(gamepadInvertLeftY = defaults.gamepadInvertLeftY) } }) { onUpdate { cfg -> cfg.copy(gamepadInvertLeftY = it) } }
        ToggleRow(stringResource(R.string.game_manager_invert_right_x), config.gamepadInvertRightX, stringResource(R.string.settings_help_gamepad_invert_x), { onUpdate { it.copy(gamepadInvertRightX = defaults.gamepadInvertRightX) } }) { onUpdate { cfg -> cfg.copy(gamepadInvertRightX = it) } }
        ToggleRow(stringResource(R.string.settings_gamepad_invert_right_y), config.gamepadInvertRightY, stringResource(R.string.settings_help_gamepad_invert_y), { onUpdate { it.copy(gamepadInvertRightY = defaults.gamepadInvertRightY) } }) { onUpdate { cfg -> cfg.copy(gamepadInvertRightY = it) } }
        GamepadStickTuningRows(config = config, defaults = defaults, onUpdate = onUpdate, rows = GameManagerControlRows)
    }
    if (gyroSettingsShown()) SectionCard(title = stringResource(R.string.settings_gyro_mode)) {
        IntChoiceRow(
            title = stringResource(R.string.settings_gyro_mode),
            description = stringResource(R.string.settings_help_gyro_mode),
            selected = config.gyroMode,
            options = listOf(
                Ps3CoreConfig.GYRO_MODE_OFF to stringResource(R.string.settings_gyro_off),
                Ps3CoreConfig.GYRO_MODE_AIM to stringResource(R.string.settings_gyro_aim),
                Ps3CoreConfig.GYRO_MODE_STEERING to stringResource(R.string.settings_gyro_steering)
            ),
            onReset = { onUpdate { it.copy(gyroMode = defaults.gyroMode) } }
        ) { value -> onUpdate { it.copy(gyroMode = value) } }
        if (config.gyroMode != Ps3CoreConfig.GYRO_MODE_OFF) {
            SliderRow(
                title = stringResource(R.string.settings_gyro_sensitivity),
                description = stringResource(R.string.settings_help_gyro_sensitivity),
                valueText = stringResource(R.string.settings_gamepad_percent_value, config.gyroSensitivity),
                value = config.gyroSensitivity.toFloat(),
                valueRange = 25f..300f,
                steps = 10,
                onReset = { onUpdate { it.copy(gyroSensitivity = defaults.gyroSensitivity) } },
                onChange = { value -> onUpdate { it.copy(gyroSensitivity = value.roundToInt()) } }
            )
            SliderRow(
                title = stringResource(R.string.settings_gyro_smoothing),
                description = stringResource(R.string.settings_help_gyro_smoothing),
                valueText = stringResource(R.string.settings_gamepad_percent_value, config.gyroSmoothing),
                value = config.gyroSmoothing.toFloat(),
                valueRange = 0f..90f,
                steps = 8,
                onReset = { onUpdate { it.copy(gyroSmoothing = defaults.gyroSmoothing) } },
                onChange = { value -> onUpdate { it.copy(gyroSmoothing = value.roundToInt()) } }
            )
            ToggleRow(stringResource(R.string.settings_gyro_invert_x), config.gyroInvertX, stringResource(R.string.settings_gyro_invert_x_desc), { onUpdate { it.copy(gyroInvertX = defaults.gyroInvertX) } }) { enabled -> onUpdate { it.copy(gyroInvertX = enabled) } }
            if (config.gyroMode == Ps3CoreConfig.GYRO_MODE_AIM) {
                ToggleRow(stringResource(R.string.settings_gyro_invert_y), config.gyroInvertY, stringResource(R.string.settings_gyro_invert_y_desc), { onUpdate { it.copy(gyroInvertY = defaults.gyroInvertY) } }) { enabled -> onUpdate { it.copy(gyroInvertY = enabled) } }
            }
        }
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(
    title: String,
    description: String = title,
    selected: String,
    options: List<Pair<String, String>>,
    onReset: (() -> Unit)? = null,
    onSelected: (String) -> Unit
) {
    SettingContainer(title = title, description = description, onReset = onReset) {
        FlowRow(modifier = Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                FilterChip(modifier = Modifier.tvChosen(selected == value), shape = neonChipShape(),
                    selected = selected == value,
                    onClick = { onSelected(value) },
                    colors = appFilterChipColors(),
                    label = { Text(label) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntChoiceRow(
    title: String,
    description: String = title,
    selected: Int,
    options: List<Pair<Int, String>>,
    enabled: Boolean = true,
    onReset: (() -> Unit)? = null,
    onSelected: (Int) -> Unit
) {
    SettingContainer(
        title = title,
        description = description,
        onReset = onReset,
        enabled = enabled
    ) {
        FlowRow(modifier = Modifier.tvFocusGroup(), 
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, label) ->
                FilterChip(modifier = Modifier.tvChosen(selected == value), shape = neonChipShape(),
                    selected = selected == value,
                    enabled = enabled,
                    onClick = { onSelected(value) },
                    colors = appFilterChipColors(),
                    label = { Text(label) }
                )
            }
        }
    }
}

/** The per-game manager's row look for the control sections shared with Settings. */
private object GameManagerControlRows : ControlSettingRows {
    @Composable
    override fun Toggle(
        title: String,
        description: String,
        checked: Boolean,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Boolean) -> Unit
    ) = ToggleRow(title, checked, description, onReset, enabled, onChange)

    @Composable
    override fun Slider(
        title: String,
        description: String,
        valueText: String,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        steps: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Float) -> Unit
    ) = SliderRow(
        title = title,
        description = description,
        valueText = valueText,
        value = value,
        valueRange = range,
        steps = steps,
        enabled = enabled,
        onReset = onReset,
        onChange = onChange
    )

    @Composable
    override fun Choice(
        title: String,
        description: String,
        options: List<Pair<Int, String>>,
        selected: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onSelect: (Int) -> Unit
    ) = IntChoiceRow(
        title = title,
        description = description,
        selected = selected,
        options = options,
        enabled = enabled,
        onReset = onReset,
        onSelected = onSelect
    )

    @Composable
    override fun Action(title: String, description: String, onClick: () -> Unit) =
        ManagerActionRow(title = title, description = description, onClick = onClick)
}

@Composable
private fun TouchControlsEditRow(onClick: () -> Unit) = ManagerActionRow(
    title = stringResource(R.string.settings_edit_touch_controls),
    description = stringResource(R.string.settings_help_edit_touch_controls),
    onClick = onClick
)

@Composable
private fun ManagerActionRow(title: String, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f))
    ) {
        Row(
            modifier = Modifier.padding(CardContentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
private fun ToggleRow(
    title: String,
    checked: Boolean,
    description: String = title,
    onReset: (() -> Unit)? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingContainer(title = title, description = description, onReset = onReset, enabled = enabled) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Switch(colors = appSwitchColors(), checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    description: String = title,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
    onReset: () -> Unit,
    onChange: (Float) -> Unit
) {
    val slider = remember { SliderFocus() }
    SettingContainer(title = title, description = description, onReset = onReset, enabled = enabled, slider = slider) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SyncedSlider(colors = appSliderColors(),
            enabled = enabled,
            value = value,
            onValueChange = onChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}

@Composable
private fun SettingContainer(
    title: String,
    description: String,
    onReset: (() -> Unit)? = null,
    enabled: Boolean = true,
    slider: SliderFocus? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tv = LocalTvUiEnvironment.current.enabled
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (tv) {
                    // Only what is in the card is a stop for a remote; its help resets it.
                    if (slider != null) Modifier.sliderGroup(slider) else Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = { onReset?.invoke() }
                    )
                }
            ),
        shape = neonShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(CardContentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TitleWithHelp(
                    text = title,
                    helpText = description,
                    modifier = Modifier.weight(1f).then(if (slider != null) Modifier.sliderHelp(slider, enabled) else Modifier),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    onResetToDefault = onReset.takeIf { tv && enabled }
                )
            }
            content()
        }
    }
}
