package id.kasaku.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.ui.theme.MemphisTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ListFilterToolbar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    dateFrom: LocalDate?,
    dateTo: LocalDate?,
    onDateRangeSelected: (LocalDate?, LocalDate?) -> Unit,
    sortNewestFirst: Boolean,
    onToggleSortOrder: () -> Unit,
    sortLabelOverride: String? = null,
    sortHighlighted: Boolean? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val isId = strings.language == AppLanguage.ID
    var showDateRangePicker by remember { mutableStateOf(false) }

    val rangeLabel = when {
        dateFrom != null && dateTo != null ->
            "${dateFrom.dayOfMonth} ${IndonesianFormatters.shortMonthName(dateFrom.month, strings.language)} - " +
                "${dateTo.dayOfMonth} ${IndonesianFormatters.shortMonthName(dateTo.month, strings.language)}"
        dateFrom != null ->
            "${if (isId) "Dari" else "From"} ${dateFrom.dayOfMonth} ${IndonesianFormatters.shortMonthName(dateFrom.month, strings.language)}"
        dateTo != null ->
            "${if (isId) "S/d" else "Until"} ${dateTo.dayOfMonth} ${IndonesianFormatters.shortMonthName(dateTo.month, strings.language)}"
        else -> if (isId) "Semua Tanggal" else "All Dates"
    }

    val sortLabel = sortLabelOverride ?: if (sortNewestFirst) {
        if (isId) "Terbaru" else "Newest"
    } else {
        if (isId) "Terlama" else "Oldest"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(searchPlaceholder) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = memphisTextFieldColors(),
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    TextButton(onClick = { onSearchQueryChange("") }) {
                        Text(
                            text = if (isId) "Hapus" else "Clear",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.mutedInk,
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisChip(
                selected = dateFrom != null || dateTo != null,
                onClick = { showDateRangePicker = true },
                label = rangeLabel,
                selectedColor = colors.periwinkle,
                unselectedColor = colors.surface,
            )
            if (dateFrom != null || dateTo != null) {
                MemphisChip(
                    selected = false,
                    onClick = { onDateRangeSelected(null, null) },
                    label = if (isId) "Reset Tgl" else "Clear Date",
                    unselectedColor = colors.surfaceElevated,
                )
            }
            MemphisChip(
                selected = sortHighlighted ?: !sortNewestFirst,
                onClick = onToggleSortOrder,
                label = sortLabel,
                selectedColor = colors.teal,
                unselectedColor = colors.surface,
            )
        }
    }

    if (showDateRangePicker) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = dateFrom?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialSelectedEndDateMillis = dateTo?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = state.selectedStartDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        val end = state.selectedEndDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        onDateRangeSelected(start, end ?: start)
                        showDateRangePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(strings.actionPick, color = colors.ink, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDateRangeSelected(null, null)
                        showDateRangePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.ink),
                ) {
                    Text(if (isId) "Reset" else "Reset", color = colors.ink)
                }
            },
        ) {
            DateRangePicker(state = state)
        }
    }
}
