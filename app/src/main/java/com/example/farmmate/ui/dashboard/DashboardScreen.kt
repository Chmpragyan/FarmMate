package com.example.farmmate.ui.dashboard

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.AppConfig
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.DaySummaryRow
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
import com.example.farmmate.data.local.dao.SyncQueueDao
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.prefs.AppPrefs
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.FarmRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.BarChart
import com.example.farmmate.ui.components.DeliveryRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class BackupReminder(val daysAgo: Int?)

data class DashboardState(
    val todayMl: Long = 0,
    val morningMl: Long = 0,
    val morningCount: Int = 0,
    val eveningMl: Long = 0,
    val eveningCount: Int = 0,
    val todaySalesPaisa: Long = 0,
    val receivedPaisa: Long = 0,
    val outstandingPaisa: Long = 0,
    val pendingCount: Int = 0,
    val recent: List<DeliveryWithCustomer> = emptyList(),
    val weeklySummary: List<DaySummaryRow> = emptyList(),
    val backupReminder: BackupReminder? = null,
    val farmName: String = "DairyMate",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    deliveries: DeliveryRepository,
    payments: PaymentRepository,
    customers: CustomerRepository,
    farms: FarmRepository,
    prefs: AppPrefs,
    syncQueue: SyncQueueDao,
) : ViewModel() {

    @RequiresApi(Build.VERSION_CODES.O)
    private val dateTicker = flow {
        while (true) {
            emit(Dates.today())
            delay(30_000)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun reminderFor(hasData: Boolean, lastBackupAt: Long?): BackupReminder? {
        if (!hasData) return null
        if (lastBackupAt == null) return BackupReminder(null)
        val last = Instant.ofEpochMilli(lastBackupAt).atZone(Dates.zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(last, Dates.today()).toInt()
        return if (days >= AppConfig.BACKUP_REMINDER_DAYS) BackupReminder(days) else null
    }

    @RequiresApi(Build.VERSION_CODES.O)
    val state: StateFlow<DashboardState> =
        dateTicker.flatMapLatest { todayDate ->
            val todayStr = todayDate.toString()
            val weekAgoStr = todayDate.minusDays(6).toString()

            combine(
                deliveries.observeMlForDate(todayStr),
                deliveries.observeSalesForDate(todayStr),
                payments.observeTotalReceived(),
                deliveries.observeTotalSales(),
                deliveries.observeForDatePeriod(todayStr, "MORNING"),
                deliveries.observeForDatePeriod(todayStr, "EVENING"),
                deliveries.observeDailySummary(weekAgoStr, todayStr, null),
                syncQueue.observePendingCount(),
                deliveries.observeRecent(8),
                prefs.lastBackupAt,
                farms.observeFarm()
            ) { values ->
                val todayMl = values[0] as Long
                val todaySales = values[1] as Long
                val received = values[2] as Long
                val allSales = values[3] as Long
                val morningList = values[4] as List<MilkDeliveryEntity>
                val eveningList = values[5] as List<MilkDeliveryEntity>
                val weekly = values[6] as List<DaySummaryRow>
                val pendingCount = values[7] as Int
                val recent = values[8] as List<DeliveryWithCustomer>
                val lastBackupAt = values[9] as Long?
                val farm = values[10] as FarmEntity?

                val morningMl = morningList.sumOf { it.quantityMl.toLong() }
                val eveningMl = eveningList.sumOf { it.quantityMl.toLong() }

                DashboardState(
                    todayMl = todayMl,
                    morningMl = morningMl,
                    morningCount = morningList.size,
                    eveningMl = eveningMl,
                    eveningCount = eveningList.size,
                    todaySalesPaisa = todaySales,
                    receivedPaisa = received,
                    outstandingPaisa = MoneyCalculator.balancePaisa(allSales, received),
                    pendingCount = pendingCount,
                    recent = recent,
                    weeklySummary = weekly,
                    backupReminder = reminderFor(recent.isNotEmpty(), lastBackupAt),
                    farmName = farm?.name?.takeIf { it.isNotBlank() } ?: "DairyMate"
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DashboardScreen(
    onRecordDelivery: () -> Unit,
    onQuickRecord: () -> Unit,
    onOpenDelivery: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onAddCustomer: () -> Unit,
    onRecordPayment: () -> Unit,
    onOpenReports: () -> Unit,
    vm: DashboardViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            FarmTopBar(
                title = s.farmName,
                actions = {
                    if (s.pendingCount > 0) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = "${s.pendingCount} ${stringResource(R.string.dash_pending)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LanguageSelectorAction()
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings_title)
                        )
                    }
                }
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Farm Overview Hero Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "☀️", fontSize = 16.sp)
                            Text(
                                text = stringResource(R.string.home_farm_overview),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.9f),
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_farm_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                        Text(
                            text = stringResource(R.string.home_farm_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onRecordDelivery,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(
                                    text = stringResource(R.string.home_add_milk),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onRecordPayment,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(
                                    text = stringResource(R.string.home_record_payment),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Today's Summary Header & Badge
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_todays_summary),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                            )
                            Text(
                                text = stringResource(R.string.home_badge_today),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Today's Summary Metric Cards (2x2 Grid)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportMetricCard(
                        title = stringResource(R.string.home_milk_today),
                        value = litres(s.todayMl),
                        subtitle = stringResource(R.string.home_milk_today_sub),
                        icon = { Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        modifier = Modifier.weight(1f)
                    )
                    ReportMetricCard(
                        title = stringResource(R.string.home_sales_today),
                        value = rupees(s.todaySalesPaisa),
                        subtitle = stringResource(R.string.report_from_deliveries),
                        icon = { Icon(Icons.Filled.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportMetricCard(
                        title = stringResource(R.string.dash_received),
                        value = rupees(s.receivedPaisa),
                        subtitle = stringResource(R.string.home_collected_today),
                        icon = { Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.weight(1f),
                        valueColor = MaterialTheme.colorScheme.amountPaid
                    )
                    ReportMetricCard(
                        title = stringResource(R.string.dash_outstanding),
                        value = rupees(s.outstandingPaisa),
                        subtitle = stringResource(R.string.home_due_today),
                        icon = { Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        modifier = Modifier.weight(1f),
                        valueColor = MaterialTheme.colorScheme.amountDue
                    )
                }
            }

            // Milk Collection Trend Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.report_collection_trend),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.report_collection_trend_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (s.weeklySummary.isEmpty()) {
                            EmptyText()
                        } else {
                            BarChart(s.weeklySummary.map { it.day.takeLast(5) to it.salesPaisa })
                        }
                    }
                }
            }

            // Shift Breakdown Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.home_shift_breakdown),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.home_shift_breakdown_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Morning Shift Row
                        ShiftRow(
                            title = stringResource(R.string.home_morning_shift),
                            subtitle = stringResource(R.string.home_entries, s.morningCount),
                            value = litres(s.morningMl),
                            progress = if (s.todayMl > 0) s.morningMl.toFloat() / s.todayMl else 0f,
                            isMorning = true
                        )

                        // Evening Shift Row
                        ShiftRow(
                            title = stringResource(R.string.home_evening_shift),
                            subtitle = stringResource(R.string.home_entries, s.eveningCount),
                            value = litres(s.eveningMl),
                            progress = if (s.todayMl > 0) s.eveningMl.toFloat() / s.todayMl else 0f,
                            isMorning = false
                        )

                        // Total Collection Footer Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.home_total_collection),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = litres(s.todayMl),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Recent Activity Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.home_recent_activity),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.home_recent_activity_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onOpenReports) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.home_view_reports),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (s.recent.isEmpty()) {
                item { EmptyText() }
            } else {
                items(s.recent, key = { it.id }) { d ->
                    DeliveryRow(
                        d,
                        onClick = { onOpenDelivery(d.id) })
                }
            }
        }
    }
}

@Composable
fun ShiftRow(
    title: String,
    subtitle: String,
    value: String,
    progress: Float,
    isMorning: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            if (isMorning) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.shapes.extraSmall
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = if (isMorning) "☀️" else "🌙", fontSize = 14.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = if (isMorning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun LanguageSelectorAction() {
    var expanded by remember { mutableStateOf(false) }
    val currentLang = AppCompatDelegate.getApplicationLocales()[0]?.language ?: "en"
    val langLabel = if (currentLang == "ne") "नेपाली" else "English"

    Box {
        Card(
            onClick = { expanded = true },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = MaterialTheme.shapes.small,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = langLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_lang_en)) },
                onClick = {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                    expanded = false
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_lang_ne)) },
                onClick = {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ne"))
                    expanded = false
                }
            )
        }
    }
}

@Composable
fun ReportMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (valueColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
