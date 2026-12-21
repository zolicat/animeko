/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.mediafetch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.him188.ani.app.domain.media.TestMediaList
import me.him188.ani.app.domain.media.selector.MatchMetadata
import me.him188.ani.app.domain.media.selector.MaybeExcludedMedia
import me.him188.ani.app.domain.media.selector.MediaExclusionReason
import me.him188.ani.app.domain.media.selector.TestMatchMetadata
import me.him188.ani.datasources.api.Media
import me.him188.ani.utils.platform.annotations.TestOnly
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@OptIn(TestOnly::class)
class MediaSelectorStateSelectTest {
    @Test
    fun `failed sources move to the end without reordering either group`() {
        val sources = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "d", "a", "c"), failedSourcesLast(sources, arrayOf(true, false, true, false)))
        assertEquals(sources, failedSourcesLast(sources, Array(4) { true }))
        assertEquals(sources, failedSourcesLast(sources, Array(4) { false }))
    }

    @Test
    fun `web channels keep the first exact match per source and line in candidate order`() {
        val first = TestMediaList.first().copy(mediaSourceId = "a")
        val other = first.copy(mediaId = "other", mediaSourceId = "b")
        val second = first.copy(mediaId = "second", properties = first.properties.copy(alliance = "second line"))
        val duplicate = first.copy(mediaId = "duplicate")
        val fuzzy = TestMatchMetadata.copy(subjectMatchKind = MatchMetadata.SubjectMatchKind.FUZZY)
        val channels = indexWebChannels(
            listOf(
                MaybeExcludedMedia.Excluded(duplicate, MediaExclusionReason.SubjectNameMismatch),
                MaybeExcludedMedia.Included(duplicate, fuzzy),
                MaybeExcludedMedia.Included(first, TestMatchMetadata),
                MaybeExcludedMedia.Included(other, TestMatchMetadata),
                MaybeExcludedMedia.Included(second, TestMatchMetadata),
                MaybeExcludedMedia.Included(duplicate, TestMatchMetadata),
            ),
        )
        assertEquals(listOf(first, second), channels.getValue("a").map { it.original })
        assertSame(other, channels.getValue("b").single().original)
    }

    @Test
    fun `user select is reported after the media is selected`() = runTest {
        val stateScope = CoroutineScope(backgroundScope.coroutineContext + SupervisorJob())
        val reported = CompletableDeferred<Media>()
        val state = createTestMediaSelectorState(stateScope, onUserSelect = { reported.complete(it) })
        try {
            val media = TestMediaList.first()
            state.select(media)

            assertSame(media, reported.await())
            assertSame(media, state.presentationFlow.first { it.selected != null }.selected)
        } finally {
            stateScope.cancel()
        }
    }
}
