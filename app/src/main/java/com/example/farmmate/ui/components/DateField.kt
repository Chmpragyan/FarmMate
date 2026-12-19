package com.example.farmmate.ui.components


import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.farmmate.R
import com.example.farmmate.domain.BsCalendar
import com.example.farmmate.domain.BsDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "27 Mangsir 2083" (or Nepali month name), or null when the date is outside the supported BS range. */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun bsText(date: LocalDate): String? {
    val bs = BsCalendar.fromAd(date) ?: return null
    val months = stringArrayResource(R.array.bs_months)
    return "${bs.day} ${months[bs.month - 1]} ${bs.year}"
}

/** "2026-12-13 · 27 Mangsir 2083" for a stored ISO date. Falls back to the ISO date alone. */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun dualDate(iso: String): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val bs = bsText(date) ?: return iso
    return "$iso · $bs"
}

/** "27 Mangsir 2083" for a stored ISO date. Falls back to the ISO date alone if outside BS range. */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun bsDate(iso: String): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    return bsText(date) ?: iso
}

/**
 * Date field styled as an OutlinedTextField with a calendar icon matching modern design guidelines.
 */
@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: LocalDate,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var show by remember { mutableStateOf(false) }
    val formatted = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.ENGLISH).format(date)
    val bs = bsText(date)
    val displayValue = if (bs != null) "$formatted · $bs" else formatted

    OutlinedTextField(
        value = displayValue,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { show = true }) {
                Icon(Icons.Filled.DateRange, contentDescription = null)
            }
        },
        modifier = modifier.clickable { show = true },
        shape = MaterialTheme.shapes.medium,
    )

    if (show) {
        var useBs by remember { mutableStateOf(false) }
        var bsError by remember { mutableStateOf(false) }
        val initialBs = remember(date) { BsCalendar.fromAd(date) }
        var yearText by remember { mutableStateOf((initialBs?.year ?: 2080).toString()) }
        var monthIndex by remember { mutableIntStateOf((initialBs?.month ?: 1)) }
        var dayText by remember { mutableStateOf((initialBs?.day ?: 1).toString()) }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        val months = stringArrayResource(R.array.bs_months)

        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    if (!useBs) {
                        pickerState.selectedDateMillis?.let {
                            onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        show = false
                    } else {
                        val converted = BsCalendar.toAd(
                            BsDate(
                                yearText.toIntOrNull() ?: 0,
                                monthIndex,
                                dayText.toIntOrNull() ?: 0
                            )
                        )
                        if (converted == null) {
                            bsError = true
                        } else {
                            onChange(converted)
                            show = false
                        }
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    show = false
                }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                ChipRow(
                    items = listOf(false, true),
                    selected = useBs,
                    label = { stringResource(if (it) R.string.date_tab_bs else R.string.date_tab_ad) },
                    onSelect = { useBs = it; bsError = false },
                )
                if (!useBs) {
                    DatePicker(state = pickerState)
                } else {
                    Column(
                        Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = yearText,
                                onValueChange = {
                                    yearText = it.filter(Char::isDigit).take(4); bsError = false
                                },
                                label = { Text(stringResource(R.string.date_bs_year)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = dayText,
                                onValueChange = {
                                    dayText = it.filter(Char::isDigit).take(2); bsError = false
                                },
                                label = { Text(stringResource(R.string.date_bs_day)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            stringResource(R.string.date_bs_month),
                            style = MaterialTheme.typography.titleMedium
                        )
                        ChipRow(
                            items = (1..12).toList(),
                            selected = monthIndex,
                            label = { months[it - 1] },
                            onSelect = { monthIndex = it; bsError = false },
                        )
                        val preview = BsCalendar.toAd(
                            BsDate(
                                yearText.toIntOrNull() ?: 0,
                                monthIndex,
                                dayText.toIntOrNull() ?: 0
                            )
                        )
                        Text(
                            preview?.toString() ?: stringResource(R.string.date_bs_invalid),
                            color = if (preview == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
