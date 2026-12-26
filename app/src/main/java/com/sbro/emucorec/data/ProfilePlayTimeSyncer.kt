// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data

import android.content.Context
import com.sbro.emucorec.core.PlayTimeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Bridges the local play-time store with the cloud profile: finished sessions are queued
 * persistently and pushed in batches when a player account is signed in.
 */
class ProfilePlayTimeSyncer(private val context: Context) {
    private val appContext = context.applicationContext
    private val cache = PlayTimeSyncCacheRepository(appContext)
    private val profileRepository = PlayerProfileRepository(appContext)
    private val catalogRepository = Ps3CatalogRepository(appContext)

    suspend fun recordSession(titleId: String, title: String, durationMs: Long) {
        if (titleId.isBlank() || durationMs <= 0L) return
        val coverUrl = runCatching {
            catalogRepository.findBySerial(titleId)?.coverUrl
                ?: catalogRepository.findBestMatch(title)?.coverUrl
        }.getOrNull()
        cache.add(
            PlayerPlayTimeDelta(
                titleId = titleId,
                title = title,
                coverArtPath = coverUrl,
                durationMs = durationMs,
                sessionCount = 1L,
                lastPlayedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun syncPending() {
        if (!profileRepository.hasSignedInUser()) return
        val entries = cache.drain()
        if (entries.isEmpty()) return
        runCatching {
            profileRepository.recordPlayTimeBatch(entries)
            cache.setLastCloudSyncAtMs(System.currentTimeMillis())
        }.onFailure {
            cache.restore(entries)
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Fire-and-forget entry point for emulation lifecycle callbacks. */
        fun recordAndSync(context: Context, titleId: String, title: String, durationMs: Long) {
            val applicationContext = context.applicationContext
            scope.launch {
                runCatching {
                    val syncer = ProfilePlayTimeSyncer(applicationContext)
                    syncer.recordSession(titleId, title, durationMs)
                    syncer.syncPending()
                }
            }
        }

        /**
         * Keeps the finished session [sessionId] of the local log in the signed-in profile, so the
         * Play Time log comes back after signing in again or on another device.
         */
        fun recordRecentSessionAsync(context: Context, sessionId: String) {
            val applicationContext = context.applicationContext
            scope.launch {
                runCatching {
                    val profileRepository = PlayerProfileRepository(applicationContext)
                    if (!profileRepository.hasSignedInUser()) return@runCatching
                    val session = PlayTimeRepository(applicationContext).loadSessions()
                        .firstOrNull { it.id == sessionId && it.endedAt != null }
                        ?: return@runCatching
                    profileRepository.recordRecentSession(session)
                }
            }
        }

        fun syncPendingAsync(context: Context) {
            val applicationContext = context.applicationContext
            scope.launch { runCatching { ProfilePlayTimeSyncer(applicationContext).syncPending() } }
        }
    }
}
