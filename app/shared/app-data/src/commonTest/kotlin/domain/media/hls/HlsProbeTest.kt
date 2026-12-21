/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.app.domain.media.hls

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HlsProbeTest {
    @Test
    fun `stops reading when the first video timestamp is complete`() = runTest {
        val bytes = ByteArray(3 * TsPacketReader.PACKET_SIZE)
        repeat(3) { bytes[it * TsPacketReader.PACKET_SIZE] = 0x47 }
        byteArrayOf(
            0x47, 0x40, 0, 0x10, 0, 0, 1, 0xe0.toByte(), 0, 0,
            0x80.toByte(), 0x80.toByte(), 5, 0x21, 0, 1, 0, 3,
        ).copyInto(bytes)
        assertEquals(1L, cachedProbePts(bytes))
        val pts = readProbePts { buffer, offset, _ ->
            check(offset < bytes.size)
            bytes.copyInto(buffer, offset, offset, offset + 188)
            188
        }
        assertEquals(1L, pts)
    }

    @Test
    fun `truncated and undecodable responses terminate within the probe budget`() = runTest {
        assertNull(readProbePts { _, _, _ -> -1 })
        var count = 0
        assertNull(readProbePts { _, _, size -> minOf(17, size).also { count += it } })
        assertEquals(PTS_PROBE_BYTES, count)
    }

    @Test
    fun `alignment starts both lookups before awaiting the first`() = runTest {
        val group = CompletableDeferred<Long?>()
        val seen = mutableListOf<String>()
        val shift = async(start = CoroutineStart.UNDISPATCHED) {
            probeSpliceShift(1000, "b", "a") { uri ->
                seen += uri
                if (uri == "b") group else CompletableDeferred(9000L)
            }
        }
        assertEquals(listOf("b", "a"), seen)
        group.complete(18000L)
        assertEquals(81000L, shift.await())
        val missing = CompletableDeferred<Long?>().apply { complete(null) }
        assertNull(probeSpliceShift(1000, "b", "a") { missing })
    }

    @Test
    fun `clearing a prefetch range immediately releases oversized pins`() = runTest {
        val cache = SegmentCache(4L)
        cache.pin(listOf("a", "b"))
        cache.getOrDownload("a") { ByteArray(4) }
        val last = cache.getOrDownload("b") { ByteArray(4) }
        cache.pin(emptyList())
        assertNull(cache.getCompleted("a"))
        assertSame(last, cache.getCompleted("b"))
    }

    @Test
    fun `a cancelled viewer never falls through to a second download`() = runTest {
        val cache = SegmentCache(16L)
        val owner = launch(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrDownload("a") { awaitCancellation() }
        }
        var returned = false
        val viewer = launch(start = CoroutineStart.UNDISPATCHED) {
            cache.awaitInFlight("a")
            returned = true
        }
        viewer.cancelAndJoin()
        assertFalse(returned)
        assertTrue(owner.isActive)
        val remaining = async(start = CoroutineStart.UNDISPATCHED) { cache.awaitInFlight("a") }
        owner.cancelAndJoin()
        assertNull(remaining.await())
    }
}
