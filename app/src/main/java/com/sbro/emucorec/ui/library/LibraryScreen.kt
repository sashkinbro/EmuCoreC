// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.pm.ShortcutManagerCompat
import com.sbro.emucorec.tv.LocalTvFilePicker
import com.sbro.emucorec.tv.TvFilePurpose
import com.sbro.emucorec.ui.common.focusFrame
import com.sbro.emucorec.ui.common.safeLaunch
import com.sbro.emucorec.ui.common.showNoDocumentPickerMessage
import com.sbro.emucorec.ui.theme.style.FilledTonalButton
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.sbro.emucorec.tv.TvPageStart
import com.sbro.emucorec.core.LocalTvUiEnvironment
import androidx.compose.ui.layout.layout
import com.sbro.emucorec.ui.common.DestructiveConfirmDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import com.sbro.emucorec.ui.common.AppAlertDialog as AlertDialog
import com.sbro.emucorec.ui.theme.style.Button
import com.sbro.emucorec.ui.theme.style.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.material3.Text
import com.sbro.emucorec.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorec.R
import com.sbro.emucorec.data.LibraryLayoutPreferences
import com.sbro.emucorec.data.Ps3CatalogRepository
import com.sbro.emucorec.ui.common.EmptyStateCard
import com.sbro.emucorec.ui.common.LocalImage
import com.sbro.emucorec.ui.common.UrlImage
import com.sbro.emucorec.ui.common.CustomizationBackground
import com.sbro.emucorec.ui.common.NavigationMenuButton
import com.sbro.emucorec.ui.common.ScreenTopBarSurface
import com.sbro.emucorec.ui.common.EmuCoreLoadingAnimation
import com.sbro.emucorec.ui.common.rememberDebouncedClick
import com.sbro.emucorec.ui.common.COVER_ART_ASPECT_RATIO
import com.sbro.emucorec.ui.common.igdbCoverUrl
import com.sbro.emucorec.ui.theme.CardContentPadding
import com.sbro.emucorec.ui.theme.LocalCustomizationSettings
import com.sbro.emucorec.ui.theme.ScreenContentBottomPadding
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonButtonShape
import com.sbro.emucorec.ui.common.FadingLazyColumn

internal enum class LibraryLayoutMode {
    LIST,
    GRID
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    onLaunchGame: (String, String) -> Unit,
    onOpenSaveManager: (String) -> Unit,
    onOpenGameManager: (String) -> Unit,
    onOpenPatches: (String) -> Unit,
    onOpenPlayTime: (String) -> Unit,
    onOpenAchievements: (String) -> Unit,
    onOpenCatalogEntry: (Long) -> Unit,
    onOpenPs3Mode: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    onInstallGame: (() -> Unit)? = null,
    viewModel: LibraryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val tv = LocalTvUiEnvironment.current.enabled
    val startFocus = remember { FocusRequester() }
    TvPageStart(loading = !uiState.hasLoadedOnce) { startFocus.requestFocus() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val catalogRepository = remember(context) { Ps3CatalogRepository(context.applicationContext) }
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val customization = LocalCustomizationSettings.current
    val refreshClick = rememberDebouncedClick(onClick = viewModel::refresh)
    val tvFiles = LocalTvFilePicker.current
    val gameFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.addGameDirectory(uri) { _, message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
        }
    }
    val chooseFolderClick = rememberDebouncedClick {
        tvFiles?.expect(TvFilePurpose.GAMES)
        gameFolderPicker.safeLaunch(null) { context.showNoDocumentPickerMessage() }
    }
    val layoutPreferences = remember(context) { LibraryLayoutPreferences(context) }
    var layoutMode by rememberSaveable {
        mutableStateOf(
            LibraryLayoutMode.entries.firstOrNull { it.name == layoutPreferences.layoutMode }
                ?: LibraryLayoutMode.GRID
        )
    }
    val optionsPreferences = remember(context) { LibraryOptionsPreferences(context) }
    var sortOption by rememberSaveable { mutableStateOf(optionsPreferences.sortOption) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var showLibraryOptions by rememberSaveable { mutableStateOf(false) }
    var sortMetadata by remember { mutableStateOf<Map<String, LibrarySortMetadata>>(emptyMap()) }
    var sizeMetadataPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(uiState.items, uiState.isLoading, sortOption) {
        if (uiState.isLoading) {
            // Refresh invalidates filesystem metadata; queries and layout changes do not.
            sortMetadata = emptyMap()
            sizeMetadataPaths = emptySet()
        } else if (sortOption.requiresMetadata) {
            val needsSize = sortOption == LibrarySortOption.SIZE_ASC || sortOption == LibrarySortOption.SIZE_DESC
            val missing = uiState.items.filter { it.installPath !in sortMetadata || (needsSize && it.installPath !in sizeMetadataPaths) }
            if (missing.isNotEmpty()) {
                val loaded = withContext(Dispatchers.IO) { readLibrarySortMetadata(missing, sortOption) }
                sortMetadata = sortMetadata + loaded
                if (needsSize) sizeMetadataPaths = sizeMetadataPaths + loaded.keys
            }
        }
    }
    val displayedItems = remember(uiState.items, sortOption, sortMetadata) {
        sortLibraryGames(uiState.items, sortOption, sortMetadata)
    }
    var deleteGameId by remember { mutableStateOf<String?>(null) }

    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val gameCountSubtitle = pluralStringResource(
        R.plurals.library_game_count,
        uiState.items.size,
        uiState.items.size
    )
    val deleteGameLabel = stringResource(R.string.detail_delete_game)
    val manageSaveDataLabel = stringResource(R.string.save_manager_open_for_game)
    val manageGameSettingsLabel = stringResource(R.string.game_manager_open_for_game)
    val patchesLabel = stringResource(R.string.patches_open_for_game)
    val playTimeLabel = stringResource(R.string.play_time_open_for_game)
    val achievementsLabel = stringResource(R.string.achievements_open_for_game)
    val openCatalogLabel = stringResource(R.string.catalog_open_for_game)
    val catalogSerialNotFound = stringResource(R.string.catalog_serial_not_found)
    val addShortcutLabel = stringResource(R.string.library_add_shortcut)
    // The home screen of a TV may have no place for shortcuts.
    val shortcuts = !LocalTvUiEnvironment.current.enabled ||
        remember(context) { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
    val shortcutRequestedMessage = stringResource(R.string.library_shortcut_requested)
    val shortcutUnsupportedMessage = stringResource(R.string.library_shortcut_unsupported)
    val shortcutFailedMessage = stringResource(R.string.library_shortcut_failed)
    val deleteGameConfirmTitle = stringResource(R.string.detail_delete_game_confirm_title)
    val deleteGameConfirmBody = stringResource(R.string.detail_delete_game_confirm_body)
    val deleteGameFailedMessage = stringResource(R.string.detail_delete_game_failed)
    val containerWidthDp = with(density) { windowInfo.containerSize.width.toDp() }
    val gridColumns = remember(containerWidthDp, customization.coverSizePercent) {
        LibraryGridSizing.columnsForWidth(
            containerWidthDp.value,
            customization.coverSizePercent
        )
    }
    val libraryState = rememberLazyListState()
    val coverRequests = remember(displayedItems) {
        displayedItems.mapNotNull { game ->
            val url = game.catalogCoverUrl?.takeIf { it.isNotBlank() }?.let(::igdbCoverUrl)
            val key = url ?: game.iconPath?.takeIf { it.isNotBlank() }
            key?.let { it to LibraryArtworkRequest(url, game.iconPath) }
        }.toMap()
    }
    val coverWindow = remember(displayedItems, layoutMode, gridColumns) {
        val columns = if (layoutMode == LibraryLayoutMode.LIST) 1 else gridColumns.coerceAtLeast(1)
        HomeCoverPrefetchWindow(displayedItems.chunked(columns).map { row ->
            HomeCoverPrefetchRow(row.first().titleId, row.map { game ->
                game.catalogCoverUrl?.takeIf { it.isNotBlank() }?.let(::igdbCoverUrl)
                    ?: game.iconPath?.takeIf { it.isNotBlank() }
            })
        })
    }
    // On a TV the page starts on its first game.
    val startGame = displayedItems.firstOrNull()
    val coverDecodeEdge = if (layoutMode == LibraryLayoutMode.LIST) 256 else 640
    val prefetchLoad: suspend (String) -> Unit = remember(context, coverRequests, coverDecodeEdge) {
        { key ->
            coverRequests[key]?.let { request ->
                prefetchLibraryArtwork(context.applicationContext, request, coverDecodeEdge)
            }
        }
    }
    HomeCoverPrefetch(libraryState, coverWindow, !uiState.isLoading || uiState.hasLoadedOnce, prefetchLoad)
    val openCatalogBySerial: (String) -> Unit = { titleId ->
        coroutineScope.launch {
            val match = withContext(Dispatchers.IO) { catalogRepository.findBySerial(titleId) }
            if (match != null) {
                onOpenCatalogEntry(match.igdbId)
            } else {
                Toast.makeText(context, catalogSerialNotFound, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CustomizationBackground(
            path = customization.backgroundPath,
            mimeType = customization.backgroundMimeType,
            modifier = Modifier.matchParentSize()
        )
        if (customization.backgroundPath != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
            )
        }
        // A theme's animated background, when the user has not picked a background of their own.
        val liveBackground = com.sbro.emucorec.ui.theme.LocalThemeExtras.current.liveBackground?.takeIf {
            customization.backgroundPath == null
        }
        val liveBackgroundsOn by remember(context) { com.sbro.emucorec.data.AppPreferences(context).liveThemeBackgroundsFlow }
            .collectAsState(initial = true)
        // A theme's AGSL background (Android 13+) replaces its code-drawn motion; a shader that fails
        // falls back to the motion. With live backgrounds off it shows a still frame.
        val themeExtras = com.sbro.emucorec.ui.theme.LocalThemeExtras.current
        val liveShader = themeExtras.liveShader?.takeIf {
            customization.backgroundPath == null && com.sbro.emucorec.ui.theme.themeShadersSupported()
        }
        var liveShaderFailed by remember(liveShader) { mutableStateOf(false) }
        if (liveShader != null && !liveShaderFailed &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            com.sbro.emucorec.ui.theme.ShaderThemeBackground(
                shader = liveShader,
                image = themeExtras.backgroundFile,
                stretchImage = themeExtras.backgroundStretch,
                primary = MaterialTheme.colorScheme.primary,
                secondary = MaterialTheme.colorScheme.secondary,
                tertiary = MaterialTheme.colorScheme.tertiary,
                ink = MaterialTheme.colorScheme.onBackground,
                background = MaterialTheme.colorScheme.background,
                animate = liveBackgroundsOn,
                onFailure = { liveShaderFailed = true },
                dim = themeExtras.backgroundDim,
                modifier = Modifier.matchParentSize()
            )
        } else if (liveBackground != null && liveBackgroundsOn) {
            com.sbro.emucorec.ui.theme.LiveThemeBackground(
                background = liveBackground,
                primary = MaterialTheme.colorScheme.primary,
                secondary = MaterialTheme.colorScheme.secondary,
                tertiary = MaterialTheme.colorScheme.tertiary,
                ink = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.matchParentSize()
            )
        }
        // X shows the loader as the whole content area on a first scan, centred on the screen,
        // instead of a spinner below a header that still reads "0 games". Keyed on the load
        // result rather than on isLoading so no transient loading=false can uncover the list.
        val showLoading = !uiState.hasLoadedOnce
        if (showLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmuCoreLoadingAnimation(size = 80.dp)
            }
        } else {
        FadingLazyColumn(
            state = libraryState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = ScreenHorizontalPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = topInset + 8.dp,
                bottom = ScreenContentBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item {
                ScreenTopBarSurface(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onMenuClick != null) {
                            NavigationMenuButton(
                                onClick = onMenuClick,
                                modifier = Modifier.padding(end = 14.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.nav_library),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (tv && displayedItems.isNotEmpty()) {
                                    "$gameCountSubtitle  ·  ${stringResource(R.string.tv_hold_ok_options)}"
                                } else {
                                    gameCountSubtitle
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LibraryHeaderActions(
                        optionsExpanded = showLibraryOptions,
                        onOptionsExpandedChange = { showLibraryOptions = it },
                        refreshing = uiState.isLoading,
                        searchExpanded = searchExpanded,
                        onToggleSearch = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) viewModel.updateQuery("")
                        },
                        layoutMode = layoutMode,
                        onToggleLayout = {
                            layoutMode = if (layoutMode == LibraryLayoutMode.LIST) LibraryLayoutMode.GRID else LibraryLayoutMode.LIST
                            layoutPreferences.layoutMode = layoutMode.name
                        },
                        sortOption = sortOption,
                        onSortSelected = {
                            sortOption = it
                            optionsPreferences.sortOption = it
                        },
                        onOpenPs3Mode = onOpenPs3Mode,
                        onRefresh = refreshClick,
                    )
                }
            }

        if (searchExpanded) {
            item {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = viewModel::updateQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.home_search)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    },
                    trailingIcon = {
                        if (uiState.query.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateQuery("") }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.home_search_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = neonShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }

        if (uiState.items.isEmpty() && (!uiState.isLoading || uiState.hasLoadedOnce)) {
            item {
                // The folders open, but there is no game in them yet.
                val foldersAreEmpty = uiState.query.isBlank() && uiState.hasGameFolders
                EmptyStateCard(
                    icon = if (uiState.query.isBlank()) Icons.Rounded.FolderOpen else Icons.Rounded.Search,
                    title = stringResource(if (uiState.query.isBlank()) R.string.library_empty_title else R.string.home_empty_search_title),
                    body = stringResource(
                        when {
                            foldersAreEmpty -> R.string.library_folders_empty_body
                            uiState.query.isBlank() -> R.string.library_empty_body
                            else -> R.string.home_empty_search_subtitle
                        }
                    ),
                    action = {
                        if (foldersAreEmpty) {
                            Button(
                                shape = neonButtonShape(),
                                onClick = chooseFolderClick,
                                modifier = Modifier.focusRequester(startFocus)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.library_choose_another_folder))
                            }
                            Spacer(Modifier.height(10.dp))
                            if (tv && onInstallGame != null) {
                                FilledTonalButton(shape = neonButtonShape(), onClick = onInstallGame) {
                                    Icon(Icons.Rounded.Archive, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.shell_install_content))
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                            FilledTonalButton(shape = neonButtonShape(), onClick = refreshClick) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.library_refresh))
                            }
                        } else if (uiState.query.isBlank()) {
                            if (tv && onInstallGame != null) {
                                Button(
                                    shape = neonButtonShape(),
                                    onClick = onInstallGame,
                                    modifier = Modifier.focusRequester(startFocus)
                                ) {
                                    Icon(Icons.Rounded.Archive, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.shell_install_content))
                                }
                                Spacer(Modifier.height(10.dp))
                                FilledTonalButton(shape = neonButtonShape(), onClick = refreshClick) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.library_refresh))
                                }
                            } else Button(shape = neonButtonShape(), onClick = refreshClick) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.library_refresh))
                            }
                        } else {
                            TextButton(onClick = { viewModel.updateQuery("") }) {
                                Text(stringResource(R.string.home_search_clear))
                            }
                        }
                    },
                )
            }
        } else if (layoutMode == LibraryLayoutMode.LIST) {
            items(displayedItems, key = { it.titleId }) { game ->
                val selectGameClick = rememberDebouncedClick { onLaunchGame(game.titleId, game.installPath) }
                val shape = neonShape(24.dp)
                val start = game == startGame
                var menuExpanded by remember(game.titleId) { mutableStateOf(false) }
                Box {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (start) Modifier.focusRequester(startFocus) else Modifier)
                            .focusFrame(shape)
                            .clip(shape)
                            .combinedClickable(
                                onClick = selectGameClick,
                                onLongClick = { menuExpanded = true }
                            ),
                        shape = shape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f))
                    ) {
                        Row(
                            modifier = Modifier.padding(CardContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LibraryGameArtwork(
                                localPath = game.iconPath,
                                coverUrl = game.catalogCoverUrl,
                                title = game.title,
                                modifier = Modifier.width(66.dp),
                                artworkAspectRatio = COVER_ART_ASPECT_RATIO,
                                decodeEdgePx = 256,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = game.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = game.titleId,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = game.version ?: stringResource(R.string.common_not_available),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (shortcuts) DropdownMenuItem(
                            text = { Text(addShortcutLabel) },
                            onClick = {
                                val message = when (GameShortcutInstaller.requestPinnedShortcut(context, game.titleId, game.title, game.iconPath)) {
                                    GameShortcutInstaller.Result.Requested -> shortcutRequestedMessage
                                    GameShortcutInstaller.Result.Unsupported -> shortcutUnsupportedMessage
                                    GameShortcutInstaller.Result.Failed -> shortcutFailedMessage
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(openCatalogLabel) },
                            onClick = {
                                openCatalogBySerial(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(manageGameSettingsLabel) },
                            onClick = {
                                onOpenGameManager(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(patchesLabel) },
                            onClick = {
                                onOpenPatches(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Build,
                                    contentDescription = null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(playTimeLabel) },
                            onClick = {
                                onOpenPlayTime(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.QueryStats,
                                    contentDescription = null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(achievementsLabel) },
                            onClick = {
                                onOpenAchievements(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(manageSaveDataLabel) },
                            onClick = {
                                onOpenSaveManager(game.titleId)
                                menuExpanded = false
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null
                                )
                            }
                        )
                        if (!game.isCustomFolderGame) {
                            DropdownMenuItem(
                                text = { Text(deleteGameLabel) },
                                onClick = {
                                    deleteGameId = game.titleId
                                    menuExpanded = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = null
                                    )
                                }
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = displayedItems.chunked(gridColumns),
                key = { row -> row.firstOrNull()?.titleId ?: row.hashCode().toString() }
            ) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { game ->
                        val selectGameClick = rememberDebouncedClick { onLaunchGame(game.titleId, game.installPath) }
                        // The card IS the cover: full-bleed artwork, no inner
                        // frame, no border ring and no title block under it. The
                        // title still lives in the detail screen and the
                        // accessibility description.
                        val shape = neonShape(20.dp)
                        var menuExpanded by remember(game.titleId) { mutableStateOf(false) }
                        Box(modifier = Modifier.weight(1f)) {
                            LibraryGameArtwork(
                                localPath = game.iconPath,
                                coverUrl = game.catalogCoverUrl,
                                title = game.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (game == startGame) Modifier.focusRequester(startFocus) else Modifier)
                                    .focusFrame(shape)
                                    .clip(shape)
                                    .combinedClickable(
                                        onClick = selectGameClick,
                                        onLongClick = { menuExpanded = true }
                                    ),
                                artworkAspectRatio = COVER_ART_ASPECT_RATIO,
                                shape = shape,
                                border = null,
                            )
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                if (shortcuts) DropdownMenuItem(
                                    text = { Text(addShortcutLabel) },
                                    onClick = {
                                        val message = when (GameShortcutInstaller.requestPinnedShortcut(context, game.titleId, game.title, game.iconPath)) {
                                            GameShortcutInstaller.Result.Requested -> shortcutRequestedMessage
                                            GameShortcutInstaller.Result.Unsupported -> shortcutUnsupportedMessage
                                            GameShortcutInstaller.Result.Failed -> shortcutFailedMessage
                                        }
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(openCatalogLabel) },
                                    onClick = {
                                        openCatalogBySerial(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(manageGameSettingsLabel) },
                                    onClick = {
                                        onOpenGameManager(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(patchesLabel) },
                                    onClick = {
                                        onOpenPatches(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Build,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(playTimeLabel) },
                                    onClick = {
                                        onOpenPlayTime(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.QueryStats,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(achievementsLabel) },
                                    onClick = {
                                        onOpenAchievements(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.EmojiEvents,
                                            contentDescription = null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(manageSaveDataLabel) },
                                    onClick = {
                                        onOpenSaveManager(game.titleId)
                                        menuExpanded = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Save,
                                            contentDescription = null
                                        )
                                    }
                                )
                                if (!game.isCustomFolderGame) {
                                    DropdownMenuItem(
                                        text = { Text(deleteGameLabel) },
                                        onClick = {
                                            deleteGameId = game.titleId
                                            menuExpanded = false
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = null
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                    repeat(gridColumns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        }
        }
    }

    if (deleteGameId != null) {
        DestructiveConfirmDialog(
            title = deleteGameConfirmTitle,
            message = deleteGameConfirmBody,
            confirmLabel = deleteGameLabel,
            onConfirm = {
                val targetGameId = deleteGameId
                if (targetGameId != null) {
                    viewModel.deleteInstalledGame(targetGameId) { deleted ->
                        if (!deleted) {
                            Toast.makeText(context, deleteGameFailedMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                deleteGameId = null
            },
            onDismissRequest = { deleteGameId = null },
            icon = Icons.Rounded.Delete
        )
    }

    if (uiState.showCoreResetDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissCoreResetPrompt,
            title = { Text(stringResource(R.string.core_update_reset_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.core_update_reset_body))
                    Text(
                        text = stringResource(R.string.core_update_reset_kept),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        shape = neonButtonShape(),
                        onClick = viewModel::resetGeneratedCoreState
                    ) {
                        Text(stringResource(R.string.core_update_reset_action))
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = viewModel::dismissCoreResetPrompt
                    ) {
                        Text(stringResource(R.string.core_update_reset_keep))
                    }
                }
            }
        )
    }
}

@Composable
private fun LibraryGameArtwork(
    localPath: String?,
    coverUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    artworkAspectRatio: Float = COVER_ART_ASPECT_RATIO,
    shape: Shape = neonShape(18.dp),
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    decodeEdgePx: Int = 640,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = border,
    ) {
        val imageModifier = Modifier
            .fillMaxWidth()
            .aspectRatio(artworkAspectRatio)
        if (!coverUrl.isNullOrBlank()) {
            UrlImage(
                imageUrl = coverUrl,
                contentDescription = title,
                fallbackLabel = title,
                fallbackPath = localPath,
                modifier = imageModifier,
                decodeEdgePx = decodeEdgePx,
            )
        } else {
            LocalImage(
                path = localPath,
                contentDescription = title,
                fallbackLabel = title,
                modifier = imageModifier
            )
        }
    }
}



