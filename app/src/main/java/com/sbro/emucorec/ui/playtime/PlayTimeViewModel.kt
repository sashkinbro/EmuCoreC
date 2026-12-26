// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.playtime

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sbro.emucorec.core.PlayTimeRepository
import com.sbro.emucorec.core.PlayTimeSession
import com.sbro.emucorec.data.InstalledGameRepository
import com.sbro.emucorec.data.InstalledPs3Game
import com.sbro.emucorec.data.PlayTimeCloudData
import com.sbro.emucorec.data.PlayTimeSource
import com.sbro.emucorec.data.PlayTimeSyncCacheRepository
import com.sbro.emucorec.data.PlayerActivityDay
import com.sbro.emucorec.data.PlayerGamePlayStat
import com.sbro.emucorec.data.PlayerPlayTimeDelta
import com.sbro.emucorec.data.PlayerProfileRepository
import com.sbro.emucorec.data.mergeSessionLogs
import com.sbro.emucorec.data.playTimeDayKey
import com.sbro.emucorec.data.profilePlayTimeGameKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import kotlin.math.max

data class PlayTimeGameStats(
    val titleId: String,
    val title: String,
    val iconPath: String?,
    val coverUrl: String?,
    val totalMs: Long,
    val sessionCount: Int,
    val lastPlayedAt: Long?
)

data class PlayTimeDayStats(
    val dayStartMs: Long,
    val label: PlayTimeDayLabel,
    val totalMs: Long
)

sealed interface PlayTimeDayLabel {
    data object Today : PlayTimeDayLabel
    data object Yesterday : PlayTimeDayLabel
    data class Date(val text: String) : PlayTimeDayLabel
}

data class PlayTimeUiState(
    val games: List<InstalledPs3Game> = emptyList(),
    val gameStats: List<PlayTimeGameStats> = emptyList(),
    val sessions: List<PlayTimeSession> = emptyList(),
    val dayStats: List<PlayTimeDayStats> = emptyList(),
    val selectedTitleId: String? = null,
    val source: PlayTimeSource = PlayTimeSource.Device,
    /** True when the log includes sessions kept in the profile, not only this device's. */
    val hasProfileSessions: Boolean = false,
    val isLoading: Boolean = true,
    val hasLoadedOnce: Boolean = false
) {
    val selectedGame: PlayTimeGameStats?
        get() = selectedTitleId?.let { titleId -> gameStats.firstOrNull { it.titleId.equals(titleId, ignoreCase = true) } }

    val visibleSessions: List<PlayTimeSession>
        get() = selectedTitleId
            ?.let { titleId -> sessions.filter { it.titleId.equals(titleId, ignoreCase = true) } }
            ?: sessions

    val totalMs: Long
        get() = (selectedGame?.totalMs ?: gameStats.sumOf { it.totalMs }).coerceAtLeast(0L)

    val sessionCount: Int
        get() = selectedGame?.sessionCount
            ?: if (source == PlayTimeSource.Profile) gameStats.sumOf { it.sessionCount } else sessions.size

    /** The selection has play time, from the profile totals or from the session log. */
    val hasPlayTime: Boolean
        get() = totalMs > 0L || visibleSessions.isNotEmpty()

    val gamesPlayedCount: Int
        get() = gameStats.count { it.totalMs > 0L }
}

class PlayTimeViewModel(application: Application) : AndroidViewModel(application) {
    private val playTimeRepository = PlayTimeRepository(application)
    private val gameRepository = InstalledGameRepository()
    private val profileRepository = PlayerProfileRepository(application)
    private val syncCacheRepository = PlayTimeSyncCacheRepository(application)

    private val _uiState = MutableStateFlow(PlayTimeUiState())
    val uiState: StateFlow<PlayTimeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh(focusTitleId: String? = _uiState.value.selectedTitleId) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val (games, deviceSessions) = runCatching {
                gameRepository.loadInstalledGames(context) to playTimeRepository.loadSessions()
            }.getOrElse { error ->
                Log.e("PlayTimeViewModel", "Play time data load failed", error)
                emptyList<InstalledPs3Game>() to emptyList<PlayTimeSession>()
            }
            // Signed in: totals and the day chart come from the profile plus play time not uploaded
            // yet; the session log adds the profile's sessions from other devices.
            val cloud = if (profileRepository.hasSignedInUser()) loadCloud() else null
            val sessions = mergeSessionLogs(deviceSessions, cloud?.sessions.orEmpty())
            val cloudGames = cloud?.games
            val source = when {
                cloud == null -> PlayTimeSource.Device
                cloudGames == null -> PlayTimeSource.DeviceFallback
                else -> PlayTimeSource.Profile
            }
            val gameStats = if (cloudGames != null) {
                buildCloudGameStats(games, cloudGames, cloud.unflushed.orEmpty())
            } else {
                buildGameStats(games, sessions)
            }
            val activity = cloud?.activity
            val dayStats = if (cloudGames != null && activity != null) {
                buildCloudDayStats(activity, cloud.unflushed.orEmpty())
            } else {
                buildDayStats(sessions)
            }
            val selected = focusTitleId
                ?.takeIf { id ->
                    sessions.any { it.titleId.equals(id, ignoreCase = true) } ||
                        gameStats.any { it.titleId.equals(id, ignoreCase = true) }
                }
            _uiState.value = PlayTimeUiState(
                games = games,
                gameStats = gameStats,
                sessions = sessions,
                dayStats = dayStats,
                selectedTitleId = selected,
                source = source,
                hasProfileSessions = cloud?.sessions?.isNotEmpty() == true,
                isLoading = false,
                hasLoadedOnce = true
            )
        }
    }

    fun selectGame(titleId: String?) {
        _uiState.value = _uiState.value.copy(selectedTitleId = titleId)
    }

    private fun buildGameStats(
        games: List<InstalledPs3Game>,
        sessions: List<PlayTimeSession>
    ): List<PlayTimeGameStats> {
        val installedByTitleId = games.associateBy { it.titleId.lowercase() }
        val titleIds = (games.map { it.titleId } + sessions.map { it.titleId })
            .distinctBy { it.lowercase() }
        return titleIds.map { titleId ->
            val installed = installedByTitleId[titleId.lowercase()]
            val gameSessions = sessions.filter { it.titleId.equals(titleId, ignoreCase = true) }
            PlayTimeGameStats(
                titleId = installed?.titleId ?: titleId,
                title = installed?.title ?: gameSessions.firstOrNull()?.title ?: titleId,
                iconPath = installed?.iconPath,
                coverUrl = installed?.catalogCoverUrl,
                totalMs = gameSessions.sumOf { it.effectiveDurationMs() },
                sessionCount = gameSessions.size,
                lastPlayedAt = gameSessions.maxOfOrNull { it.endedAt ?: it.startedAt }
            )
        }.sortedWith(
            compareByDescending<PlayTimeGameStats> { it.totalMs }
                .thenBy { it.title.lowercase() }
        )
    }

    /**
     * Reads what the signed-in profile has. A part that cannot be read (offline, timeout) is null, and
     * the screen falls back to this device's log for it.
     */
    private suspend fun loadCloud(): PlayTimeCloudData {
        val uid = runCatching { profileRepository.observeAuthState().first()?.uid }.getOrNull()
        var profileSessions = emptyList<PlayTimeSession>()
        val cloudGames = uid?.let {
            readOrNull("profile") {
                // A profile document that does not exist yet simply has no games.
                withTimeoutOrNull(CLOUD_TIMEOUT_MS) {
                    val profile = profileRepository.observeProfile(it).first()
                    profileSessions = profile?.recentSessions.orEmpty()
                    profile?.games ?: emptyList()
                }
            }
        }
        val activity = if (cloudGames != null) {
            readOrNull("activity") {
                withTimeoutOrNull(CLOUD_TIMEOUT_MS) { profileRepository.loadPlayerActivity(CHART_DAYS.toLong()) }
            }
        } else {
            null
        }
        val unflushed = runCatching { syncCacheRepository.snapshotPending() }.getOrDefault(emptyList())
        return PlayTimeCloudData(cloudGames, activity, unflushed, profileSessions)
    }

    private suspend fun <T> readOrNull(what: String, block: suspend () -> T?): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("PlayTimeViewModel", "Play time $what read failed", error)
        null
    }

    /**
     * Profile per-game totals plus the play time still waiting in the sync cache; the sync cache holds
     * only time the profile has not counted yet, so every millisecond is counted once. Installed games
     * without play time stay listed so they can be picked.
     */
    private fun buildCloudGameStats(
        games: List<InstalledPs3Game>,
        cloudGames: List<PlayerGamePlayStat>,
        unflushed: List<PlayerPlayTimeDelta>
    ): List<PlayTimeGameStats> {
        val installedByKey = games.associateBy { profilePlayTimeGameKey(it.titleId) }
        val merged = LinkedHashMap<String, PlayTimeGameStats>()
        cloudGames.forEach { game ->
            val installed = installedByKey[game.gameKey]
            merged[game.gameKey] = PlayTimeGameStats(
                titleId = installed?.titleId ?: game.serial?.takeIf { it.isNotBlank() } ?: game.gameKey,
                title = installed?.title ?: game.title,
                iconPath = installed?.iconPath,
                coverUrl = installed?.catalogCoverUrl ?: game.coverArtPath,
                totalMs = game.totalPlayTimeMs.coerceAtLeast(0L),
                sessionCount = game.sessions.coerceAtLeast(0),
                lastPlayedAt = game.lastPlayedAtMs
            )
        }
        unflushed.filter { it.titleId.isNotBlank() && it.durationMs > 0L }.forEach { entry ->
            val key = profilePlayTimeGameKey(entry.titleId)
            val installed = installedByKey[key]
            val existing = merged[key]
            merged[key] = existing?.copy(
                totalMs = existing.totalMs + entry.durationMs,
                sessionCount = existing.sessionCount + entry.sessionCount.toInt(),
                lastPlayedAt = maxOf(existing.lastPlayedAt ?: 0L, entry.lastPlayedAtMs).takeIf { it > 0L }
            ) ?: PlayTimeGameStats(
                titleId = installed?.titleId ?: entry.titleId,
                title = installed?.title ?: entry.title.ifBlank { entry.titleId },
                iconPath = installed?.iconPath,
                coverUrl = installed?.catalogCoverUrl ?: entry.coverArtPath,
                totalMs = entry.durationMs,
                sessionCount = entry.sessionCount.toInt(),
                lastPlayedAt = entry.lastPlayedAtMs.takeIf { it > 0L }
            )
        }
        games.forEach { game ->
            val key = profilePlayTimeGameKey(game.titleId)
            if (key !in merged) {
                merged[key] = PlayTimeGameStats(
                    titleId = game.titleId,
                    title = game.title,
                    iconPath = game.iconPath,
                    coverUrl = game.catalogCoverUrl,
                    totalMs = 0L,
                    sessionCount = 0,
                    lastPlayedAt = null
                )
            }
        }
        return merged.values.sortedWith(
            compareByDescending<PlayTimeGameStats> { it.totalMs }
                .thenBy { it.title.lowercase() }
        )
    }

    /**
     * Profile activity per day plus the play time waiting in the sync cache, which the profile will
     * book on the day of its last play, exactly as recordPlayTimeBatch does.
     */
    private fun buildCloudDayStats(
        activity: List<PlayerActivityDay>,
        unflushed: List<PlayerPlayTimeDelta>
    ): List<PlayTimeDayStats> {
        val byKey = HashMap<String, Long>()
        activity.forEach { day -> byKey[day.day] = (byKey[day.day] ?: 0L) + day.playTimeMs.coerceAtLeast(0L) }
        unflushed.filter { it.titleId.isNotBlank() && it.durationMs > 0L }.forEach { entry ->
            val key = playTimeDayKey(entry.lastPlayedAtMs)
            byKey[key] = (byKey[key] ?: 0L) + entry.durationMs
        }
        return chartDays().map { (dayStart, label) ->
            PlayTimeDayStats(dayStartMs = dayStart, label = label, totalMs = byKey[playTimeDayKey(dayStart)] ?: 0L)
        }
    }

    /** The day starts of the chart, oldest first, with their labels. */
    private fun chartDays(): List<Pair<Long, PlayTimeDayLabel>> {
        val now = System.currentTimeMillis()
        val firstDay = startOfDay(now) - (CHART_DAYS - 1L) * DAY_MS
        return (0 until CHART_DAYS).map { offset ->
            val dayStart = startOfDay(firstDay + offset * DAY_MS + DAY_MS / 2)
            dayStart to dayLabel(dayStart, now)
        }
    }

    private fun buildDayStats(sessions: List<PlayTimeSession>): List<PlayTimeDayStats> {
        val now = System.currentTimeMillis()
        val today = startOfDay(now)
        val firstDay = today - 13L * DAY_MS
        val totals = mutableMapOf<Long, Long>()

        sessions.forEach { session ->
            val sessionEnd = session.endedAt ?: max(session.startedAt, now)
            var cursor = max(session.startedAt, firstDay)
            while (cursor < sessionEnd) {
                val dayStart = startOfDay(cursor)
                val dayEnd = dayStart + DAY_MS
                val sliceEnd = minOf(sessionEnd, dayEnd)
                if (dayStart >= firstDay) {
                    totals[dayStart] = (totals[dayStart] ?: 0L) + max(0L, sliceEnd - cursor)
                }
                cursor = sliceEnd
            }
        }

        return (0..13).map { offset ->
            val dayStart = firstDay + offset * DAY_MS
            PlayTimeDayStats(
                dayStartMs = dayStart,
                label = dayLabel(dayStart, now),
                totalMs = totals[dayStart] ?: 0L
            )
        }
    }

    private fun startOfDay(timeMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun dayLabel(dayStartMs: Long, now: Long): PlayTimeDayLabel {
        val calendar = Calendar.getInstance().apply { timeInMillis = dayStartMs }
        val today = startOfDay(now)
        return when (dayStartMs) {
            today -> PlayTimeDayLabel.Today
            today - DAY_MS -> PlayTimeDayLabel.Yesterday
            else -> PlayTimeDayLabel.Date("${calendar.get(Calendar.DAY_OF_MONTH)}/${calendar.get(Calendar.MONTH) + 1}")
        }
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1_000L
        const val CHART_DAYS = 14
        const val CLOUD_TIMEOUT_MS = 6_000L
    }
}

