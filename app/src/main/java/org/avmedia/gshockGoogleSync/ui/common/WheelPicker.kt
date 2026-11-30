package org.avmedia.gshockGoogleSync.ui.common

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlin.math.abs

/**
 * Vertical number wheel: flings with momentum and snaps the nearest value into the middle row,
 * which is the selection. [selected] is an index into [values]; [onSelected] gets the new index once
 * the wheel comes to rest. Changing [selected] from outside scrolls the wheel there.
 */
@Composable
fun WheelPicker(
    values: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    rowHeight: Dp = 48.dp,
    visibleRows: Int = 5,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, values.lastIndex))
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center)
    val half = visibleRows / 2
    val currentSelected by androidx.compose.runtime.rememberUpdatedState(selected)
    val currentOnSelected by androidx.compose.runtime.rememberUpdatedState(onSelected)

    // The row whose centre is nearest the middle of the wheel.
    val centred by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: currentSelected
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to centred }
            .filter { !it.first }
            .distinctUntilChanged()
            .collect { (_, i) -> if (i != currentSelected) currentOnSelected(i) }
    }
    LaunchedEffect(selected) {
        if (!state.isScrollInProgress && centred != selected) state.animateScrollToItem(selected)
    }

    Box(modifier = modifier.height(rowHeight * visibleRows), contentAlignment = Alignment.Center) {
        // Lines above and below the selected row.
        Box(Modifier.fillMaxWidth().height(rowHeight)) {
            HorizontalDivider(Modifier.align(Alignment.TopCenter), color = MaterialTheme.colorScheme.outline)
            HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = MaterialTheme.colorScheme.outline)
        }
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = rowHeight * half),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().height(rowHeight * visibleRows),
        ) {
            items(values.size, key = { it }) { i ->
                // Smooth while scrolling: one font size for every row, and the fade / shrink by the
                // row's distance from the middle is applied in the draw phase (graphicsLayer reads the
                // scroll position there), so a scroll frame redraws rows instead of recomposing and
                // re-measuring their text.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .graphicsLayer {
                            val info = state.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                            val rows = if (item == null) half.toFloat()
                            else (abs(item.offset + item.size / 2f - mid) / rowHeight.toPx()).coerceAtMost(half.toFloat())
                            val scale = 1f - 0.12f * rows
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - 0.42f * rows).coerceAtLeast(0.15f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = values[i], fontSize = 36.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
