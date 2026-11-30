package org.avmedia.gshockGoogleSync.ui.health

import AppText
import AppTextLarge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.avmedia.gshockGoogleSync.h5600.H5600Sleep
import org.avmedia.gshockGoogleSync.ui.common.AppCard
import org.avmedia.gshockGoogleSync.utils.AppTimeFormat
import java.time.format.DateTimeFormatter

private const val SLEEP_INFO =
    "Sleep as the watch recorded it, kept on the phone night by night (the watch sends each night " +
        "only once, with the step sync).<br><br>The watch records sleep only while heart-rate " +
        "measurement is on (Sport tab: Activity & night, or Always). Nights without it show nothing."

/** DW-H5600 sleep: one night at a time (newest first), arrows for older nights. */
@Composable
fun SleepCard(syncKey: Any?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nights = remember(syncKey) { H5600Sleep.load(context) }
    var index by remember(syncKey) { mutableIntStateOf(0) }

    AppCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                org.avmedia.gshockGoogleSync.h5600.CardTitle("Sleep", SLEEP_INFO, Modifier.weight(1f))
                if (nights.isNotEmpty()) {
                    TextButton(onClick = { index++ }, enabled = index < nights.lastIndex) { AppText(text = "‹") }
                    AppText(text = nights[index].date.format(DateTimeFormatter.ofPattern("EEE d MMM")), fontSize = 13.sp)
                    TextButton(onClick = { index-- }, enabled = index > 0) { AppText(text = "›") }
                }
            }
            if (nights.isEmpty()) {
                AppText(text = "–", modifier = Modifier.padding(vertical = 8.dp))
                return@Column
            }
            val n = nights[index]

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                AppTextLarge(
                    text = listOf(n.fellAsleep, n.wokeUp).joinToString(" → ") { t ->
                        t?.let { AppTimeFormat.format(it.toLocalTime()) } ?: "–"
                    },
                    modifier = Modifier.weight(1f),
                )
                AppTextLarge(text = duration(n.totalMin))
            }
            Spacer(Modifier.height(8.dp))

            // Pastels for deep / REM / awake (the theme is monochrome), light stays grey (user's choice).
            val stages = listOf(
                Triple("Deep", n.deepMin, Color(0xFF8FB8F0)),
                Triple("Light", n.lightMin, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)), // grey, as before
                Triple("REM", n.remMin, Color(0xFFF2DC8C)),
                Triple("Awake", n.awakeMin, Color(0xFFE89A9A)),
            )
            StageBar(stages.map { (it.second ?: 0) to it.third })
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stages.forEach { (label, min, color) -> Legend(label, duration(min), color) }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AppText(text = "Score ${n.score ?: "–"}", fontSize = 13.sp)
                AppText(text = "♥ ${n.heartRate ?: "–"}", fontSize = 13.sp)
                AppText(text = "HRV ${n.hrv?.let { "$it ms" } ?: "–"}", fontSize = 13.sp)
                AppText(text = "${n.breathing?.let { "%.1f".format(it) } ?: "–"} br/min", fontSize = 13.sp)
            }
        }
    }
}

private fun duration(min: Int?): String = min?.let { "%d:%02d".format(it / 60, it % 60) } ?: "–"

@Composable
private fun StageBar(parts: List<Pair<Int, Color>>) {
    val total = parts.sumOf { it.first }.takeIf { it > 0 } ?: return
    val gap = MaterialTheme.colorScheme.surfaceContainer
    Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
        var x = 0f
        parts.filter { it.first > 0 }.forEach { (min, color) ->
            val w = size.width * min / total
            drawRoundRect(color, Offset(x, 0f), Size(w, size.height), CornerRadius(4.dp.toPx()))
            x += w
            drawRect(gap, Offset(x - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
        }
    }
}

@Composable
private fun Legend(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(4.dp))
        AppText(text = "$label $value", fontSize = 12.sp)
    }
}
