package com.example.farmmate.ui.reports

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.CustomerPeriodRow
import com.example.farmmate.data.local.dao.DaySummaryRow
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.ui.components.BarChart
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.customers.CustomerStatementDialog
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
    val rows: List<CustomerPeriodRow> = emptyList(),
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

    val days = MutableStateFlow(30)
    val customerId = MutableStateFlow<String?>(null)

    val customers: StateFlow<List<CustomerEntity>> =
        customerRepo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @RequiresApi(Build.VERSION_CODES.O)
    val state: StateFlow<ReportState> = combine(days, customerId) { d, c -> d to c }
        .flatMapLatest { (d, c) ->
            val to = Dates.today()
            val from = to.minusDays(d - 1L)
            combine(
                deliveries.observeDailySummary(from.toString(), to.toString(), c),
                payments.observeReceivedBetween(from.toString(), to.toString(), c),
                deliveries.observeCustomerPeriodRows(from.toString(), to.toString(), c),
            ) { daily, received, rows ->
                ReportState(daily, received, rows)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportState())
}

@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    onEditCustomer: (String) -> Unit = {},
    vm: ReportsViewModel = hiltViewModel()
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val selectedCustomer by vm.customerId.collectAsStateWithLifecycle()

    var rangeExpanded by remember { mutableStateOf(false) }
    var customerExpanded by remember { mutableStateOf(false) }
    var activeStatementCustomerId by remember { mutableStateOf<String?>(null) }

    val rangeLabel = when (days) {
        7 -> stringResource(R.string.report_range_7)
        30 -> stringResource(R.string.report_range_30)
        else -> stringResource(R.string.report_range_90)
    }

    val selectedCustomerName = customers.firstOrNull { it.id == selectedCustomer }?.name ?: stringResource(R.string.label_all)

    Scaffold(topBar = { FarmTopBar(stringResource(R.string.nav_reports)) }) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Farm Performance Header Card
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
                            stringResource(R.string.report_farm_performance),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(R.string.report_farm_performance_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Range Dropdown
                        ExposedDropdownMenuBox(
                            expanded = rangeExpanded,
                            onExpandedChange = { rangeExpanded = !rangeExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = rangeLabel,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = rangeExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                            )
                            ExposedDropdownMenu(
                                expanded = rangeExpanded,
                                onDismissRequest = { rangeExpanded = false }
                            ) {
                                listOf(7 to R.string.report_range_7, 30 to R.string.report_range_30, 90 to R.string.report_range_90).forEach { (d, res) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(res)) },
                                        onClick = {
                                            vm.days.value = d
                                            rangeExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Customer Dropdown
                        ExposedDropdownMenuBox(
                            expanded = customerExpanded,
                            onExpandedChange = { customerExpanded = !customerExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedCustomerName,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                            )
                            ExposedDropdownMenu(
                                expanded = customerExpanded,
                                onDismissRequest = { customerExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_all)) },
                                    onClick = {
                                        vm.customerId.value = null
                                        customerExpanded = false
                                    }
                                )
                                customers.forEach { cust ->
                                    DropdownMenuItem(
                                        text = { Text(cust.name) },
                                        onClick = {
                                            vm.customerId.value = cust.id
                                            customerExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Summary Metric Cards (2x2 grid)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportMetricCard(
                        title = stringResource(R.string.report_total_milk),
                        value = litres(s.totalMl),
                        subtitle = stringResource(R.string.report_in_selected_period),
                        icon = { Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        modifier = Modifier.weight(1f)
                    )
                    ReportMetricCard(
                        title = stringResource(R.string.label_sales),
                        value = rupees(s.salesPaisa),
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
                        subtitle = stringResource(R.string.report_in_selected_period),
                        icon = { Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.weight(1f),
                        valueColor = MaterialTheme.colorScheme.amountPaid
                    )
                    ReportMetricCard(
                        title = stringResource(R.string.report_total_unpaid),
                        value = rupees(s.rows.sumOf { it.balancePaisa }),
                        subtitle = stringResource(R.string.report_due_today),
                        icon = { Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        modifier = Modifier.weight(1f),
                        valueColor = MaterialTheme.colorScheme.amountDue
                    )
                }
            }

            // Milk Collection Trend Section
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
                            stringResource(R.string.report_collection_trend),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(R.string.report_collection_trend_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (s.daily.isEmpty()) {
                            EmptyText()
                        } else {
                            BarChart(s.daily.map { it.day.takeLast(5) to it.salesPaisa })
                        }
                    }
                }
            }

            // Customer-wise Report Section Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.report_customer_wise),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        stringResource(R.string.report_customer_wise_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (s.rows.isEmpty()) {
                item { EmptyText() }
            } else {
                items(s.rows, key = { it.customerId }) { b ->
                    CustomerReportCard(row = b, onStatement = { activeStatementCustomerId = b.customerId })
                }
            }
        }
    }

    activeStatementCustomerId?.let { cid ->
        CustomerStatementDialog(
            customerId = cid,
            onDismiss = { activeStatementCustomerId = null },
            onEditCustomer = onEditCustomer
        )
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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

@Composable
fun CustomerReportCard(row: CustomerPeriodRow, onStatement: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Grid of 4 attributes (Milk, Sales, Paid, Balance)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.report_milk), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(litres(row.periodMl), style = MaterialTheme.typography.titleMedium)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.label_sales), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupees(row.periodSalesPaisa), style = MaterialTheme.typography.titleMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.report_paid), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupees(row.periodPaidPaisa), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.amountPaid)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.report_balance), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        rupees(row.balancePaisa),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (row.balancePaisa > 0) MaterialTheme.colorScheme.amountDue else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            OutlinedButton(
                onClick = onStatement,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(R.string.statement_title))
            }
        }
    }
}
