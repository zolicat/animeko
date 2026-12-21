/*
 * Copyright (C) 2024-2025 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.media.selector

import me.him188.ani.app.domain.media.selector.testFramework.assertMedias
import me.him188.ani.app.domain.media.selector.testFramework.runSimpleMediaSelectorTestSuite
import me.him188.ani.datasources.api.EpisodeSort
import me.him188.ani.datasources.api.EpisodeType
import me.him188.ani.datasources.api.source.MediaSourceKind
import me.him188.ani.datasources.api.topic.EpisodeRange
import me.him188.ani.test.DisabledOnNative
import me.him188.ani.test.TestContainer
import kotlin.test.Test

/**
 * 测试 [me.him188.ani.datasources.api.EpisodeType.SP]
 */
@TestContainer
@DisabledOnNative // TODO: ContextParameters crashes on Native
class MediaSelectorSpTest {
    @Test
    fun `bonus mapping applies to one source while other sources keep their numbering`() = runSimpleMediaSelectorTestSuite(
        buildTest = {
            val title = "为美好的世界献上祝福 第三季 BONUS STAGE"
            initSubject(title) {
                episodeId = 1435645
                episodeSort = EpisodeSort(12)
                episodeEp = EpisodeSort(1)
            }
            preferenceApi.sourceTiers = MediaSelectorSourceTiers(
                tiers = emptyMap(),
                sourceNames = mapOf("installed-a" to "海星动漫", "installed-b" to "海星动漫", "other" to "其他"),
            )
            for (source in listOf("installed-a", "installed-b", "other")) {
                for (number in listOf(13, 12, 1)) {
                    mediaApi.addMedia(
                        media(
                            sourceId = source, kind = MediaSourceKind.WEB, subjectName = title,
                            episodeRange = EpisodeRange.single(EpisodeSort(number)), episodeName = "第${number}集",
                            mediaId = "$source.$number",
                        ),
                    )
                }
            }
        },
    ) {
        assertMedias {
            for (source in listOf("installed-a", "installed-b")) {
                onSingle(mediaId = "$source.13").assert(included = true)
                onSingle(mediaId = "$source.12").assert(included = false)
                onSingle(mediaId = "$source.1").assert(included = false)
            }
            onSingle(mediaId = "other.12").assert(included = true)
            onSingle(mediaId = "other.13").assert(included = false)
            onSingle(mediaId = "other.1").assert(included = false)
        }
    }

    @Test
    fun `OVA02 does not match every OVA on the same page`() = runSimpleMediaSelectorTestSuite(
        buildTest = {
            initSubject("Example OVA") {
                episodeSort = EpisodeSort(2)
                episodeEp = EpisodeSort(2)
            }
            for (number in 1..2) {
                mediaApi.addSimpleWebMedia(subjectName = "Example OVA", episodeSort = EpisodeSort(number, EpisodeType.OVA))
            }
        },
    ) {
        assertMedias {
            onSingle(episodeRange = EpisodeRange.single(EpisodeSort(1, EpisodeType.OVA))).assert(included = false)
            onSingle(episodeRange = EpisodeRange.single(EpisodeSort(2, EpisodeType.OVA))).assert(included = true)
        }
    }

    @Test
    fun `when watching SP23 - match SP23`() = runSimpleMediaSelectorTestSuite(
        buildTest = {
            initSubject("A") {
                episodeSort = EpisodeSort(23, EpisodeType.SP)
                episodeEp = EpisodeSort(0) // This is a normal scenario!
            }
            mediaApi.addSimpleWebMedia(
                subjectName = "A",
                episodeSort = EpisodeSort(23, EpisodeType.SP),
            )
        },
    ) {
        assertMedias {
            single().assert(included = true)
        }
    }

    @Test
    fun `when watching SP23 - match main 23`() = runSimpleMediaSelectorTestSuite(
        buildTest = {
            initSubject("玉子市场") {
                episodeSort = EpisodeSort(23, EpisodeType.SP)
                episodeEp = EpisodeSort(0) // This is a normal scenario!
            }
            mediaApi.addSimpleWebMedia(
                subjectName = "玉子市场",
                episodeSort = EpisodeSort(23, EpisodeType.MainStory),
            )
        },
    ) {
        assertMedias {
            single().assert(included = true)
        }
    }

    @Test
    fun `when watching SP23 - match both SP23 and main 23`() = runSimpleMediaSelectorTestSuite(
        buildTest = {
            initSubject("玉子市场") {
                episodeSort = EpisodeSort(23, EpisodeType.SP)
                episodeEp = EpisodeSort(0) // This is a normal scenario!
            }
            mediaApi.addSimpleWebMedia(
                subjectName = "玉子市场",
                episodeSort = EpisodeSort(23, EpisodeType.SP),
            )
            mediaApi.addSimpleWebMedia(
                subjectName = "玉子市场",
                episodeSort = EpisodeSort(23, EpisodeType.MainStory),
            )
        },
    ) {
        assertMedias {
            onSingle(
                episodeRange = EpisodeRange.Companion.single(
                    EpisodeSort(
                        23,
                        EpisodeType.SP,
                    ),
                ),
            ).assert(included = true)
            onSingle(episodeRange = EpisodeRange.Companion.single(EpisodeSort(23, EpisodeType.MainStory))).assert(
                included = true,
            )
        }
    }
}
