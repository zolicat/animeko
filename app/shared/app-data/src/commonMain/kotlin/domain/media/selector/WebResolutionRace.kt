/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.domain.media.selector

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal const val MAX_WEB_ROUTES = 3

internal fun isStreamAddress(url: String): Boolean = streamHost(url) != null

internal fun streamHost(url: String): String? {
    if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return null
    val authority = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.any { it.isWhitespace() || it in "@\\" }) return null
    val host = if (authority.startsWith('[')) {
        if (']' !in authority) return null
        authority.substringBefore(']') + "]"
    } else authority.substringBefore(':')
    val port = authority.removePrefix(host)
    if (port.isNotEmpty() && (!port.startsWith(':') || port.drop(1).toIntOrNull() !in 1..65535)) return null
    return host.lowercase().trimEnd('.').removePrefix("www.").takeIf { it.isNotEmpty() }
}

/** A short head start avoids opening extra WebViews when the preferred source is already fast. */
internal suspend fun <M, V> resolveFirst(
    routes: List<M>,
    headStartMillis: Long = 200L,
    resolve: suspend (M) -> V,
): Pair<M, Result<V>> = coroutineScope {
    require(routes.size in 1..MAX_WEB_ROUTES)
    val results = Channel<Pair<Int, Result<V>>>(routes.size)
    val primarySucceeded = CompletableDeferred<Boolean>()
    val workers = routes.mapIndexed { index, route ->
        launch {
            // A failed primary releases both backups immediately. Success leaves them unopened.
            if (index > 0 && withTimeoutOrNull(headStartMillis) { primarySucceeded.await() } == true) {
                return@launch
            }
            val result = try {
                Result.success(resolve(route))
            } catch (e: CancellationException) {
                // A resolver may have its own deadline. Parent cancellation must still stop every worker.
                currentCoroutineContext().ensureActive()
                Result.failure(IllegalStateException("Web resolution cancelled by source", e))
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (index == 0) primarySucceeded.complete(result.isSuccess)
            results.send(index to result)
        }
    }
    try {
        var primaryError: Result<V>? = null
        repeat(routes.size) {
            val (index, result) = results.receive()
            if (result.isSuccess) return@coroutineScope routes[index] to result
            if (index == 0) primaryError = result
        }
        routes.first() to checkNotNull(primaryError)
    } finally {
        workers.forEach { it.cancel() }
        results.cancel()
    }
}
