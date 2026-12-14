package com.example.farmmate.ui.reports

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.CustomerBalanceRow
import com.example.farmmate.data.local.dao.DaySummaryRow
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.BarChart
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.StatCard
import com.example.farmmate.ui.components.dualDate
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ReportState(
    val daily: List<DaySummaryRow> = emptyList(),
    val receivedPaisa: Long = 0,
    val balances: List<CustomerBalanceRow> = emptyList(),
) {
    val totalMl: Long get() = daily.sumOf { it.totalMl }
    val salesPaisa: Long get() = daily.sumOf { it.salesPaisa }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportsViewModel @Inject constructor(
    deliveries: DeliveryRepository,
    payments: PaymentRepository,
    customerRepo: CustomerRepository,
) : ViewModel() {

    val days = MutableStateFlow(7)
    val customerId = MutableStateFlow<String?>(null)

    val customers: StateFlow<List<CustomerEntity>> =
        customerRepo.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @RequiresApi(Build.VERSION_CODES.O)
    val state: StateFlow<ReportState> = combine(days, customerId) { d, c -> d to c }
        .flatMapLatest { (d, c) ->
            val to = Dates.today()
            val from = to.minusDays(d - 1L)
            combine(
                deliveries.observeDailySummary(from.toString(), to.toString(), c),
                payments.observeReceivedBetween(from.toString(), to.toString(), c),
                deliveries.observeCustomerBalances(),
            ) { daily, received, balances ->
                ReportState(
                    daily,
                    received,
                    if (c == null) balances else balances.filter { it.customerId == c })
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportState())
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ReportsScreen(vm: ReportsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val selected by vm.customerId.collectAsStateWithLifecycle()

    Scaffold(topBar = { FarmTopBar(stringResource(R.string.nav_reports)) }) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ChipRow(
                    items = listOf(7, 30, 90),
                    selected = days,
                    label = {
                        stringResource(
                            when (it) {
                                7 -> R.string.report_range_7
                                30 -> R.string.report_range_30
                                else -> R.string.report_range_90
                            }
                        )
                    },
                    onSelect = { vm.days.value = it },
                )
            }
            item {
                ChipRow(
                    items = listOf<CustomerEntity?>(null) + customers,
                    selected = customers.firstOrNull { it.id == selected },
                    label = { it?.name ?: stringResource(R.string.label_all) },
                    onSelect = { vm.customerId.value = it?.id },
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        stringResource(R.string.report_total_milk),
                        litres(s.totalMl),
                        Modifier.weight(1f)
                    )
                    StatCard(
                        stringResource(R.string.label_sales),
                        rupees(s.salesPaisa),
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
                        stringResource(R.string.report_total_unpaid),
                        rupees(s.balances.sumOf {
                            MoneyCalculator.balancePaisa(
                                it.salesPaisa,
                                it.paidPaisa
                            )
                        }),
                        Modifier.weight(1f),
                        MaterialTheme.colorScheme.amountDue,
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.report_daily),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            if (s.daily.isEmpty()) {
                item { EmptyText() }
            } else {
                item { BarChart(s.daily.map { it.day.takeLast(5) to it.salesPaisa }) }
                items(s.daily.reversed(), key = { it.day }) { d ->
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
                        Text(dualDate(d.day), style = MaterialTheme.typography.bodyMedium)
                        Text("${litres(d.totalMl)} · ${rupees(d.salesPaisa)}")
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.report_balances),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            items(s.balances, key = { it.customerId }) { b ->
                Card(Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                        Text(
                            b.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("${stringResource(R.string.label_sales)}: ${rupees(b.salesPaisa)}")
                        Text("${stringResource(R.string.label_paid)}: ${rupees(b.paidPaisa)}")
                        Text(
                            "${stringResource(R.string.payment_balance)}: ${
                                rupees(
                                    MoneyCalculator.balancePaisa(
                                        b.salesPaisa,
                                        b.paidPaisa
                                    )
                                )
                            }",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}