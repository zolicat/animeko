/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.media.selector

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebResolutionRaceTest {
    @Test
    fun `failed primary releases both backups before the head start expires`() = runTest {
        val started = mutableMapOf<Int, Long>()
        val winner = resolveFirst(listOf(1, 2, 3)) {
            started[it] = currentTime
            when (it) {
                1 -> { delay(5); error("missing matcher") }
                2 -> awaitCancellation()
                else -> { delay(10); "stream" }
            }
        }
        assertEquals(mapOf(1 to 0L, 2 to 5L, 3 to 5L), started)
        assertEquals(3, winner.first)
        assertEquals(15L, currentTime)
    }

    @Test
    fun `slow primary keeps the head start`() = runTest {
        val started = mutableMapOf<Int, Long>()
        val winner = resolveFirst(listOf(1, 2, 3)) {
            started[it] = currentTime
            if (it == 2) { delay(10); "stream" } else awaitCancellation()
        }
        assertEquals(mapOf(1 to 0L, 2 to 200L, 3 to 200L), started)
        assertEquals(2, winner.first)
        assertEquals(210L, currentTime)
    }

    @Test
    fun `episode switch during head start does not open backups`() = runTest {
        val calls = mutableListOf<Int>()
        val job = launch {
            resolveFirst(listOf(1, 2, 3)) { calls.add(it); awaitCancellation() }
        }
        runCurrent()
        job.cancelAndJoin()
        assertEquals(listOf(1), calls)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `fast preferred route needs no extra connections`() = runTest {
        val calls = mutableListOf<Int>()
        val winner = resolveFirst(listOf(1, 2, 3)) { calls.add(it); it }
        assertEquals(listOf(1), calls)
        assertEquals(1, winner.second.getOrThrow())
    }

    @Test
    fun `a fast error cannot win and the slow route is cancelled`() = runTest {
        val cancelled = mutableListOf<Int>()
        val winner = resolveFirst(listOf(1, 2, 3)) {
            when (it) {
                1 -> try { awaitCancellation() } finally { cancelled.add(it) }
                2 -> error("bad route")
                else -> { delay(20); "stream" }
            }
        }
        assertEquals(3, winner.first)
        assertEquals("stream", winner.second.getOrThrow())
        assertEquals(listOf(1), cancelled)
    }

    @Test
    fun `all failures preserve the primary failure`() = runTest {
        val winner = resolveFirst(listOf(1, 2, 3)) { error(it.toString()) }
        assertEquals(1, winner.first)
        assertEquals("1", winner.second.exceptionOrNull()?.message)
    }

    @Test
    fun `switching episodes stops all three workers`() = runTest {
        var active = 0
        val job = launch {
            resolveFirst(listOf(1, 2, 3), 0) {
                active++
                try { awaitCancellation() } finally { active-- }
            }
        }
        runCurrent()
        assertEquals(3, active)
        job.cancelAndJoin()
        assertEquals(0, active)
    }

    @Test
    fun `only HTTP media addresses with a host can win`() {
        assertTrue(isStreamAddress("https://video.invalid/live?token=abc"))
        assertFalse(isStreamAddress("javascript:play()"))
        assertFalse(isStreamAddress("https:///video.m3u8"))
        assertFalse(isStreamAddress("https://a@b"))
        assertFalse(isStreamAddress("http://:8080/file"))
        assertFalse(isStreamAddress("http://invalid.test:99999"))
        assertEquals("video.test", streamHost("http://WWW.Video.test.:443#episode"))
        assertEquals("[::1]", streamHost("http://[::1]:8080/video"))
    }
}
