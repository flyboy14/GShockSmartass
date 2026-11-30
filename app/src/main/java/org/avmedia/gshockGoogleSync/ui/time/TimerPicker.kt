package org.avmedia.gshockGoogleSync.ui.time

import AppText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.avmedia.gshockGoogleSync.R
import org.avmedia.gshockGoogleSync.ui.common.AppButton


/**
 * [minutesOnly] (DW-H5600, whose timer runs up to 60:00): no hours field; minutes 0 to 60, seconds
 * 0 to 59, 60 minutes only with 00 seconds. The result still goes out as hours / minutes / seconds.
 */
@Composable
fun TimerPicker(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onDismiss: () -> Unit,
    onSubmit: (Int, Int, Int) -> Unit,
    minutesOnly: Boolean = false,
) {
    val maxMinutes = if (minutesOnly) 60 else 59
    // Wheels (minutesOnly): minutes 0..60, seconds 0..59; 60 minutes pulls the seconds to 00.
    var wheelMin by remember { mutableStateOf((hours * 60 + minutes).coerceIn(0, 60)) }
    var wheelSec by remember { mutableStateOf(if (hours * 60 + minutes >= 60) 0 else seconds.coerceIn(0, 59)) }
    var hourInput by remember {
        mutableStateOf(
            TextFieldValue(
                hours.toString()
                    .padStart(2, '0')
            )
        )
    }
    var minuteInput by remember {
        mutableStateOf(
            TextFieldValue(
                (if (minutesOnly) (hours * 60 + minutes).coerceAtMost(60) else minutes).toString().padStart(2, '0')
            )
        )
    }
    var secondInput by remember {
        mutableStateOf(
            TextFieldValue(
                seconds.toString().padStart(2, '0')
            )
        )
    }

    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = {
            AppText(
                text = stringResource(
                    R.string.enter_timer_time
                )
            )
        },
        text = {
            Column {
                if (minutesOnly) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    org.avmedia.gshockGoogleSync.ui.common.WheelPicker(
                        values = (0..60).map { "%02d".format(it) },
                        selected = wheelMin,
                        onSelected = { wheelMin = it; if (it == 60) wheelSec = 0 },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 36.sp),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    org.avmedia.gshockGoogleSync.ui.common.WheelPicker(
                        values = (0..59).map { "%02d".format(it) },
                        selected = wheelSec,
                        onSelected = { wheelSec = if (wheelMin == 60) 0 else it },
                        modifier = Modifier.weight(1f),
                    )
                } else Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    // Hours input
                    if (!minutesOnly) OutlinedTextField(
                        value = hourInput,
                        onValueChange = { input ->
                            if (input.text == "" || (input.text.length <= 2 && input.text.all { it.isDigit() } && input.text.toIntOrNull() in 0..23)) {
                                hourInput = input.copy(
                                    text = input.text,
                                    selection = TextRange(input.text.length)
                                )
                            }
                        },
                        label = { Text(text = "HH") },
                        placeholder = { Text(text = "HH") },
                        singleLine = true,
                        isError = hourInput.text.toIntOrNull() !in 0..23,
                        modifier = Modifier
                            .weight(1f),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    // Larger and centered `:` separator
                    if (!minutesOnly) Text(
                        text = ":",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(horizontal = 2.dp)
                    )

                    // Minutes input
                    OutlinedTextField(
                        value = minuteInput,
                        onValueChange = { input ->
                            if (input.text == "" || (input.text.length <= 2 && input.text.all { it.isDigit() } && input.text.toIntOrNull() in 0..maxMinutes)) {
                                minuteInput = input.copy(
                                    text = input.text,
                                    selection = TextRange(input.text.length)
                                )
                            }
                        },
                        label = { Text(text = "MM") },
                        placeholder = { Text(text = "MM") },
                        singleLine = true,
                        isError = minuteInput.text.toIntOrNull() !in 0..maxMinutes,
                        modifier = Modifier
                            .weight(1f),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    // Larger and centered `:` separator
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(horizontal = 2.dp)
                    )

                    // Seconds input
                    OutlinedTextField(
                        value = secondInput,
                        onValueChange = { input ->
                            if (input.text == "" || (input.text.length <= 2 && input.text.all { it.isDigit() } && input.text.toIntOrNull() in 0..59)) {
                                secondInput = input.copy(
                                    text = input.text,
                                    selection = TextRange(input.text.length)
                                )
                            }
                        },
                        label = { Text(text = "SS") },
                        placeholder = { Text(text = "SS") },
                        singleLine = true,
                        isError = secondInput.text.toIntOrNull() !in 0..59,
                        modifier = Modifier
                            .weight(1f),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        },
        dismissButton = {
            AppButton(
                onClick = onDismiss,
                text = stringResource(
                    id = R.string.cancel
                )
            )
        },
        confirmButton = {
            AppButton(
                text = stringResource(
                    id = R.string.ok
                ),
                onClick = {
                    if (minutesOnly) { onSubmit(wheelMin / 60, wheelMin % 60, wheelSec); return@AppButton }
                    val m = minuteInput.text.toIntOrNull() ?: 0
                    val s = secondInput.text.toIntOrNull() ?: 0
                    if (minutesOnly) onSubmit(m / 60, m % 60, s)
                    else onSubmit(hourInput.text.toIntOrNull() ?: 0, m, s)
                },
                enabled = minutesOnly || secondInput.text.toIntOrNull() in 0..59 && minuteInput.text.toIntOrNull() in 0..maxMinutes &&
                    (minutesOnly || hourInput.text.toIntOrNull() in 0..23) &&
                    // 60:00 is the most: 60 minutes only with 00 seconds
                    !(minutesOnly && minuteInput.text.toIntOrNull() == 60 && (secondInput.text.toIntOrNull() ?: 0) > 0)
            )
        },
    )
}

@Preview
@Composable
fun PreviewTimePickerDialog() {
    TimerPicker(
        hours = 12,
        minutes = 30,
        seconds = 45,
        onDismiss = { /* Preview dismiss action */ },
        onSubmit = { hours, minutes, seconds ->
            // Handle the submitted time in the preview
            println("Submitted time: $hours:$minutes:$seconds")
        }
    )
}

