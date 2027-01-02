// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.playtime

import kotlinx.coroutines.flow.collectLatest
import com.sbro.emucorec.ui.common.SwipedPages
import com.sbro.emucorec.ui.common.SwipedPageList
import com.sbro.emucorec.ui.common.ProvideGamepadShoulderActions
import com.sbro.emucorec.ui.common.PagedTabsState
import com.sbro.emucorec.ui.common.CollapsingHeaderState
import com.sbro.emucorec.ui.common.CollapsingHeaderLayout
import com.sbro.emucorec.core.LocalTvUiEnvironment
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.sbro.emucorec.tv.TvPageStart
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.ui.common.tvFocusGroup
import com.sbro.emucorec.ui.common.FadingLazyRow
import com.sbro.emucorec.ui.common.EmptyStateCard
import com.sbro.emucorec.ui.common.appFilterChipColors
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.sbro.emucorec.ui.settings.animateScrollToCenterItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import com.sbro.emucorec.ui.theme.style.FilterChip
import androidx.compose.material3.Icon
import com.sbro.emucorec.ui.theme.style.IconButton
import androidx.compose.material3.MaterialTheme
import com.sbro.emucorec.ui.theme.style.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sbro.emucorec.R
import com.sbro.emucorec.core.PlayTimeSession
import com.sbro.emucorec.data.PlayTimeSource
import com.sbro.emucorec.ui.common.LocalImage
import com.sbro.emucorec.ui.common.UrlImage
import com.sbro.emucorec.ui.common.ScreenTopBar
import com.sbro.emucorec.ui.common.EmuCoreLoadingAnimation
import com.sbro.emucorec.ui.common.COVER_ART_ASPECT_RATIO
import com.sbro.emucorec.ui.common.rememberDelayedLoading
import com.sbro.emucorec.ui.theme.CardContentPadding
import com.sbro.emucorec.ui.theme.ScreenContentBottomPadding
import com.sbro.emucorec.ui.theme.ScreenHorizontalPadding
import java.text.DateFormat
import java.util.Date
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.neon.neonShapeCorners
import com.sbro.emucorec.ui.theme.neon.neonPillShape
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.common.FadingLazyColumn

@Composable
fun PlayTimeScreen(
    focusTitleId: String? = null,
    onMenuClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    viewModel: PlayTimeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(focusTitleId) {
        if (!focusTitleId.isNullOrBlank()) viewModel.refresh(viewModel.uiState.value.selectedTitleId ?: focusTitleId)
    }
    DisposableEffect(lifecycleOwner, focusTitleId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh(viewModel.uiState.value.selectedTitleId ?: focusTitleId)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PlayTimeContent(
        uiState = uiState,
        focusTitleId = focusTitleId,
        onMenuClick = onMenuClick,
        onBackClick = onBackClick,
        onRefresh = { viewModel.refresh(uiState.selectedTitleId ?: focusTitleId) },
        onSelect = viewModel::selectGame
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayTimeContent(
    uiState: PlayTimeUiState,
    focusTitleId: String?,
    onMenuClick: (() -> Unit)?,
    onBackClick: (() -> Unit)?,
    onRefresh: () -> Unit,
    onSelect: (String?) -> Unit
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .navigationBarsPadding()
    val topBar = @Composable {
        PlayTimeTopBar(
            source = uiState.source.takeIf { uiState.hasLoadedOnce },
            onMenuClick = onMenuClick,
            onBackClick = onBackClick,
            onRefreshClick = onRefresh,
            modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
        )
    }
    if (uiState.hasLoadedOnce && uiState.gameStats.isNotEmpty() && !LocalTvUiEnvironment.current.enabled) {
        PlayTimePages(uiState, focusTitleId, topInset, onSelect, topBar, modifier)
        return
    }
    val showLoading = rememberDelayedLoading(uiState.isLoading && !uiState.hasLoadedOnce)
    // A TV starts at the game the page was opened for.
    val selectorState = rememberLazyListState()
    val selectedFocus = remember { FocusRequester() }
    val selectedKey = uiState.gameStats.firstOrNull { it.titleId.equals(uiState.selectedTitleId, ignoreCase = true) }?.titleId
    val selectedShown by remember(selectedKey) {
        derivedStateOf { selectedKey == null || selectorState.layoutInfo.visibleItemsInfo.any { it.key == selectedKey } }
    }
    TvPageStart(loading = uiState.isLoading || !selectedShown) { selectedFocus.requestFocus() }
    FadingLazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = topInset, bottom = ScreenContentBottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { topBar() }

        if (showLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 360.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmuCoreLoadingAnimation()
                }
            }
        } else if (uiState.hasLoadedOnce) {
            item {
                GameSelector(
                    games = uiState.gameStats,
                    selectedTitleId = uiState.selectedTitleId,
                    showAllGames = focusTitleId == null,
                    onSelect = onSelect,
                    listState = selectorState,
                    selectedFocus = selectedFocus
                )
            }
            playTimeItems(uiState)
        }
    }
}

/** All the games together and every game are pages side by side, swiped as the tabs of the settings are. */
@Composable
private fun PlayTimePages(
    uiState: PlayTimeUiState,
    focusTitleId: String?,
    topInset: Dp,
    onSelect: (String?) -> Unit,
    topBar: @Composable () -> Unit,
    modifier: Modifier
) {
    // Opened for one game, there is no page of all of them, unless that game is not here.
    val showAllGames = rememberSaveable(focusTitleId) { focusTitleId == null || uiState.selectedGame == null }
    val keys = remember(uiState.gameStats, showAllGames) {
        (if (showAllGames) listOf(ALL_GAMES) else emptyList()) + uiState.gameStats.map { it.titleId }
    }
    val pages = rememberSaveable(saver = playTimePagesSaver(keys)) { PlayTimePagesState(keys, uiState.selectedGame?.titleId ?: ALL_GAMES) }
    val tabs = pages.tabs
    val scope = rememberCoroutineScope()
    val chosenCard = remember { FocusRequester() }
    LaunchedEffect(keys) { tabs.update(keys) }
    // Read anew, the screen may come back with another choice than the page that is open.
    LaunchedEffect(tabs.settled, uiState.selectedTitleId) {
        val open = tabs.settled.takeUnless { it == ALL_GAMES }
        if (open != uiState.selectedTitleId) onSelect(open)
    }
    LaunchedEffect(pages) {
        var open = tabs.settled
        snapshotFlow { tabs.settled }.collectLatest { key ->
            if (key == open) return@collectLatest
            open = key
            tabs.rewindOthers(key)
            // The new page is at its top, and above it is the row that says which game it is.
            pages.bar.comeBack()
        }
    }
    fun step(by: Int) {
        val all = tabs.tabs
        val at = all.indexOf(tabs.aimedAt).coerceAtLeast(0)
        // From inside a page the focus goes up first, to the row of games.
        runCatching { chosenCard.requestFocus() }
        tabs.goTo(all[(at + by + all.size) % all.size], scope)
    }
    ProvideGamepadShoulderActions(everywhere = true, onPrevious = { step(-1) }, onNext = { step(1) })
    CollapsingHeaderLayout(
        state = pages.bar,
        list = { tabs.list(tabs.current) },
        modifier = modifier,
        bar = {
            Column(
                modifier = Modifier.padding(top = topInset, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                topBar()
                GameSelector(
                    games = uiState.gameStats,
                    selectedTitleId = tabs.current.takeUnless { it == ALL_GAMES },
                    showAllGames = showAllGames,
                    onSelect = { tabs.goTo(it ?: ALL_GAMES, scope) },
                    listState = rememberLazyListState(),
                    selectedFocus = chosenCard
                )
            }
        },
        strip = {},
        pages = {
            SwipedPages(tabs) { key, pageModifier ->
                val state = remember(uiState, key) { uiState.copy(selectedTitleId = key.takeUnless { it == ALL_GAMES }) }
                // A game that is gone after a refresh: its page is taken away in the next moment.
                if (key == ALL_GAMES || state.selectedGame != null) {
                    SwipedPageList(
                        list = tabs.list(key),
                        modifier = pageModifier,
                        contentPadding = PaddingValues(bottom = ScreenContentBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) { playTimeItems(state) }
                }
            }
        }
    )
}

/** The page of all the games; a game's id is never empty. */
private const val ALL_GAMES = ""

/** The page that is open, where it stands and how much of the bar is away; outlives a turn of the screen. */
@Stable
internal class PlayTimePagesState(keys: List<String>, open: String, scroll: IntArray? = null, barGone: Float = 0f) {
    val tabs = PagedTabsState(keys, open.takeIf { it in keys } ?: keys.first(), scroll)
    val bar = CollapsingHeaderState(barGone)
}

private fun playTimePagesSaver(keys: List<String>) = Saver<PlayTimePagesState, ArrayList<Any>>(
    save = { state ->
        val open = state.tabs.aimedAt
        val list = state.tabs.list(open)
        arrayListOf(open, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, state.bar.gone)
    },
    restore = { saved ->
        val open = saved[0] as String
        if (open in keys) PlayTimePagesState(keys, open, intArrayOf(saved[1] as Int, saved[2] as Int), saved[3] as Float) else null
    }
)

/** What is under the row of games: the whole of [state], or its chosen game. */
private fun LazyListScope.playTimeItems(state: PlayTimeUiState) {
    item {
        SummaryGrid(
            uiState = state,
            modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
        )
    }

    if (state.source == PlayTimeSource.DeviceFallback) {
        item {
            NoticeRow(
                icon = Icons.Rounded.CloudOff,
                text = stringResource(R.string.play_time_source_fallback),
                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
            )
        }
    }

    if (!state.hasPlayTime) {
        item {
            EmptyPlayTimeState(
                body = stringResource(
                    if (state.selectedTitleId == null) {
                        R.string.play_time_no_sessions_body
                    } else {
                        R.string.play_time_no_game_sessions_body
                    }
                ),
                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
            )
        }
    } else {
        if (state.selectedTitleId == null) {
            item {
                PlayTimeSection(
                    title = stringResource(R.string.play_time_daily_chart),
                    modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
                ) {
                    DayChart(days = state.dayStats)
                }
            }
            item {
                PlayTimeSection(
                    title = stringResource(R.string.play_time_games_chart),
                    modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
                ) {
                    GameTotalsChart(games = state.gameStats.filter { it.totalMs > 0L }.take(6))
                }
            }
        }
        item {
            PlayTimeSection(
                title = stringResource(R.string.play_time_recent_sessions),
                // Only a device-only log needs the hint; profile sessions cover every device.
                note = if (state.source == PlayTimeSource.Profile && !state.hasProfileSessions) {
                    stringResource(R.string.play_time_device_sessions_note)
                } else {
                    null
                },
                modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
            ) {
                if (state.visibleSessions.isEmpty()) {
                    NoticeRow(
                        icon = Icons.Rounded.PhoneAndroid,
                        text = stringResource(R.string.play_time_no_device_sessions)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.visibleSessions.take(18).forEach { session ->
                            SessionRow(session = session)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayTimeTopBar(
    source: PlayTimeSource?,
    onMenuClick: (() -> Unit)?,
    onBackClick: (() -> Unit)?,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subtitle = when (source) {
        PlayTimeSource.Profile -> stringResource(R.string.play_time_source_profile)
        PlayTimeSource.Device, PlayTimeSource.DeviceFallback -> stringResource(R.string.play_time_source_device)
        null -> null
    }
    ScreenTopBar(
        title = stringResource(R.string.play_time_title),
        subtitle = subtitle,
        onBackClick = onBackClick,
        onMenuClick = onMenuClick,
        modifier = modifier,
        actions = {
            IconButton(onClick = onRefreshClick) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.library_refresh),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun GameSelector(
    games: List<PlayTimeGameStats>,
    selectedTitleId: String?,
    showAllGames: Boolean,
    onSelect: (String?) -> Unit,
    listState: LazyListState,
    selectedFocus: FocusRequester
) {
    var focused by remember { mutableStateOf(false) }
    fun Modifier.chosen(chosen: Boolean) = if (chosen) tvChosen(true).focusRequester(selectedFocus) else this
    LaunchedEffect(selectedTitleId, games) {
        val selectedIndex = if (selectedTitleId == null) {
            if (showAllGames) 0 else -1
        } else {
            val gameIndex = games.indexOfFirst { it.titleId.equals(selectedTitleId, ignoreCase = true) }
            if (gameIndex >= 0) if (showAllGames) gameIndex + 1 else gameIndex else -1
        }
        if (selectedIndex >= 0) {
            listState.animateScrollToCenterItem(selectedIndex)
        }
        // With keys the frame goes along with the choice.
        if (focused) runCatching { selectedFocus.requestFocus() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.play_time_filter_game),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = ScreenHorizontalPadding)
        )
        FadingLazyRow(
            modifier = Modifier.onFocusChanged { focused = it.hasFocus }.tvFocusGroup(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = ScreenHorizontalPadding)
        ) {
            if (showAllGames) {
                item {
                    FilterChip(modifier = Modifier.tvChosen(selectedTitleId == null).chosen(selectedTitleId == null), shape = neonChipShape(),
                        selected = selectedTitleId == null,
                        onClick = { onSelect(null) },
                        colors = appFilterChipColors(),
                        label = { Text(stringResource(R.string.play_time_all_games), maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(Icons.Rounded.QueryStats, contentDescription = null)
                        }
                    )
                }
            }
            items(games, key = { it.titleId }) { game ->
                GameSelectorCard(
                    game = game,
                    selected = game.titleId.equals(selectedTitleId, ignoreCase = true),
                    onClick = { onSelect(game.titleId) },
                    modifier = Modifier.chosen(game.titleId.equals(selectedTitleId, ignoreCase = true))
                )
            }
        }
    }
}

@Composable
private fun GameSelectorCard(
    game: PlayTimeGameStats,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = neonShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.width(46.dp),
                shape = neonShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                val artworkModifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ART_ASPECT_RATIO)
                if (!game.coverUrl.isNullOrBlank()) {
                UrlImage(
                    imageUrl = game.coverUrl,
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
            Column(modifier = Modifier.widthIn(min = 120.dp, max = 160.dp)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatDuration(game.totalMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SummaryGrid(
    uiState: PlayTimeUiState,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SummaryTile(
            label = stringResource(R.string.play_time_total_time),
            value = formatDuration(uiState.totalMs),
            modifier = Modifier.weight(1f)
        )
        SummaryTile(
            label = stringResource(R.string.play_time_sessions),
            value = uiState.sessionCount.toString(),
            modifier = Modifier.weight(1f)
        )
        SummaryTile(
            label = stringResource(R.string.play_time_games_played),
            value = uiState.gamesPlayedCount.toString(),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 92.dp),
        shape = neonShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlayTimeSection(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = neonShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f))
        ) {
            Column(
                modifier = Modifier.padding(CardContentPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun DayChart(days: List<PlayTimeDayStats>) {
    val maxValue = days.maxOfOrNull { it.totalMs }?.coerceAtLeast(1L) ?: 1L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEachIndexed { index, day ->
            val fraction = (day.totalMs.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .fillMaxHeight(if (day.totalMs > 0L) fraction.coerceAtLeast(0.06f) else 0.02f)
                            .clip(neonShapeCorners(topStart = 7.dp, topEnd = 7.dp))
                            .background(
                                if (day.totalMs > 0L) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                    )
                }
                // Every other label keeps 14 dates readable on a phone; today always shows, and the date
                // next to it is left out so the wider "today" label never runs into it. The last label grows
                // leftwards instead of being cut off at the card's edge.
                val showLabel = index == days.lastIndex || ((days.lastIndex - index) % 2 == 0 && index < days.lastIndex - 2)
                Text(
                    text = if (showLabel) day.label.displayText() else "",
                    modifier = if (index == days.lastIndex) {
                        Modifier.wrapContentWidth(Alignment.End, unbounded = true)
                    } else {
                        Modifier
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible
                )
            }
        }
    }
}

@Composable
private fun GameTotalsChart(games: List<PlayTimeGameStats>) {
    if (games.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.QueryStats,
            title = stringResource(R.string.play_time_no_sessions_title),
            body = stringResource(R.string.play_time_no_sessions_body),
        )
        return
    }
    val maxValue = games.maxOf { it.totalMs }.coerceAtLeast(1L)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        games.forEach { game ->
            val fraction = (game.totalMs.toFloat() / maxValue.toFloat()).coerceIn(0.04f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatDuration(game.totalMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(neonPillShape())
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(neonPillShape())
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionRow(session: PlayTimeSession) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { configuration.locales.get(0) }
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = neonShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = dateFormat.format(Date(session.startedAt)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatDuration(session.effectiveDurationMs()),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun NoticeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyPlayTimeState(
    body: String = stringResource(R.string.play_time_no_sessions_body),
    modifier: Modifier = Modifier
) {
    EmptyStateCard(
        icon = Icons.Rounded.QueryStats,
        title = stringResource(R.string.play_time_no_sessions_title),
        body = body,
        modifier = modifier,
    )
}

private fun formatDuration(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes.toString().padStart(2, '0')}m"
        minutes > 0L -> "${minutes}m"
        durationMs > 0L -> "<1m"
        else -> "0m"
    }
}

@Composable
private fun PlayTimeDayLabel.displayText(): String {
    return when (this) {
        PlayTimeDayLabel.Today -> stringResource(R.string.play_time_today)
        PlayTimeDayLabel.Yesterday -> stringResource(R.string.play_time_yesterday)
        is PlayTimeDayLabel.Date -> text
    }
}
