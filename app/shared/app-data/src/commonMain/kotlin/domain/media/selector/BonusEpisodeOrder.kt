/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.app.domain.media.selector

/** 为美好的世界献上祝福！3 BONUS STAGE 的官方顺序是台风、冒牌货，对应 Bangumi 第 12、13 话。 */
internal object BonusEpisodeOrder {
    private const val TYPHOON = 1435645
    private const val IMPOSTOR = 1435646
    private val haixingNames = setOf("海星动漫", "海星動漫", "海星")

    fun applies(episodeId: Int) = episodeId == TYPHOON || episodeId == IMPOSTOR

    class Slot(number: Int?, val label: String, val special: Boolean = false) {
        val number: Int? = number ?: bareNumber.matchEntire(label)?.groupValues?.get(1)?.toIntOrNull()
    }

    private val typhoon = Regex("レッドストリーム|红色[洪激]流|紅色[洪激]流|赤红激流|赤紅激流|red\\s*stream", RegexOption.IGNORE_CASE)
    private val impostor = Regex("偽者注意|冒牌|假[货貨]|冒[充用]者|impost[oe]r", RegexOption.IGNORE_CASE)
    private val bareNumber = Regex("""\s*(?:第|ep|ova|sp)?\s*(\d+)\s*[集话話]?\s*""", RegexOption.IGNORE_CASE)

    /** 输入限于单个网站、条目和播放线路。标题比站点编号可靠，缺集或编号重复时不猜。 */
    fun index(episodeId: Int, sourceName: String?, slots: List<Slot>): Int? {
        if (!applies(episodeId)) return null
        val first = episodeId == TYPHOON
        val title = if (first) typhoon else impostor
        val other = if (first) impostor else typhoon
        val byTitle = slots.indices.filter { title.containsMatchIn(slots[it].label) }
        if (byTitle.isNotEmpty()) return byTitle.singleOrNull()?.takeUnless { other.containsMatchIn(slots[it].label) }

        val continuous = slots.any { it.number == 12 || it.number == 13 }
        val base = if (continuous) 12 else 1
        val special = slots.any { it.special && it.number in base..base + 1 }
        if (!continuous && !special && slots.any { it.number in 3..11 }) return null
        val pair = slots.indices.filter { slots[it].special == special && slots[it].number in base..base + 1 }
        if (pair.map { slots[it].number }.distinct().size != pair.size) return null
        val identified = pair.filter { other.containsMatchIn(slots[it].label) }
        if (identified.isNotEmpty()) return (pair - identified.toSet()).singleOrNull()

        // 海星该特典的 12/13 反序反馈只应用于同一线路的完整数字对。
        val reverse = continuous && sourceName?.trim() in haixingNames &&
                pair.all { slots[it].label.isBlank() || bareNumber.matches(slots[it].label) }
        if (reverse && pair.size != 2) return null
        val expected = if (first != reverse) base else base + 1
        return pair.singleOrNull { slots[it].number == expected }
    }
}
