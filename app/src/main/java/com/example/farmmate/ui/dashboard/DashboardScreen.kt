package com.example.farmmate.ui.dashboard

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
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
import javax.inject.Inject

data class DashboardState(
    val todayMl: Long = 0,
    val todaySalesPaisa: Long = 0,
    val receivedPaisa: Long = 0,
    val outstandingPaisa: Long = 0,
    val activeCustomers: Int = 0,
    val recent: List<DeliveryWithCustomer> = emptyList(),
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    deliveries: DeliveryRepository,
    payments: PaymentRepository,
    customers: CustomerRepository,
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
    val state: StateFlow<DashboardState> = combine(totals, deliveries.observeRecent(8)) { t, recent ->
        t.copy(recent = recent)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DashboardScreen(
    onRecordDelivery: () -> Unit,
    onOpenDelivery: (String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: DashboardViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            FarmTopBar(stringResource(R.string.app_name), actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                }
            })
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Button(onClick = onRecordDelivery, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(R.string.action_record_delivery), style = MaterialTheme.typography.titleMedium)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(stringResource(R.string.dash_today_milk), litres(s.todayMl), Modifier.weight(1f))
                    StatCard(stringResource(R.string.dash_today_sales), rupees(s.todaySalesPaisa), Modifier.weight(1f))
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
                StatCard(stringResource(R.string.dash_active_customers), s.activeCustomers.toString(), Modifier.fillMaxWidth())
            }
            item { Text(stringResource(R.string.dash_recent), style = MaterialTheme.typography.titleLarge) }
            if (s.recent.isEmpty()) {
                item { EmptyText() }
            } else {
                items(s.recent, key = { it.id }) { d -> DeliveryRow(d, onClick = { onOpenDelivery(d.id) }) }
            }
        }
    }
}