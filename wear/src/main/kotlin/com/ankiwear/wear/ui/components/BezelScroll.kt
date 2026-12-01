package com.ankiwear.wear.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.wear.compose.foundation.lazy.ScalingLazyListState

/**
 * Поддержка механического поворотного безеля Galaxy Watch 6 Classic для ScalingLazyColumn.
 * Использует синхронный dispatchRawDelta без создания корутины на каждый щелчок безеля —
 * даёт максимально плавную прокрутку на слабом CPU часов.
 */
fun Modifier.bezelScrollable(
    listState: ScalingLazyListState,
    focusRequester: FocusRequester
): Modifier = this
    .onRotaryScrollEvent { event ->
        listState.dispatchRawDelta(event.verticalScrollPixels)
        true
    }
    .focusRequester(focusRequester)
    .focusable()

/**
 * Поддержка поворотного безеля для прокрутки длинных карточек (ScrollState).
 */
fun Modifier.bezelScrollable(
    scrollState: ScrollState,
    focusRequester: FocusRequester
): Modifier = this
    .onRotaryScrollEvent { event ->
        scrollState.dispatchRawDelta(event.verticalScrollPixels)
        true
    }
    .focusRequester(focusRequester)
    .focusable()
