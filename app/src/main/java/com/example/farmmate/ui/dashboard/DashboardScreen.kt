package com.example.farmmate.ui.dashboard

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.AppConfig
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
import com.example.farmmate.data.prefs.AppPrefs
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.DeliveryRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.StatCard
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
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** Shown when the farm has data but no recent backup. [daysAgo] is null when there has never been one. */
data class BackupReminder(val daysAgo: Int?)

data class DashboardState(
    val todayMl: Long = 0,
    val todaySalesPaisa: Long = 0,
    val receivedPaisa: Long = 0,
    val outstandingPaisa: Long = 0,
    val activeCustomers: Int = 0,
    val recent: List<DeliveryWithCustomer> = emptyList(),
    val backupReminder: BackupReminder? = null,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    deliveries: DeliveryRepository,
    payments: PaymentRepository,
    customers: CustomerRepository,
    prefs: AppPrefs,
) : ViewModel() {

    // "Today" is fixed when the screen is created; reopening the app after midnight refreshes it.
    @RequiresApi(Build.VERSION_CODES.O)
    private val today = Dates.today().toString()

    @RequiresApi(Build.VERSION_CODES.O)
    private val totals = combine(
        deliveries.observeMlForDate(today),
        deliveries.observeSalesForDate(today),
        payments.observeTotalReceived(),
        deliveries.observeTotalSales(),
        customers.observeActiveCount(),
    ) { ml, sales, received, allSales, active ->
        DashboardState(
            todayMl = ml,
            todaySalesPaisa = sales,
            receivedPaisa = received,
            outstandingPaisa = MoneyCalculator.balancePaisa(allSales, received),
            activeCustomers = active,
        )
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
        combine(
            totals,
            deliveries.observeRecent(8),
            prefs.lastBackupAt
        ) { t, recent, lastBackupAt ->
            t.copy(
                recent = recent,
                backupReminder = reminderFor(t.activeCustomers > 0, lastBackupAt)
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
    vm: DashboardViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            FarmTopBar(stringResource(R.string.app_name), actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.settings_title)
                    )
                }
            })
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            s.backupReminder?.let { reminder ->
                item {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.backup_reminder_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (reminder.daysAgo == null) {
                                    stringResource(R.string.backup_reminder_never)
                                } else {
                                    stringResource(R.string.backup_reminder_old, reminder.daysAgo)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            OutlinedButton(onClick = onOpenSettings) {
                                Text(stringResource(R.string.backup_reminder_action))
                            }
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = onRecordDelivery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(
                        stringResource(R.string.action_record_delivery),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = onQuickRecord,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text(
                        stringResource(R.string.action_quick_round),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        stringResource(R.string.dash_today_milk),
                        litres(s.todayMl),
                        Modifier.weight(1f)
                    )
                    StatCard(
                        stringResource(R.string.dash_today_sales),
                        rupees(s.todaySalesPaisa),
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        stringResource(R.string.dash_received), rupees(s.receivedPaisa),
                        Modifier.weight(1f), MaterialTheme.colorScheme.amountPaid,
                    )
                    StatCard(
                        stringResource(R.string.dash_outstanding), rupees(s.outstandingPaisa),
                        Modifier.weight(1f), MaterialTheme.colorScheme.amountDue,
                    )
                }
            }
            item {
                StatCard(
                    stringResource(R.string.dash_active_customers),
                    s.activeCustomers.toString(),
                    Modifier.fillMaxWidth()
                )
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