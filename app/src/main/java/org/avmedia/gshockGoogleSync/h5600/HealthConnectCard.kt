package org.avmedia.gshockGoogleSync.h5600

import AppTextLarge
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.avmedia.gshockGoogleSync.ui.common.AppCard
import org.avmedia.smartsync.plugin.healthconnect.HealthConnectPlugin
import org.avmedia.smartsync.plugin.healthconnect.HealthWriter

/**
 * Settings: Health Connect on/off ([HealthConnectBridge]), its permissions, the last write. Writes steps per hour, heart
 * rate, resting heart rate, sleep sessions and workouts after each LifeLog read; never reads Health Connect.
 */
@Composable
fun HealthConnectCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(HealthConnectBridge.isEnabled(context)) }
    var refresh by remember { mutableIntStateOf(0) }
    var sdk by remember { mutableIntStateOf(HealthConnectClient.SDK_UNAVAILABLE) }
    var missing by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        refresh++
        if (granted.isNotEmpty()) scope.launch { HealthConnectBridge.writeStored(context); delay(1500); refresh++ }
    }

    LaunchedEffect(refresh, enabled) {
        sdk = HealthConnectClient.getSdkStatus(context)
        missing = if (sdk == HealthConnectClient.SDK_AVAILABLE) {
            runCatching {
                HealthConnectBridge.PERMISSIONS - HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
            }.getOrDefault(HealthConnectBridge.PERMISSIONS)
        } else {
            emptySet()
        }
    }

    AppCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTextLarge(text = "Health Connect")
                Switch(checked = enabled, onCheckedChange = { on ->
                    enabled = on
                    scope.launch {
                        HealthConnectBridge.setEnabled(context, on)
                        if (on && sdk == HealthConnectClient.SDK_AVAILABLE && missing.isNotEmpty()) {
                            launcher.launch(HealthConnectBridge.PERMISSIONS)
                        }
                        refresh++
                    }
                })
            }
            Text(
                "Writes steps per hour, heart rate, resting heart rate, sleep and workouts after each health read. Write only.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (!enabled) return@Column
            when (sdk) {
                HealthConnectClient.SDK_UNAVAILABLE -> Text("Health Connect is not available on this phone.")
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                    Text("Health Connect needs an update.")
                    TextButton(onClick = {
                        val uri = Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Text("Update") }
                }
                else -> if (missing.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Permission missing (${missing.size} of ${HealthConnectBridge.PERMISSIONS.size})", modifier = Modifier.weight(1f))
                        TextButton(onClick = { launcher.launch(HealthConnectBridge.PERMISSIONS) }) { Text("Allow") }
                    }
                } else {
                    val store = remember(refresh) { context.getSharedPreferences("plugin_${HealthConnectPlugin.ID}", android.content.Context.MODE_PRIVATE) }
                    val at = store.getString(HealthWriter.LAST_WRITE, null)
                    Text(
                        if (at == null) "Nothing written yet" else "Last write ${at.replace('T', ' ')} (${store.getString(HealthWriter.LAST_SUMMARY, "")})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            HealthConnectBridge.writeStored(context)
                            refresh++
                            busy = false
                        }
                    }) { Text(if (busy) "Writing…" else "Write now") }
                }
            }
        }
    }
}
