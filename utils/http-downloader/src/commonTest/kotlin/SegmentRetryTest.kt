/*
 * Copyright (C) 2026 OpenAni and contributors.
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.utils.httpdownloader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SegmentRetryTest {
    @Test
    fun `transient failures have a finite backoff`() {
        val options = DownloadOptions()
        for (status in listOf(null, 408, 425, 429, 500, 502, 503, 504, 599)) {
            val waits = (1..options.maxRetriesPerSegment).map {
                segmentRetryDelayMillis(it, options.maxRetriesPerSegment, options.baseRetryDelayMillis, status)
            }
            assertEquals(listOf(1000L, 2000L, 4000L, 8000L, null), waits)
        }
        assertEquals(10L, segmentRetryDelayMillis(1, 2, 10, null))
        assertNull(segmentRetryDelayMillis(2, 2, 10, null))
        assertEquals(30_000L, segmentRetryDelayMillis(85, 100, 1000, null))
    }

    @Test
    fun `permanent failures end the attempt immediately`() {
        for (status in listOf(301, 400, 401, 403, 404, 410, 416, 451, 501, 505)) {
            assertNull(segmentRetryDelayMillis(1, 5, 1000, status))
        }
    }

    @Test
    fun `retry after is a lower bound and excessive delays stop the task`() {
        fun wait(header: String, now: Long = 0L) = segmentRetryDelayMillis(2, 5, 1000, 429, header, now)
        assertEquals(2000L, wait("1"))
        assertEquals(7000L, wait(" 7 "))
        assertEquals(30_000L, wait("30"))
        assertNull(wait("31"))
        assertNull(wait("999999999999999999999999999"))
        assertEquals(2000L, wait("invalid"))
        val date = "Sun, 06 Nov 1994 08:49:37 GMT"
        assertEquals(7000L, wait(date, 784111770000L))
        assertEquals(2000L, wait(date, 784111800000L))
        assertNull(wait(date, 784111700000L))
    }
}
