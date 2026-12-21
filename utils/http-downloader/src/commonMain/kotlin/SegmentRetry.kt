/*
 * Copyright (C) 2026 OpenAni and contributors.
 * Use of this source code is governed by the GNU AGPLv3 license.
 */

package me.him188.ani.utils.httpdownloader

import io.ktor.http.fromHttpToGmtDate

private const val MAX_RETRY_DELAY_MILLIS = 30_000L

/** 返回 null 表示交由用户继续。服务器要求的等待超过上限时，不能提前自动重试。 */
internal fun segmentRetryDelayMillis(
    attempt: Int,
    maxAttempts: Int,
    baseDelayMillis: Long,
    status: Int?,
    retryAfter: String? = null,
    nowMillis: Long = 0L,
): Long? {
    if (attempt >= maxAttempts || attempt < 1) return null
    when (status) {
        null, 408, 425, 429 -> Unit
        501, 505 -> return null
        in 500..599 -> Unit
        else -> return null
    }
    var wait = baseDelayMillis.coerceIn(0L, MAX_RETRY_DELAY_MILLIS)
    repeat(minOf(attempt - 1, 15)) {
        wait = (wait * 2).coerceAtMost(MAX_RETRY_DELAY_MILLIS)
    }
    val value = retryAfter?.trim()?.takeIf { it.isNotEmpty() } ?: return wait
    val serverWait = if (value.all { it in '0'..'9' }) {
        val seconds = value.toLongOrNull() ?: return null
        if (seconds > MAX_RETRY_DELAY_MILLIS / 1000) return null
        seconds * 1000
    } else {
        val until = try {
            value.fromHttpToGmtDate().timestamp
        } catch (_: Exception) {
            return wait
        }
        until - nowMillis
    }
    if (serverWait > MAX_RETRY_DELAY_MILLIS) return null
    return maxOf(wait, serverWait)
}
