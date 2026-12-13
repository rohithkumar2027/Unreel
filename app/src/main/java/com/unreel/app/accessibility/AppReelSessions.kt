/*
 * Copyright (C) 2026 Scrolless
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.unreel.app.accessibility

/**
 * Counts reels / shorts per app session.
 *
 * A session starts when an app is opened and lasts until the app is closed from the Recents screen.
 * Leaving the app (Home, another app, screen off) keeps the session and its count, so coming back
 * from Recents continues counting where it stopped.
 *
 * Android does not tell an accessibility service when a task is removed from Recents, so this uses
 * the app's windows instead: a backgrounded app keeps its window, and returning to it shows that
 * same window again. After the app is swiped away from Recents its window is destroyed, so the next
 * launch shows a window that was never seen before, which starts a new session.
 * (If the system kills the app in the background and it restarts, that also starts a new session.)
 */
internal class AppReelSessions {

    private class Session(val windowIds: MutableSet<Int>) {
        var count = 0
        var inForeground = true
    }

    private val sessions = mutableMapOf<String, Session>()

    /**
     * Records that [packageId] is on screen with [windowIds].
     * Returns true if this started a new session (first open, or reopened after closing from Recents).
     */
    fun onAppVisible(packageId: String, windowIds: Set<Int>): Boolean {
        if (windowIds.isEmpty()) return false
        val session = sessions[packageId]
        val returningWithNewWindow = session != null && !session.inForeground && session.windowIds.none { it in windowIds }
        if (session == null || returningWithNewWindow) {
            sessions[packageId] = Session(windowIds.toMutableSet())
            return true
        }
        // New screens opened inside the app (or a rotation) add windows to the same session.
        session.windowIds += windowIds
        session.inForeground = true
        return false
    }

    /** Records that [packageId] left the screen. Its count is kept until it is closed from Recents. */
    fun onAppHidden(packageId: String) {
        sessions[packageId]?.inForeground = false
    }

    fun isInForeground(packageId: String): Boolean = sessions[packageId]?.inForeground == true

    /** Reels watched in the current session of [packageId]. */
    fun count(packageId: String): Int = sessions[packageId]?.count ?: 0

    /** Adds one watched reel to [packageId]'s session and returns the new count. */
    fun increment(packageId: String): Int {
        val session = sessions.getOrPut(packageId) { Session(mutableSetOf()) }
        session.count++
        return session.count
    }
}
