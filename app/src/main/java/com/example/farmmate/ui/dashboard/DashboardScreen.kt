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
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
import com.example.farmmate.data.local.dao.SyncQueueDao
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.prefs.AppPrefs
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.FarmRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.DeliveryRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

data class BackupReminder(val daysAgo: Int?)

data class DashboardState(
    val todayMl: Long = 0,
    val yesterdayMl: Long = 0,
    val monthlyMl: Long = 0,
    val todaySalesPaisa: Long = 0,
    val receivedPaisa: Long = 0,
    val outstandingPaisa: Long = 0,
    val totalIncomePaisa: Long = 0,
    val totalCustomers: Int = 0,
    val otherCount: Int = 0,
    val pendingCount: Int = 0,
    val recent: List<DeliveryWithCustomer> = emptyList(),
    val backupReminder: BackupReminder? = null,
    val farmName: String = "DairyMate",
)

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
    private val today = Dates.today().toString()

    @RequiresApi(Build.VERSION_CODES.O)
    private val yesterday = Dates.today().minusDays(1).toString()

    @RequiresApi(Build.VERSION_CODES.O)
    private val startOfMonth = Dates.today().withDayOfMonth(1).toString()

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
        combine(
            deliveries.observeMlForDate(today),
            deliveries.observeMlForDate(yesterday),
            deliveries.observeMlBetween(startOfMonth, today),
            deliveries.observeSalesForDate(today),
            payments.observeTotalReceived(),
            deliveries.observeTotalSales(),
            customers.observeActiveCount(),
            deliveries.observeCountForDate(today),
            syncQueue.observePendingCount(),
            deliveries.observeRecent(8),
            prefs.lastBackupAt,
            farms.observeFarm()
        ) { values ->
            val todayMl = values[0] as Long
            val yesterdayMl = values[1] as Long
            val monthlyMl = values[2] as Long
            val todaySales = values[3] as Long
            val received = values[4] as Long
            val allSales = values[5] as Long
            val activeCustomers = values[6] as Int
            val todayDeliveries = values[7] as Int
            val pendingCount = values[8] as Int
            val recent = values[9] as List<DeliveryWithCustomer>
            val lastBackupAt = values[10] as Long?
            val farm = values[11] as FarmEntity?

            DashboardState(
                todayMl = todayMl,
                yesterdayMl = yesterdayMl,
                monthlyMl = monthlyMl,
                todaySalesPaisa = todaySales,
                receivedPaisa = received,
                outstandingPaisa = MoneyCalculator.balancePaisa(allSales, received),
                totalIncomePaisa = allSales,
                totalCustomers = activeCustomers,
                otherCount = todayDeliveries,
                pendingCount = pendingCount,
                recent = recent,
                backupReminder = reminderFor(activeCustomers > 0, lastBackupAt),
                farmName = farm?.name?.takeIf { it.isNotBlank() } ?: "DairyMate"
            )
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
    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> stringResource(R.string.greeting_morning)
        hour < 17 -> stringResource(R.string.greeting_afternoon)
        else -> stringResource(R.string.greeting_evening)
    }

    val currentDateStr =
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH))

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Today's Barn, 1 = Farm Stats

    val diffMl = s.todayMl - s.yesterdayMl
    val percent = if (s.yesterdayMl > 0) (diffMl.toDouble() / s.yesterdayMl * 100) else 0.0
    val trendStr = String.format(Locale.US, "%+.1f%%", percent)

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Greeting & Date Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = if (hour < 17) "☀️" else "🌙", fontSize = 20.sp)
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = "$currentDateStr · ${stringResource(R.string.dash_last_updated)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Featured Hero Card: Today's Milk Yield
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    onClick = onRecordDelivery,
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                        .size(28.dp)
                                        .background(
                                            Color.White.copy(alpha = 0.2f),
                                            MaterialTheme.shapes.extraSmall
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.WaterDrop,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.dash_milk_yield),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                            }
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = Color.White
                            )
                        }

                        Text(
                            text = litres(s.todayMl),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = Color.White.copy(
                                        alpha = 0.2f
                                    )
                                ),
                                shape = MaterialTheme.shapes.extraSmall,
                            ) {
                                Text(
                                    text = "$trendStr ${stringResource(R.string.dash_vs_yesterday)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { 1f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                        )
                    }
                }
            }

            // Segmented Tab Toggle: Today's Barn vs Farm Stats
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedTab == 0) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            contentColor = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.dash_barn),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    OutlinedButton(
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedTab == 1) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            contentColor = if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.dash_stats),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            // Metric Cards Grid (2 columns)
            if (selectedTab == 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = stringResource(R.string.dash_total_customers),
                            value = s.totalCustomers.toString(),
                            icon = {
                                Icon(
                                    Icons.Filled.People,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = stringResource(R.string.dash_other),
                            value = s.otherCount.toString(),
                            icon = {
                                Icon(
                                    Icons.Filled.Category,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = stringResource(R.string.dash_today_milk),
                            value = litres(s.todayMl),
                            icon = {
                                Icon(
                                    Icons.Filled.Agriculture,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = stringResource(R.string.dash_monthly_milk),
                            value = litres(s.monthlyMl),
                            icon = {
                                Icon(
                                    Icons.Filled.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = stringResource(R.string.dash_total_income),
                            value = rupees(s.totalIncomePaisa),
                            icon = {
                                Icon(
                                    Icons.Filled.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = stringResource(R.string.dash_total_expenses),
                            value = rupees(0L),
                            icon = {
                                Icon(
                                    Icons.Filled.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = MaterialTheme.colorScheme.error
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = stringResource(R.string.dash_received),
                            value = rupees(s.receivedPaisa),
                            icon = {
                                Icon(
                                    Icons.Filled.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = MaterialTheme.colorScheme.amountPaid
                        )
                        MetricCard(
                            title = stringResource(R.string.dash_outstanding),
                            value = rupees(s.outstandingPaisa),
                            icon = {
                                Icon(
                                    Icons.Filled.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = MaterialTheme.colorScheme.amountDue
                        )
                    }
                }
            }

            // Prominent Record Delivery Action & Quick Actions
            item {
                Button(
                    onClick = onRecordDelivery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        stringResource(R.string.action_record_delivery),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onQuickRecord,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.action_quick_round),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onAddCustomer,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.dash_add_customer),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onRecordPayment,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.dash_record_payment),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item {
                Text(
                    stringResource(R.string.dash_recent),
                    style = MaterialTheme.typography.titleLarge
                )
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
fun MetricCard(
    title: String,
    value: String,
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
            }
        }
    }
}
