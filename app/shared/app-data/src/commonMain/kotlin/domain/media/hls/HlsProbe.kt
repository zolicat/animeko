/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.app.domain.media.hls

import kotlinx.coroutines.Deferred

/** 只使用探测范围内的字节，缓存与网络响应共用同一判定。 */
internal fun cachedProbePts(bytes: ByteArray): Long? =
    TsPacketReader.firstPts(bytes, 0, minOf(bytes.size, PTS_PROBE_BYTES))

/** 读到完整视频时间戳就返回。对每次只到几个字节的流，限制重复扫描次数。 */
internal suspend fun readProbePts(read: suspend (ByteArray, Int, Int) -> Int): Long? {
    val head = ByteArray(PTS_PROBE_BYTES)
    var length = 0
    var nextScan = TsPacketReader.PACKET_SIZE * 2 + 1
    while (length < head.size) {
        val count = read(head, length, head.size - length)
        if (count < 0) break
        length += count
        if (length >= nextScan) {
            TsPacketReader.firstPts(head, 0, length)?.let { return it }
            nextScan = length + TsPacketReader.PACKET_SIZE
        }
    }
    return TsPacketReader.firstPts(head, 0, length)
}

/** 两个组首片的时间戳彼此独立，各地址在播放会话内共享同一任务。 */
internal suspend fun probeSpliceShift(
    groupStartMillis: Long,
    groupUri: String,
    referenceUri: String,
    probe: (String) -> Deferred<Long?>,
): Long? {
    val group = probe(groupUri)
    val reference = probe(referenceUri)
    val groupPts = group.await() ?: return null
    val referencePts = reference.await() ?: return null
    return TsTimestampRewriter.spliceShiftTicks(groupStartMillis, groupPts, referencePts)
}
