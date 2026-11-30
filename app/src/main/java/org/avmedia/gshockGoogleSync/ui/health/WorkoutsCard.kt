package org.avmedia.gshockGoogleSync.ui.health

import AppText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.avmedia.gshockGoogleSync.h5600.H5600Workouts
import org.avmedia.gshockGoogleSync.ui.common.AppCard
import org.avmedia.gshockGoogleSync.utils.AppTimeFormat
import org.avmedia.gshockapi.model.WorkoutSession
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val WORKOUTS_INFO =
    "Workouts recorded on the watch, kept on the phone. The watch hands new ones over when it " +
        "connects; pull down on this tab to read them now. Tap a workout for its details and laps." +
        "<br><br>Distance (km), pace (per km) and speed units are read as the official app likely " +
        "uses them, not yet confirmed."

/** DW-H5600 workouts (Activity sub-tab): newest first, tap one to open it. */
@Composable
fun WorkoutsCard(syncKey: Any?, status: String? = null, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var changed by remember { mutableStateOf(0) }
    val workouts = remember(syncKey, changed) { H5600Workouts.load(context) }
    var open by remember(syncKey) { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<WorkoutSession?>(null) }

    deleting?.let { w ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleting = null },
            title = { AppText(text = "Delete workout?") },
            text = { AppText(text = "${w.sportName}, ${startText(w)}. The watch does not send it again.", fontSize = 14.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    H5600Workouts.remove(context, w); deleting = null; open = null; changed++
                }) { AppText(text = "Delete") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { deleting = null }) { AppText(text = "Cancel") } },
        )
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            org.avmedia.gshockGoogleSync.h5600.CardTitle("Workouts", WORKOUTS_INFO)
            status?.let { AppText(text = it, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp)) }
            if (workouts.isEmpty()) {
                AppText(text = "–", modifier = Modifier.padding(vertical = 8.dp))
                return@Column
            }
            workouts.forEachIndexed { i, w ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                val id = "${w.startUtcMillis}:${w.slot}"
                WorkoutRow(w, expanded = open == id, onClick = { open = if (open == id) null else id }, onDelete = { deleting = w })
            }
        }
    }
}

private fun clock(s: Int?): String = s?.let {
    if (it >= 3600) "%d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) else "%d:%02d".format(it / 60, it % 60)
} ?: "–"

private fun km(d: Double?): String? = d?.takeIf { it > 0 }?.let { "%.2f km".format(it) }

/** The watch writes 0 where it measured nothing (heart rate with the monitor off, a short walk): shown as absent. */
private fun Int?.pos(): Int? = this?.takeIf { it > 0 }
private fun Long?.pos(): Long? = this?.takeIf { it > 0 }

private fun pace(s: Int?): String? = s?.takeIf { it > 0 }?.let { "%d:%02d /km".format(it / 60, it % 60) }

private fun startText(w: WorkoutSession): String =
    w.startUtcMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }
        ?.let { it.format(DateTimeFormatter.ofPattern("EEE d MMM")) + " " + AppTimeFormat.format(it.toLocalTime()) } ?: "–"

@Composable
private fun WorkoutRow(w: WorkoutSession, expanded: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    val s = w.summary
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AppText(text = w.sportName)
            AppText(text = startText(w), fontSize = 13.sp)
        }
        AppText(
            text = listOfNotNull(
                clock(s.totalSeconds), km(s.distance), s.kcal.pos()?.let { "$it kcal" },
                s.hrAvg.pos()?.let { "♥ $it" + (s.hrMax.pos()?.let { m -> " / $m" } ?: "") },
            ).joinToString("  ·  "),
            fontSize = 13.sp,
        )
        if (!expanded) return@Column
        Column(modifier = Modifier.padding(top = 4.dp, start = 8.dp)) {
            listOfNotNull(
                pace(s.avgPace)?.let { "Pace $it" + (pace(s.fastestPace)?.let { f -> ", best $f" } ?: "") },
                s.avgSpeed?.takeIf { it > 0 }?.let { "Speed %.1f km/h".format(it) + (s.maxSpeed?.let { m -> ", max %.1f".format(m) } ?: "") },
                s.hrMin.pos()?.let { "Heart rate min $it" },
                s.cadenceAvg.pos()?.let { "Cadence $it" + (s.cadenceMax.pos()?.let { m -> ", max $m" } ?: "") },
                s.strideAvg.pos()?.let { "Stride $it cm" },
                listOfNotNull(s.ascent.pos()?.let { "↑ $it m" }, s.descent.pos()?.let { "↓ $it m" }).takeIf { it.isNotEmpty() }?.joinToString("  "),
                s.cardioLoad.pos()?.let { "Cardio load $it" },
            ).forEach { AppText(text = it, fontSize = 13.sp) }
            if (w.laps.isNotEmpty()) {
                AppText(text = "Laps", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                w.laps.forEach { l ->
                    AppText(
                        text = listOfNotNull(
                            "${l.index + 1}.", clock(l.lapSeconds), km(l.distance), pace(l.pace),
                            l.hrAvg.pos()?.let { "♥ $it" },
                        ).joinToString("  "),
                        fontSize = 12.sp,
                    )
                }
            }
            if (w.warnings.isNotEmpty()) AppText(text = w.warnings.joinToString("; "), fontSize = 11.sp)
            org.avmedia.gshockGoogleSync.ui.common.AppSmallButton(
                text = "Delete", onClick = onDelete, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
