// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data

import com.sbro.emucorec.core.PlayTimeSession
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The per-game key of the player profile (`games` map and activity `gameKeys`): the normalized title
 * id. The Play Time screen uses the same key so local sessions line up with the profile totals.
 */
internal fun profilePlayTimeGameKey(titleId: String): String {
    val key = titleId
        .trim()
        .uppercase()
        .replace(Regex("[^A-Z0-9_-]"), "_")
        .takeIf { it.isNotBlank() }
    return key ?: "T_${titleId.sha256Hex().take(32)}"
}

private fun String.sha256Hex(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest(toByteArray()).joinToString("") { "%02x".format(it) }
}

/** The yyyy-MM-dd key of the profile's activity documents, in the device time zone. */
internal fun playTimeDayKey(timeMs: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMs))

/** Where the play-time totals come from. */
enum class PlayTimeSource {
    /** Signed out: the local session log of this device. */
    Device,
    /** Signed in: the player profile plus play time not uploaded yet. */
    Profile,
    /** Signed in, but the profile could not be read: the local log is shown instead. */
    DeviceFallback
}

/** What could be read for a signed-in player; a null part could not be read (offline, timeout). */
data class PlayTimeCloudData(
    val games: List<PlayerGamePlayStat>?,
    val activity: List<PlayerActivityDay>?,
    /** Play time waiting in the sync cache, not inside the profile totals yet. */
    val unflushed: List<PlayerPlayTimeDelta>,
    /** Finished sessions kept in the profile, from every device the account played on. */
    val sessions: List<PlayTimeSession> = emptyList()
)

/** This device's log plus the profile's sessions, newest first; the same session is listed once. */
internal fun mergeSessionLogs(device: List<PlayTimeSession>, profile: List<PlayTimeSession>): List<PlayTimeSession> {
    val known = device.mapTo(HashSet()) { it.id }
    return (device + profile.filter { it.id !in known }).sortedByDescending { it.startedAt }
}
