package org.avmedia.gshockGoogleSync.ui.health

import AppText

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.avmedia.gshockGoogleSync.R
import org.avmedia.gshockGoogleSync.theme.GShockSmartSyncTheme
import org.avmedia.gshockGoogleSync.ui.common.ScreenTitle

/** Health sub-tabs (DW-H5600): Sleep first and the default, then Steps and Activity (workouts). */
private enum class HealthTab(val title: String) { SLEEP("Sleep"), STEPS("Steps"), ACTIVITY("Activity") }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun HealthScreen() {
    val healthViewModel: HealthViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val isRefreshing by healthViewModel.isRefreshing.collectAsState()
    val healthState by healthViewModel.state.collectAsState()
    // Sleep and workouts come from the DW-H5600 LifeLog; other watches only have steps.
    val hasTabs = org.avmedia.gshockapi.WatchInfo.model == org.avmedia.gshockapi.WatchInfo.WatchModel.DW_H5600
    var tabIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(HealthTab.SLEEP.ordinal) }
    val tab = if (hasTabs) HealthTab.entries[tabIndex] else HealthTab.STEPS
    // Activity: pull down reads the watch's waiting workouts (the LifeLog sync does not carry them).
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var workoutsReading by remember { mutableStateOf(false) }
    var workoutsStatus by remember { mutableStateOf<String?>(null) }
    var workoutsKey by remember { mutableStateOf(0) }

    GShockSmartSyncTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                ScreenTitle(
                    stringResource(id = R.string.analytics),
                    Modifier
                )
                if (hasTabs) {
                    androidx.compose.material3.TabRow(selectedTabIndex = tabIndex) {
                        HealthTab.entries.forEach { t ->
                            androidx.compose.material3.Tab(
                                selected = t.ordinal == tabIndex,
                                onClick = { tabIndex = t.ordinal },
                                text = { AppText(text = t.title, fontSize = 14.sp) },
                            )
                        }
                    }
                }

                // Swipe down to sync with the watch (steps, sleep and workouts come in the same sync).
                PullToRefreshBox(
                    isRefreshing = if (tab == HealthTab.ACTIVITY) workoutsReading else isRefreshing,
                    onRefresh = {
                        if (tab == HealthTab.ACTIVITY) {
                            workoutsReading = true
                            scope.launch {
                                workoutsStatus = org.avmedia.gshockGoogleSync.h5600.H5600Workouts.readNow()
                                workoutsKey++
                                workoutsReading = false
                            }
                        } else {
                            healthViewModel.onAction(HealthAction.PullRefresh)
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                // Exactly one screen tall: the charts share whatever height is left. The outer
                // scroll stays (with nothing to scroll) so the pull-to-refresh gesture still works.
                androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenHeight = maxHeight
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Steps share exactly one screen; sleep and the workout list may grow and scroll.
                        .then(if (tab == HealthTab.STEPS) Modifier.height(screenHeight) else Modifier.heightIn(min = screenHeight))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // "Synced at …" (or "Syncing…" while a pull-to-refresh / fetch runs)
                    AppText(
                        text = when {
                            isRefreshing -> "Syncing with the watch…"
                            healthState.syncedAt == null -> "Not synced yet — swipe down to sync"
                            else -> healthState.syncedAt!!.let { t ->
                                val time = org.avmedia.gshockGoogleSync.utils.AppTimeFormat.format(t.toLocalTime())
                                if (t.toLocalDate() == java.time.LocalDate.now()) "Synced at $time"
                                else "Synced " + t.format(java.time.format.DateTimeFormatter.ofPattern("d MMM")) + " at $time"
                            }
                        },
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )

                    when (tab) {
                        HealthTab.SLEEP -> SleepCard(syncKey = healthState.syncedAt)
                        // Steps card — shows Today, Hourly, and Daily panels all at once
                        HealthTab.STEPS -> StepCounterView(modifier = Modifier.fillMaxWidth().weight(1f))
                        HealthTab.ACTIVITY -> WorkoutsCard(syncKey = healthState.syncedAt to workoutsKey, status = workoutsStatus)
                    }

                    // Profile button removed: the DW-H5600 does not accept the exercise profile
                    // (0x2D rejected, 0x45 writes dropped; tested 2026-11-17).
                }
                }
                }
                }
            }
        }
    }

}

@Preview(showBackground = true)
@Composable
fun PreviewHealthScreen() {
    HealthScreen()
}
