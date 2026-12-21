/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.exploration.search

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.ui.framework.runAniComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionPagerTest {
    @Test
    fun `blank and superseded inputs never start a pager`() = runTest {
        val requests = mutableListOf<String>()
        val create = { query: String ->
            requests.add(query)
            flowOf("first", "second")
        }
        assertNull(delayedSuggestionPager("  ", create))
        val old = assertNotNull(delayedSuggestionPager("A", create)).launchIn(this)
        advanceTimeBy(299)
        old.cancelAndJoin()
        assertEquals(emptyList(), requests)
        val pages = assertNotNull(delayedSuggestionPager("AB", create)).toList()
        assertEquals(listOf("AB"), requests)
        assertEquals(listOf("first", "second"), pages)
    }

    @Test
    fun `disposing a collector cancels an active pager`() = runTest {
        var cancelled = false
        val pager = delayedSuggestionPager("A") {
            flow {
                try {
                    emit("first")
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        }
        val old = assertNotNull(pager).launchIn(this)
        advanceTimeBy(300)
        runCurrent()
        old.cancelAndJoin()
        assertTrue(cancelled)
    }

    @Test
    fun `only the normalized keyword controls pager identity`() = runAniComposeUiTest {
        val query = mutableStateOf("A")
        val revision = mutableStateOf(0)
        var active: Flow<String>? = null
        setContent {
            val version = revision.value
            val pager = rememberSuggestionPager(query.value) { flowOf("$it-$version") }
            SideEffect { active = pager }
        }
        val initial = runOnIdle { assertNotNull(active) }
        runOnIdle {
            query.value = " A "
            revision.value++
        }
        runOnIdle {
            assertSame(initial, active)
            query.value = "B"
        }
        runOnIdle {
            assertNotSame(initial, assertNotNull(active))
            query.value = " "
        }
        runOnIdle {
            assertNull(active)
            query.value = "A"
        }
        runOnIdle { assertNotSame(initial, assertNotNull(active)) }
    }
}
