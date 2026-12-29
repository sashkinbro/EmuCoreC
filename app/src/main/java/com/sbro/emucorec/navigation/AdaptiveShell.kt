// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.navigation

import com.sbro.emucorec.data.DrawerItemId
import com.sbro.emucorec.data.DrawerGroupId
import androidx.compose.runtime.key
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
        val customization = LocalCustomizationSettings.current
        val actions = mapOf(
            DrawerItemId.LIBRARY to onNavigateLibrary,
            DrawerItemId.SETUP to onNavigateSetup,
            DrawerItemId.CATALOG_SEARCH to onNavigateSearch,
            DrawerItemId.HUB to onNavigateHub,
            DrawerItemId.ACHIEVEMENTS to onNavigateAchievements,
            DrawerItemId.PROFILE to onNavigateProfile,
            DrawerItemId.DISCORD to onNavigateDiscord,
            DrawerItemId.SYSTEM_MENU to onLaunchSystemMenu,
            DrawerItemId.INSTALL_CONTENT to onInstallContent,
            DrawerItemId.REFRESH_LIBRARY to onRefreshLibrary,
            DrawerItemId.GAME_MANAGER to onNavigateGameManager,
            DrawerItemId.PLAY_TIME to onNavigatePlayTime,
            DrawerItemId.SAVE_DATA to onNavigateSaveData,
            DrawerItemId.SAVE_STATES to onNavigateSaveStates,
            DrawerItemId.PATCHES to onNavigatePatches,
            DrawerItemId.APP_SETTINGS to onNavigateSettings,
            DrawerItemId.PROJECTS to onNavigateProjects,
            DrawerItemId.FEEDBACK to onNavigateFeedback
        )
        @Composable
        fun items(group: DrawerGroupId): List<TvMenuItem> =
            group.shown(customization.drawerItemOrder, customization.hiddenDrawerItems, actions).map { (id, action) ->
                TvMenuItem(drawerItemIcon(id), drawerItemLabel(id), selected = id.destination == selected, onClick = action)
            }
        TvShell(
            sections = listOf(
                TvMenuSection(stringResource(DrawerGroupId.QUICK.title), items(DrawerGroupId.QUICK)),
                // A TV has the library's own actions and its files with the setup ones.
                TvMenuSection(
                    stringResource(DrawerGroupId.SETUP.title),
                    items(DrawerGroupId.SETUP) + items(DrawerGroupId.LIBRARY) + listOfNotNull(rememberTvFilesMenuItem())
                ),
                TvMenuSection(stringResource(DrawerGroupId.TOOLS.title), items(DrawerGroupId.TOOLS)),
                TvMenuSection(
                    stringResource(DrawerGroupId.APP.title),
                    items(DrawerGroupId.APP) + listOfNotNull(
                        resetAllSettings?.let {
                            TvMenuItem(Icons.Rounded.Restore, stringResource(R.string.settings_reset_all_action), destructive = true) { showResetDialog = true }
                        }
                    )
                )
            ).filter { it.items.isNotEmpty() },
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
                    // A wider one would stick out from the edge while closed.
                    .width((configuration.screenWidthDp * drawerWidthFraction).dp.coerceIn(292.dp, 360.dp)),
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
    val customization = LocalCustomizationSettings.current
    val actions = mapOf(
        DrawerItemId.LIBRARY to navigateLibrary,
        DrawerItemId.PS3_MODE to openPs3Mode,
        DrawerItemId.SETUP to navigateSetup,
        DrawerItemId.CATALOG_SEARCH to navigateSearch,
        DrawerItemId.HUB to navigateHub,
        DrawerItemId.ACHIEVEMENTS to navigateAchievements,
        DrawerItemId.PROFILE to navigateProfile,
        DrawerItemId.DISCORD to navigateDiscord,
        DrawerItemId.SYSTEM_MENU to launchSystemMenu,
        DrawerItemId.INSTALL_CONTENT to installContent,
        DrawerItemId.REFRESH_LIBRARY to refreshLibrary,
        DrawerItemId.GAME_MANAGER to navigateGameManager,
        DrawerItemId.PLAY_TIME to navigatePlayTime,
        DrawerItemId.SAVE_DATA to navigateSaveData,
        DrawerItemId.SAVE_STATES to navigateSaveStates,
        DrawerItemId.PATCHES to navigatePatches,
        DrawerItemId.APP_SETTINGS to navigateSettings,
        DrawerItemId.PROJECTS to navigateProjects,
        DrawerItemId.FEEDBACK to navigateFeedback
    )
    val groups = DrawerGroupId.entries
        .map { it to it.shown(customization.drawerItemOrder, customization.hiddenDrawerItems, actions) }
        .filter { (_, items) -> items.isNotEmpty() }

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
            groups.forEachIndexed { index, (group, items) ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
                DrawerSectionTitle(stringResource(group.title))
                items.forEach { (id, action) ->
                    key(id) {
                        ShellItem(
                            icon = drawerItemIcon(id),
                            label = drawerItemLabel(id),
                            selected = id.destination == selected,
                            onClick = action
                        )
                    }
                }
            }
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

/** What of a group is on the screen: not hidden, and with something to do here. */
private fun DrawerGroupId.shown(
    order: List<DrawerItemId>,
    hidden: Set<DrawerItemId>,
    actions: Map<DrawerItemId, (() -> Unit)?>
): List<Pair<DrawerItemId, () -> Unit>> = ordered(order).mapNotNull { id ->
    actions[id]?.takeIf { id.required || id !in hidden }?.let { id to it }
}

/** The page an item opens, lit in the drawer while it is on the screen; null for an action. */
private val DrawerItemId.destination: PrimaryDestination?
    get() = when (this) {
        DrawerItemId.LIBRARY -> PrimaryDestination.Library
        DrawerItemId.SETUP -> PrimaryDestination.Setup
        DrawerItemId.CATALOG_SEARCH -> PrimaryDestination.Search
        DrawerItemId.HUB -> PrimaryDestination.Hub
        DrawerItemId.ACHIEVEMENTS -> PrimaryDestination.Achievements
        DrawerItemId.PROFILE -> PrimaryDestination.Profile
        DrawerItemId.DISCORD -> PrimaryDestination.Discord
        DrawerItemId.GAME_MANAGER -> PrimaryDestination.GameManager
        DrawerItemId.PLAY_TIME -> PrimaryDestination.PlayTime
        DrawerItemId.SAVE_DATA -> PrimaryDestination.SaveData
        DrawerItemId.SAVE_STATES -> PrimaryDestination.SaveStates
        DrawerItemId.PATCHES -> PrimaryDestination.Patches
        DrawerItemId.APP_SETTINGS -> PrimaryDestination.Settings
        DrawerItemId.PROJECTS -> PrimaryDestination.Projects
        DrawerItemId.FEEDBACK -> PrimaryDestination.Feedback
        DrawerItemId.PS3_MODE, DrawerItemId.SYSTEM_MENU, DrawerItemId.INSTALL_CONTENT, DrawerItemId.REFRESH_LIBRARY -> null
    }

internal val DrawerGroupId.title: Int
    get() = when (this) {
        DrawerGroupId.QUICK -> R.string.shell_quick_actions
        DrawerGroupId.SETUP -> R.string.shell_setup_section
        DrawerGroupId.LIBRARY -> R.string.shell_library_section
        DrawerGroupId.TOOLS -> R.string.shell_tools_section
        DrawerGroupId.APP -> R.string.shell_app_section
    }

internal fun drawerItemIcon(item: DrawerItemId): ImageVector = when (item) {
    DrawerItemId.LIBRARY -> Icons.Rounded.Games
    DrawerItemId.PS3_MODE -> Icons.Rounded.VideogameAsset
    DrawerItemId.SETUP -> Icons.Rounded.SettingsEthernet
    DrawerItemId.CATALOG_SEARCH -> Icons.Rounded.Search
    DrawerItemId.HUB -> Icons.Rounded.Newspaper
    DrawerItemId.ACHIEVEMENTS -> Icons.Rounded.EmojiEvents
    DrawerItemId.PROFILE -> Icons.Rounded.AccountCircle
    DrawerItemId.DISCORD -> Icons.Rounded.Forum
    DrawerItemId.SYSTEM_MENU -> Icons.Rounded.Home
    DrawerItemId.INSTALL_CONTENT -> Icons.Rounded.Inventory2
    DrawerItemId.REFRESH_LIBRARY -> Icons.Rounded.Refresh
    DrawerItemId.GAME_MANAGER -> Icons.Rounded.Tune
    DrawerItemId.PLAY_TIME -> Icons.Rounded.QueryStats
    DrawerItemId.SAVE_DATA -> Icons.Rounded.Save
    DrawerItemId.SAVE_STATES -> Icons.Rounded.History
    DrawerItemId.PATCHES -> Icons.Rounded.Build
    DrawerItemId.APP_SETTINGS -> Icons.Rounded.Settings
    DrawerItemId.PROJECTS -> Icons.Rounded.Apps
    DrawerItemId.FEEDBACK -> Icons.Rounded.Feedback
}

@Composable
internal fun drawerItemLabel(item: DrawerItemId): String = stringResource(
    when (item) {
        DrawerItemId.LIBRARY -> R.string.nav_library
        DrawerItemId.PS3_MODE -> R.string.nav_ps3_mode
        DrawerItemId.SETUP -> R.string.nav_setup
        DrawerItemId.CATALOG_SEARCH -> R.string.nav_catalog
        DrawerItemId.HUB -> R.string.hub_title
        DrawerItemId.ACHIEVEMENTS -> R.string.nav_achievements
        DrawerItemId.PROFILE -> R.string.nav_profile
        DrawerItemId.DISCORD -> R.string.discord_title
        DrawerItemId.SYSTEM_MENU -> R.string.shell_launch_system_menu
        DrawerItemId.INSTALL_CONTENT -> R.string.shell_install_content
        DrawerItemId.REFRESH_LIBRARY -> R.string.library_refresh
        DrawerItemId.GAME_MANAGER -> R.string.nav_game_manager
        DrawerItemId.PLAY_TIME -> R.string.nav_play_time
        DrawerItemId.SAVE_DATA -> R.string.nav_save_manager
        DrawerItemId.SAVE_STATES -> R.string.nav_save_states
        DrawerItemId.PATCHES -> R.string.nav_patches
        DrawerItemId.APP_SETTINGS -> R.string.nav_settings
        DrawerItemId.PROJECTS -> R.string.projects_title
        DrawerItemId.FEEDBACK -> R.string.feedback_title
    }
)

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
