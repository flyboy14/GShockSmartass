package org.avmedia.gshockGoogleSync.ui.health

import AppText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.avmedia.gshockGoogleSync.ui.common.AppCard

private const val WORKOUTS_INFO =
    "Workouts recorded on the watch. The watch hands them over when it connects and has new ones; " +
        "they are kept on the phone."

/** DW-H5600 workouts (Activity sub-tab). Filled in once workout downloads are stored. */
@Composable
fun WorkoutsCard(syncKey: Any?, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            org.avmedia.gshockGoogleSync.h5600.CardTitle("Workouts", WORKOUTS_INFO)
            AppText(text = "–", modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}
