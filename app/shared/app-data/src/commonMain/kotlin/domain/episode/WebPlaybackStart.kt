/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.episode

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import me.him188.ani.app.data.models.episode.EpisodeInfo
import me.him188.ani.app.domain.media.player.data.MediaDataProvider
import me.him188.ani.app.domain.media.resolver.HttpStreamingMediaDataProvider
import me.him188.ani.app.domain.media.resolver.MediaResolutionException
import me.him188.ani.app.domain.media.resolver.MediaResolver
import me.him188.ani.app.domain.media.resolver.ResolutionFailures
import me.him188.ani.app.domain.media.resolver.toEpisodeMetadata
import me.him188.ani.app.domain.media.selector.resolveFirst
import me.him188.ani.app.domain.media.selector.isStreamAddress
import me.him188.ani.datasources.api.Media
import org.openani.mediamp.source.MediaData

/** Single-use hand-off within one episode bundle. No sharing of signed URLs between episodes. */
internal class WebPlaybackStart {
    private class Pending(
        val episodeId: Int,
        val media: Media,
        val result: Result<MediaDataProvider<MediaData>>,
    )

    private val pending = MutableStateFlow<Pending?>(null)

    fun take(episodeId: Int, media: Media): Result<MediaDataProvider<MediaData>>? {
        val entry = pending.value ?: return null
        if (!pending.compareAndSet(entry, null)) return null
        return entry.result.takeIf { entry.episodeId == episodeId && entry.media === media }
    }

    suspend fun choose(
        routes: List<Media>,
        episode: EpisodeInfo,
        resolver: MediaResolver,
        selection: StateFlow<Media?>,
    ): Media = coroutineScope {
        val candidates = routes.filter { resolver.resolverFor(it)?.supportsConcurrentResolution == true }
        if (candidates.size < 2 || candidates.first() !== routes.first() || selection.value != null) {
            return@coroutineScope routes.first()
        }
        val metadata = episode.toEpisodeMetadata()
        val manual = async { selection.first { it != null } }
        val race = async {
            resolveFirst(candidates) { route ->
                val provider = resolver.resolve(route, metadata)
                val url = (provider as? HttpStreamingMediaDataProvider)?.uri
                if (url == null || !isStreamAddress(url)) {
                    throw MediaResolutionException(ResolutionFailures.NO_MATCHING_RESOURCE)
                }
                provider
            }
        }
        try {
            select {
                manual.onAwait { routes.first() } // The selector's compare-and-set preserves the user's choice.
                race.onAwait { (media, result) ->
                    pending.value = Pending(episode.episodeId, media, result)
                    media
                }
            }
        } finally {
            manual.cancel()
            race.cancel()
        }
    }
}
