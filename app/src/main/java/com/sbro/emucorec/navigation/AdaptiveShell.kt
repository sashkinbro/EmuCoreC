// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.navigation

import com.sbro.emucorec.core.LocalTvUiEnvironment
import com.sbro.emucorec.tv.TvMenuItem
import com.sbro.emucorec.tv.TvMenuSection
import com.sbro.emucorec.tv.TvShell
import com.sbro.emucorec.tv.rememberTvFilesMenuItem
import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Games
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sbro.emucorec.R
import com.sbro.emucorec.data.DrawerVisualStyle
import com.sbro.emucorec.ui.common.rememberDebouncedClick
import com.sbro.emucorec.ui.theme.LocalCustomizationSettings
import com.sbro.emucorec.ui.theme.shouldUseExpandedShell
import kotlinx.coroutines.launch
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonShapeCorners
import com.sbro.emucorec.ui.common.fadingVerticalScroll

enum class PrimaryDestination {
    Library, Setup, GameManager, Patches, PlayTime, Achievements, SaveData, SaveStates, Search, Hub, Settings, Profile, Discord, Projects, Feedback
}

private enum class MobileLeadingAction {
    Drawer,
    Back
}

/** Puts every setting back to its default after the question that the drawer asks; null hides the drawer entry. */
val LocalResetAllSettings = staticCompositionLocalOf<(() -> Unit)?> { null }

private val LocalDrawerVisualStyle = staticCompositionLocalOf { DrawerVisualStyle.CLASSIC }

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun AdaptiveShell(
    selected: PrimaryDestination,
    onNavigateSetup: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateGameManager: () -> Unit,
    onNavigatePatches: () -> Unit,
    onNavigatePlayTime: () -> Unit,
    onNavigateAchievements: () -> Unit,
    onNavigateSaveData: () -> Unit,
    onNavigateSaveStates: () -> Unit,
    onNavigateSearch: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateProfile: () -> Unit = {},
    onNavigateDiscord: () -> Unit = {},
    onNavigateFeedback: () -> Unit = {},
    onNavigateHub: () -> Unit = {},
    onNavigateProjects: () -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    onLaunchSystemMenu: (() -> Unit)? = null,
    onOpenPs3Mode: (() -> Unit)? = null,
    onInstallContent: (() -> Unit)? = null,
    onRefreshLibrary: (() -> Unit)? = null,
    content: @Composable ((() -> Unit)?) -> Unit
) {
    val drawerVisualStyle = LocalCustomizationSettings.current.drawerVisualStyle
    if (LocalTvUiEnvironment.current.enabled) {
        val resetAllSettings = LocalResetAllSettings.current
        var showResetDialog by remember { mutableStateOf(false) }
        fun item(icon: ImageVector, label: String, destination: PrimaryDestination?, onClick: (() -> Unit)?) =
            onClick?.let { TvMenuItem(icon, label, selected = destination == selected, onClick = it) }
        TvShell(
            sections = listOf(
                TvMenuSection(
                    stringResource(R.string.shell_quick_actions),
                    listOfNotNull(
                        item(Icons.Rounded.Games, stringResource(R.string.nav_library), PrimaryDestination.Library, onNavigateLibrary),
                        item(Icons.Rounded.SettingsEthernet, stringResource(R.string.nav_setup), PrimaryDestination.Setup, onNavigateSetup),
                        item(Icons.Rounded.Search, stringResource(R.string.nav_catalog), PrimaryDestination.Search, onNavigateSearch),
                        item(Icons.Rounded.Newspaper, stringResource(R.string.hub_title), PrimaryDestination.Hub, onNavigateHub),
                        item(Icons.Rounded.EmojiEvents, stringResource(R.string.nav_achievements), PrimaryDestination.Achievements, onNavigateAchievements),
                        item(Icons.Rounded.AccountCircle, stringResource(R.string.nav_profile), PrimaryDestination.Profile, onNavigateProfile),
                        item(Icons.Rounded.Forum, stringResource(R.string.discord_title), PrimaryDestination.Discord, onNavigateDiscord)
                    )
                ),
                TvMenuSection(
                    stringResource(R.string.shell_setup_section),
                    listOfNotNull(
                        item(Icons.Rounded.Home, stringResource(R.string.shell_launch_system_menu), null, onLaunchSystemMenu),
                        item(Icons.Rounded.Inventory2, stringResource(R.string.shell_install_content), null, onInstallContent),
                        item(Icons.Rounded.Refresh, stringResource(R.string.library_refresh), null, onRefreshLibrary),
                        rememberTvFilesMenuItem()
                    )
                ),
                TvMenuSection(
                    stringResource(R.string.shell_tools_section),
                    listOfNotNull(
                        item(Icons.Rounded.Tune, stringResource(R.string.nav_game_manager), PrimaryDestination.GameManager, onNavigateGameManager),
                        item(Icons.Rounded.QueryStats, stringResource(R.string.nav_play_time), PrimaryDestination.PlayTime, onNavigatePlayTime),
                        item(Icons.Rounded.Save, stringResource(R.string.nav_save_manager), PrimaryDestination.SaveData, onNavigateSaveData),
                        item(Icons.Rounded.History, stringResource(R.string.nav_save_states), PrimaryDestination.SaveStates, onNavigateSaveStates),
                        item(Icons.Rounded.Build, stringResource(R.string.nav_patches), PrimaryDestination.Patches, onNavigatePatches)
                    )
                ),
                TvMenuSection(
                    stringResource(R.string.shell_app_section),
                    listOfNotNull(
                        item(Icons.Rounded.Settings, stringResource(R.string.nav_settings), PrimaryDestination.Settings, onNavigateSettings),
                        item(Icons.Rounded.Apps, stringResource(R.string.projects_title), PrimaryDestination.Projects, onNavigateProjects),
                        item(Icons.Rounded.Feedback, stringResource(R.string.feedback_title), PrimaryDestination.Feedback, onNavigateFeedback),
                        resetAllSettings?.let {
                            TvMenuItem(Icons.Rounded.Restore, stringResource(R.string.settings_reset_all_action), destructive = true) { showResetDialog = true }
                        }
                    )
                )
            ),
            menuEnabled = true,
            logo = R.drawable.ic_drawer_app,
            itemShape = neonShape(if (drawerVisualStyle == DrawerVisualStyle.COMPACT) 12.dp else 18.dp),
            content = { content(null) }
        )
        if (showResetDialog && resetAllSettings != null) {
            ResetSettingsDialog(resetAllSettings) { showResetDialog = false }
        }
        return
    }
    val navContent: @Composable () -> Unit = {
        SideNavigation(
            selected = selected,
            onNavigateSetup = onNavigateSetup,
            onNavigateLibrary = onNavigateLibrary,
            onNavigateGameManager = onNavigateGameManager,
            onNavigatePatches = onNavigatePatches,
            onNavigatePlayTime = onNavigatePlayTime,
            onNavigateAchievements = onNavigateAchievements,
            onNavigateSaveData = onNavigateSaveData,
            onNavigateSaveStates = onNavigateSaveStates,
            onNavigateSearch = onNavigateSearch,
            onNavigateSettings = onNavigateSettings,
            onNavigateProfile = onNavigateProfile,
            onNavigateDiscord = onNavigateDiscord,
            onNavigateFeedback = onNavigateFeedback,
            onNavigateHub = onNavigateHub,
            onNavigateProjects = onNavigateProjects,
            onLaunchSystemMenu = onLaunchSystemMenu,
            onOpenPs3Mode = onOpenPs3Mode,
            onInstallContent = onInstallContent,
            onRefreshLibrary = onRefreshLibrary,
            drawerVisualStyle = drawerVisualStyle,
            onCloseDrawer = { }
        )
    }
    val configuration = LocalConfiguration.current
    val isWide = configuration.shouldUseExpandedShell()

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(
                        when (drawerVisualStyle) {
                            DrawerVisualStyle.COMPACT -> 272.dp
                            DrawerVisualStyle.CONSOLE -> 348.dp
                            else -> 320.dp
                        }
                    )
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            ) {
                navContent()
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                content(null)
            }
        }
    } else {
        CompactAdaptiveShell(
            selected = selected,
            onNavigateSetup = onNavigateSetup,
            onNavigateLibrary = onNavigateLibrary,
            onNavigateGameManager = onNavigateGameManager,
            onNavigatePatches = onNavigatePatches,
            onNavigatePlayTime = onNavigatePlayTime,
            onNavigateAchievements = onNavigateAchievements,
            onNavigateSaveData = onNavigateSaveData,
            onNavigateSaveStates = onNavigateSaveStates,
            onNavigateSearch = onNavigateSearch,
            onNavigateSettings = onNavigateSettings,
            onNavigateProfile = onNavigateProfile,
            onNavigateDiscord = onNavigateDiscord,
            onNavigateFeedback = onNavigateFeedback,
            onNavigateHub = onNavigateHub,
            onNavigateProjects = onNavigateProjects,
            onBackClick = onBackClick,
            onLaunchSystemMenu = onLaunchSystemMenu,
            onOpenPs3Mode = onOpenPs3Mode,
            onInstallContent = onInstallContent,
            onRefreshLibrary = onRefreshLibrary,
            drawerVisualStyle = drawerVisualStyle,
            content = content
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
private fun CompactAdaptiveShell(
    selected: PrimaryDestination,
    onNavigateSetup: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateGameManager: () -> Unit,
    onNavigatePatches: () -> Unit,
    onNavigatePlayTime: () -> Unit,
    onNavigateAchievements: () -> Unit,
    onNavigateSaveData: () -> Unit,
    onNavigateSaveStates: () -> Unit,
    onNavigateSearch: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateDiscord: () -> Unit,
    onNavigateFeedback: () -> Unit,
    onNavigateHub: () -> Unit,
    onNavigateProjects: () -> Unit,
    onBackClick: (() -> Unit)?,
    onLaunchSystemMenu: (() -> Unit)?,
    onOpenPs3Mode: (() -> Unit)?,
    onInstallContent: (() -> Unit)?,
    onRefreshLibrary: (() -> Unit)?,
    drawerVisualStyle: DrawerVisualStyle,
    content: @Composable ((() -> Unit)?) -> Unit
) {
    val configuration = LocalConfiguration.current
    val statusPadding = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val isLandscapeCompact = configuration.screenWidthDp > configuration.screenHeightDp
    val drawerWidthFraction = when {
        drawerVisualStyle == DrawerVisualStyle.COMPACT && isLandscapeCompact -> 0.40f
        drawerVisualStyle == DrawerVisualStyle.COMPACT -> 0.66f
        drawerVisualStyle == DrawerVisualStyle.CONSOLE && isLandscapeCompact -> 0.58f
        drawerVisualStyle == DrawerVisualStyle.CONSOLE -> 0.82f
        isLandscapeCompact -> 0.54f
        else -> 0.74f
    }
    val drawerTopPadding = maxOf(statusPadding, 32.dp)
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val mobileLeadingAction = if (selected != PrimaryDestination.Library && onBackClick != null) {
        MobileLeadingAction.Back
    } else {
        MobileLeadingAction.Drawer
    }
    val leadingActionClick = when (mobileLeadingAction) {
        MobileLeadingAction.Drawer -> rememberDebouncedClick {
            scope.launch {
                if (drawerState.isClosed) drawerState.open() else drawerState.close()
            }
        }
        MobileLeadingAction.Back -> {
            { onBackClick?.invoke(); Unit }
        }
    }

    LaunchedEffect(selected, mobileLeadingAction) {
        if (drawerState.isOpen) drawerState.close()
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = mobileLeadingAction == MobileLeadingAction.Drawer,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f),
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(drawerWidthFraction)
                    .widthIn(min = 292.dp, max = 360.dp),
                drawerShape = when (drawerVisualStyle) {
                    DrawerVisualStyle.COMPACT -> neonShapeCorners(topEnd = 12.dp, bottomEnd = 12.dp)
                    DrawerVisualStyle.GLASS -> neonShapeCorners(topEnd = 38.dp, bottomEnd = 38.dp)
                    DrawerVisualStyle.CONSOLE -> neonShape(0.dp)
                    DrawerVisualStyle.CLASSIC -> neonShapeCorners(topEnd = 30.dp, bottomEnd = 30.dp)
                },
                drawerContainerColor = when (drawerVisualStyle) {
                    DrawerVisualStyle.GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    DrawerVisualStyle.CONSOLE -> MaterialTheme.colorScheme.surfaceContainerLowest
                    else -> MaterialTheme.colorScheme.surface
                },
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                drawerTonalElevation = 6.dp,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                SideNavigation(
                    selected = selected,
                    onNavigateSetup = onNavigateSetup,
                    onNavigateLibrary = onNavigateLibrary,
                    onNavigateGameManager = onNavigateGameManager,
                    onNavigatePatches = onNavigatePatches,
                    onNavigatePlayTime = onNavigatePlayTime,
                    onNavigateAchievements = onNavigateAchievements,
                    onNavigateSaveData = onNavigateSaveData,
            onNavigateSaveStates = onNavigateSaveStates,
                    onNavigateSearch = onNavigateSearch,
                    onNavigateSettings = onNavigateSettings,
                    onNavigateProfile = onNavigateProfile,
                    onNavigateDiscord = onNavigateDiscord,
                    onNavigateFeedback = onNavigateFeedback,
                    onNavigateHub = onNavigateHub,
                    onNavigateProjects = onNavigateProjects,
                    onLaunchSystemMenu = onLaunchSystemMenu,
                    onOpenPs3Mode = onOpenPs3Mode,
                    onInstallContent = onInstallContent,
                    onRefreshLibrary = onRefreshLibrary,
                    drawerVisualStyle = drawerVisualStyle,
                    wrapInSurface = false,
                    topInset = drawerTopPadding,
                    onCloseDrawer = { scope.launch { drawerState.snapTo(DrawerValue.Closed) } }
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content(
                if (mobileLeadingAction == MobileLeadingAction.Drawer) leadingActionClick else null
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SideNavigation(
    selected: PrimaryDestination,
    onNavigateSetup: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateGameManager: () -> Unit,
    onNavigatePatches: () -> Unit,
    onNavigatePlayTime: () -> Unit,
    onNavigateAchievements: () -> Unit,
    onNavigateSaveData: () -> Unit,
    onNavigateSaveStates: () -> Unit,
    onNavigateSearch: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateDiscord: () -> Unit,
    onNavigateFeedback: () -> Unit,
    onNavigateHub: () -> Unit,
    onNavigateProjects: () -> Unit,
    onLaunchSystemMenu: (() -> Unit)?,
    onOpenPs3Mode: (() -> Unit)?,
    onInstallContent: (() -> Unit)?,
    onRefreshLibrary: (() -> Unit)?,
    drawerVisualStyle: DrawerVisualStyle,
    wrapInSurface: Boolean = true,
    topInset: Dp = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
    onCloseDrawer: () -> Unit
) {
    val context = LocalContext.current
    val drawerInset = when (drawerVisualStyle) {
        DrawerVisualStyle.COMPACT -> 12.dp
        DrawerVisualStyle.CONSOLE -> 22.dp
        else -> 18.dp
    }
    val drawerBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val drawerBottomPadding = drawerInset + if (wrapInSurface) {
        drawerBottomInset
    } else {
        maxOf(drawerBottomInset, 18.dp)
    }

    val navigateLibrary = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateLibrary()
    }
    val navigateSetup = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateSetup()
    }
    val navigateSearch = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateSearch()
    }
    val navigateGameManager = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateGameManager()
    }
    val navigatePatches = rememberDebouncedClick {
        onCloseDrawer()
        onNavigatePatches()
    }
    val navigatePlayTime = rememberDebouncedClick {
        onCloseDrawer()
        onNavigatePlayTime()
    }
    val navigateAchievements = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateAchievements()
    }
    val navigateSaveStates = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateSaveStates()
    }
    val navigateSaveData = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateSaveData()
    }
    val navigateSettings = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateSettings()
    }
    val navigateProfile = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateProfile()
    }
    val navigateDiscord = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateDiscord()
    }
    val onResetAllSettings = LocalResetAllSettings.current
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val resetAllSettings = onResetAllSettings?.let {
        rememberDebouncedClick { showResetDialog = true }
    }
    val navigateFeedback = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateFeedback()
    }
    val navigateHub = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateHub()
    }
    val navigateProjects = rememberDebouncedClick {
        onCloseDrawer()
        onNavigateProjects()
    }
    val launchSystemMenu = onLaunchSystemMenu?.let {
        rememberDebouncedClick {
            onCloseDrawer()
            it()
        }
    }
    val openPs3Mode = onOpenPs3Mode?.let {
        rememberDebouncedClick {
            onCloseDrawer()
            it()
        }
    }
    val installContent = onInstallContent?.let {
        rememberDebouncedClick {
            onCloseDrawer()
            it()
        }
    }
    val refreshLibrary = onRefreshLibrary?.let {
        rememberDebouncedClick {
            onCloseDrawer()
            it()
        }
    }
    val hasSetupActions = launchSystemMenu != null || installContent != null
    val hasLibraryActions = refreshLibrary != null
    val hasToolsActions = true

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fadingVerticalScroll(rememberScrollState())
                .padding(
                    start = drawerInset,
                    end = drawerInset,
                    top = drawerInset + topInset + 4.dp,
                    bottom = drawerBottomPadding
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_drawer_app),
                    contentDescription = null,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = stringResource(R.string.app_name_emucorec),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp)
                )
            }
            DrawerSectionTitle(stringResource(R.string.shell_quick_actions))
            ShellItem(
                icon = Icons.Rounded.Games,
                label = stringResource(R.string.nav_library),
                selected = selected == PrimaryDestination.Library,
                onClick = navigateLibrary
            )
            if (openPs3Mode != null) {
                ShellAction(
                    icon = Icons.Rounded.VideogameAsset,
                    label = stringResource(R.string.nav_ps3_mode),
                    onClick = openPs3Mode
                )
            }
            ShellItem(
                icon = Icons.Rounded.SettingsEthernet,
                label = stringResource(R.string.nav_setup),
                selected = selected == PrimaryDestination.Setup,
                onClick = navigateSetup
            )
            ShellItem(
                icon = Icons.Rounded.Search,
                label = stringResource(R.string.nav_catalog),
                selected = selected == PrimaryDestination.Search,
                onClick = navigateSearch
            )
            ShellItem(
                icon = Icons.Rounded.Newspaper,
                label = stringResource(R.string.hub_title),
                selected = selected == PrimaryDestination.Hub,
                onClick = navigateHub
            )
            ShellItem(
                icon = Icons.Rounded.EmojiEvents,
                label = stringResource(R.string.nav_achievements),
                selected = selected == PrimaryDestination.Achievements,
                onClick = navigateAchievements
            )
            ShellItem(
                icon = Icons.Rounded.AccountCircle,
                label = stringResource(R.string.nav_profile),
                selected = selected == PrimaryDestination.Profile,
                onClick = navigateProfile
            )
            ShellItem(
                icon = Icons.Rounded.Forum,
                label = stringResource(R.string.discord_title),
                selected = selected == PrimaryDestination.Discord,
                onClick = navigateDiscord
            )

            if (hasSetupActions) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                DrawerSectionTitle(stringResource(R.string.shell_setup_section))
                if (launchSystemMenu != null) {
                    ShellAction(
                        icon = Icons.Rounded.Home,
                        label = stringResource(R.string.shell_launch_system_menu),
                        onClick = launchSystemMenu
                    )
                }
                if (installContent != null) {
                    ShellAction(
                        icon = Icons.Rounded.Inventory2,
                        label = stringResource(R.string.shell_install_content),
                        onClick = installContent
                    )
                }
            }

            if (hasLibraryActions) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                DrawerSectionTitle(stringResource(R.string.shell_library_section))
                ShellAction(
                    icon = Icons.Rounded.Refresh,
                    label = stringResource(R.string.library_refresh),
                    onClick = refreshLibrary
                )
            }

            if (hasToolsActions) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                DrawerSectionTitle(stringResource(R.string.shell_tools_section))
                ShellItem(
                    icon = Icons.Rounded.Tune,
                    label = stringResource(R.string.nav_game_manager),
                    selected = selected == PrimaryDestination.GameManager,
                    onClick = navigateGameManager
                )
                ShellItem(
                    icon = Icons.Rounded.QueryStats,
                    label = stringResource(R.string.nav_play_time),
                    selected = selected == PrimaryDestination.PlayTime,
                    onClick = navigatePlayTime
                )
                ShellItem(
                    icon = Icons.Rounded.Save,
                    label = stringResource(R.string.nav_save_manager),
                    selected = selected == PrimaryDestination.SaveData,
                    onClick = navigateSaveData
                )
                ShellItem(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.nav_save_states),
                    selected = selected == PrimaryDestination.SaveStates,
                    onClick = navigateSaveStates
                )
                ShellItem(
                    icon = Icons.Rounded.Build,
                    label = stringResource(R.string.nav_patches),
                    selected = selected == PrimaryDestination.Patches,
                    onClick = navigatePatches
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            DrawerSectionTitle(stringResource(R.string.shell_app_section))
            ShellItem(
                icon = Icons.Rounded.Settings,
                label = stringResource(R.string.nav_settings),
                selected = selected == PrimaryDestination.Settings,
                onClick = navigateSettings
            )
            ShellItem(
                icon = Icons.Rounded.Apps,
                label = stringResource(R.string.projects_title),
                selected = selected == PrimaryDestination.Projects,
                onClick = navigateProjects
            )
            ShellItem(
                icon = Icons.Rounded.Feedback,
                label = stringResource(R.string.feedback_title),
                selected = selected == PrimaryDestination.Feedback,
                onClick = navigateFeedback
            )
            if (resetAllSettings != null) {
                ShellAction(
                    icon = Icons.Rounded.Restore,
                    label = stringResource(R.string.settings_reset_all_action),
                    destructive = true,
                    onClick = resetAllSettings
                )
            }
        }
    }

    if (showResetDialog && onResetAllSettings != null) {
        ResetSettingsDialog(
            onReset = {
                onCloseDrawer()
                onResetAllSettings()
            },
            onClose = { showResetDialog = false }
        )
    }
    CompositionLocalProvider(LocalDrawerVisualStyle provides drawerVisualStyle) {
        if (wrapInSurface) {
            Surface(
                modifier = Modifier.fillMaxHeight(),
                shape = when (drawerVisualStyle) {
                    DrawerVisualStyle.COMPACT -> neonShape(14.dp)
                    DrawerVisualStyle.GLASS -> neonShape(36.dp)
                    DrawerVisualStyle.CONSOLE -> neonShape(8.dp)
                    DrawerVisualStyle.CLASSIC -> neonShape(30.dp)
                },
                color = when (drawerVisualStyle) {
                    DrawerVisualStyle.GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                    DrawerVisualStyle.CONSOLE -> MaterialTheme.colorScheme.surfaceContainerLowest
                    else -> MaterialTheme.colorScheme.surface
                },
                tonalElevation = if (drawerVisualStyle == DrawerVisualStyle.COMPACT) 0.dp else 2.dp
            ) {
                content()
            }
        } else {
            content()
        }
    }
}

/** An action row in the drawer: the same row as a destination, so every entry has one look. */
@Composable
private fun ShellAction(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    ShellItem(icon = icon, label = label, selected = false, destructive = destructive, onClick = onClick)
}

/** Asks once more before every setting goes back to its default. */
@Composable
private fun ResetSettingsDialog(onReset: () -> Unit, onClose: () -> Unit) {
    com.sbro.emucorec.ui.common.DestructiveConfirmDialog(
        title = stringResource(R.string.settings_reset_all_action),
        message = stringResource(R.string.settings_reset_all_confirm),
        confirmLabel = stringResource(R.string.settings_reset_all_confirm_button),
        onConfirm = {
            onClose()
            onReset()
        },
        onDismissRequest = onClose
    )
}

/** A section heading in the drawer; one style for every section. */
@Composable
private fun DrawerSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun ShellItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val style = LocalDrawerVisualStyle.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .focusable(),
        shape = when (style) {
            DrawerVisualStyle.COMPACT -> neonShape(9.dp)
            DrawerVisualStyle.GLASS -> neonShape(22.dp)
            DrawerVisualStyle.CONSOLE -> neonShape(6.dp)
            DrawerVisualStyle.CLASSIC -> neonShape(18.dp)
        },
        color = when {
            selected && style == DrawerVisualStyle.CONSOLE -> MaterialTheme.colorScheme.primaryContainer
            selected -> MaterialTheme.colorScheme.primary.copy(
                alpha = if (style == DrawerVisualStyle.GLASS) 0.22f else 0.16f
            )
            style == DrawerVisualStyle.COMPACT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.06f)
            style == DrawerVisualStyle.GLASS -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.26f)
            style == DrawerVisualStyle.CONSOLE -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f)
        },
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (style == DrawerVisualStyle.COMPACT) 12.dp else 16.dp,
                vertical = when (style) {
                    DrawerVisualStyle.COMPACT -> 10.dp
                    DrawerVisualStyle.CONSOLE -> 16.dp
                    else -> 12.dp
                }
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    destructive -> MaterialTheme.colorScheme.error
                    selected -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(if (style == DrawerVisualStyle.CONSOLE) 22.dp else 20.dp)
            )
            Text(
                text = label,
                style = when (style) {
                    DrawerVisualStyle.COMPACT -> MaterialTheme.typography.labelLarge
                    DrawerVisualStyle.CONSOLE -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                },
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}
