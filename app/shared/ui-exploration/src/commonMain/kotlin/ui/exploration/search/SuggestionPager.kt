/*
 * Copyright (C) 2024-2026 OpenAni and contributors.
 *
 * 此源代码的使用受 GNU AFFERO GENERAL PUBLIC LICENSE version 3 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the GNU AGPLv3 license, which can be found at the following link.
 *
 * https://github.com/open-ani/ani/blob/main/LICENSE
 */

package me.him188.ani.app.ui.exploration.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

@Composable
internal fun <T> rememberSuggestionPager(
    editingQuery: String,
    create: (String) -> Flow<T>,
): Flow<T>? {
    val currentFactory = rememberUpdatedState(create)
    val query = editingQuery.trim()
    // Paging keys its collector by flow identity. A changed query must dispose the old collector immediately.
    return remember(query) {
        delayedSuggestionPager(query) { currentFactory.value(it) }
    }
}

internal fun <T> delayedSuggestionPager(
    query: String,
    create: (String) -> Flow<T>,
): Flow<T>? {
    if (query.isBlank()) return null
    return flow {
        delay(300)
        emitAll(create(query))
    }
}
