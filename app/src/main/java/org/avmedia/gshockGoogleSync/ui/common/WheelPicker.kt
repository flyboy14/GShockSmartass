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
import androidx.compose.ui.draw.alpha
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
            items(values.size) { i ->
                val distance = abs(i - centred)
                Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                    Text(
                        text = values[i],
                        fontSize = if (distance == 0) 36.sp else 28.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.alpha(if (distance == 0) 1f else (0.55f - 0.2f * (distance - 1)).coerceAtLeast(0.15f)),
                    )
                }
            }
        }
    }
}
