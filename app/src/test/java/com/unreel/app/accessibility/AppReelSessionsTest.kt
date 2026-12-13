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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReelSessionsTest {
    private val instagram = "com.instagram.android"
    private val youtube = "com.google.android.youtube"

    @Test
    fun `count continues after leaving and returning to the same app window`() {
        val sessions = AppReelSessions()
        assertTrue(sessions.onAppVisible(instagram, setOf(10)))
        sessions.increment(instagram)
        sessions.increment(instagram)

        sessions.onAppHidden(instagram) // Home, other app, or Recents screen
        assertFalse(sessions.onAppVisible(instagram, setOf(10)))

        assertEquals(3, sessions.increment(instagram))
    }

    @Test
    fun `reopening after closing from recents starts a new count`() {
        val sessions = AppReelSessions()
        sessions.onAppVisible(instagram, setOf(10))
        sessions.increment(instagram)

        sessions.onAppHidden(instagram)
        // Swiped away from Recents: the next launch has a brand-new window.
        assertTrue(sessions.onAppVisible(instagram, setOf(42)))

        assertEquals(0, sessions.count(instagram))
    }

    @Test
    fun `new screens inside the open app keep the session`() {
        val sessions = AppReelSessions()
        sessions.onAppVisible(instagram, setOf(10))
        sessions.increment(instagram)

        // A new activity opens while the app stays in front.
        assertFalse(sessions.onAppVisible(instagram, setOf(11)))
        sessions.onAppHidden(instagram)
        // Returning shows that newer screen; it is still the same session.
        assertFalse(sessions.onAppVisible(instagram, setOf(11)))

        assertEquals(1, sessions.count(instagram))
    }

    @Test
    fun `each app keeps its own count`() {
        val sessions = AppReelSessions()
        sessions.onAppVisible(instagram, setOf(10))
        sessions.increment(instagram)
        sessions.onAppHidden(instagram)

        sessions.onAppVisible(youtube, setOf(20))
        sessions.increment(youtube)
        sessions.increment(youtube)

        assertEquals(1, sessions.count(instagram))
        assertEquals(2, sessions.count(youtube))
    }
}
