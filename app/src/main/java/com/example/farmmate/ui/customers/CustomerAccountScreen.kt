package com.example.farmmate.ui.customers

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.export.PdfStatementWriter
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.Statement
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.StatementRepository
import com.example.farmmate.domain.CalendarMode
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.domain.MonthSpec
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.StatCard
import com.example.farmmate.ui.components.dualDate
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.periodLabel
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.payments.methodLabel
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class AccountUi(
    val customer: CustomerEntity?,
    val month: MonthSpec,
    val monthValid: Boolean,
    val statement: Statement?,
    val balancePaisa: Long,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CustomerAccountViewModel @Inject constructor(
    savedState: SavedStateHandle,
    customers: CustomerRepository,
    deliveries: DeliveryRepository,
    private val statements: StatementRepository,
) : ViewModel() {

    val customerId: String = checkNotNull(savedState.get<String>("id"))

    // Nepali-language users usually keep their registers by Bikram Sambat month, so start there.
    private val startMode: CalendarMode =
        if ((AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language) == "ne") {
            CalendarMode.BS
        } else {
            CalendarMode.AD
        }

    @RequiresApi(Build.VERSION_CODES.O)
    private val month = MutableStateFlow(
        MonthSpec.containing(startMode, Dates.today()) ?: MonthSpec.containing(CalendarMode.AD, Dates.today())!!
    )

    /**
     * Rebuilt whenever the customer, the chosen month, or this customer's sales/payments change,
     * so a delivery recorded elsewhere shows up here immediately.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    val ui: StateFlow<AccountUi?> = combine(
        customers.observe(customerId),
        month,
        deliveries.observeCustomerBalance(customerId),
    ) { customer, m, balance -> Triple(customer, m, balance) }
        .mapLatest { (customer, m, balance) ->
            val range = m.range()
            val statement = if (customer != null && range != null) {
                statements.build(customerId, range.first, range.second)
            } else {
                null
            }
            AccountUi(
                customer = customer,
                month = m,
                monthValid = range != null,
                statement = statement,
                balancePaisa = if (balance == null) 0L else MoneyCalculator.balancePaisa(balance.salesPaisa, balance.paidPaisa),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @RequiresApi(Build.VERSION_CODES.O)
    fun previousMonth() = month.update { it.plusMonths(-1) }
    @RequiresApi(Build.VERSION_CODES.O)
    fun nextMonth() = month.update { it.plusMonths(1) }

    /** Switches calendar while staying on the month that contains the same start date. */
    @RequiresApi(Build.VERSION_CODES.O)
    fun setMode(mode: CalendarMode) {
        val anchor = month.value.range()?.first ?: Dates.today()
        MonthSpec.containing(mode, anchor)?.let { month.value = it }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun monthLabel(m: MonthSpec): String = when (m.mode) {
    CalendarMode.BS -> "${stringArrayResource(R.array.bs_months).getOrElse(m.month - 1) { "" }} ${m.year}"
    CalendarMode.AD -> {
        val locale = LocalConfiguration.current.locales[0]
        "${java.time.Month.of(m.month.coerceIn(1, 12)).getDisplayName(TextStyle.FULL, locale)} ${m.year}"
    }
}

@Composable
private fun SummaryRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CustomerAccountScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onRecordPayment: (String) -> Unit,
    vm: CustomerAccountViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfError by remember { mutableStateOf(false) }
    val state = ui

    Scaffold(
        topBar = {
            FarmTopBar(
                title = state?.customer?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onEdit(vm.customerId) }) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                },
            )
        },
    ) { pad ->
        val customer = state?.customer
        if (state == null || customer == null) {
            // Still loading, or the customer was deleted.
            EmptyText()
            return@Scaffold
        }
        val statement = state.statement

        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(customer.code, style = MaterialTheme.typography.bodyMedium)
                        customer.phone?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        customer.address?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        Text(
                            "${rupees(customer.pricePaisaPerLitre.toLong())} / ${stringResource(R.string.label_litres)}",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            item {
                StatCard(
                    stringResource(R.string.account_total_balance),
                    rupees(state.balancePaisa),
                    Modifier.fillMaxWidth(),
                    if (state.balancePaisa > 0) MaterialTheme.colorScheme.amountDue else MaterialTheme.colorScheme.amountPaid,
                )
            }
            item {
                ChipRow(
                    items = listOf(CalendarMode.AD, CalendarMode.BS),
                    selected = state.month.mode,
                    label = { stringResource(if (it == CalendarMode.BS) R.string.date_tab_bs else R.string.date_tab_ad) },
                    onSelect = vm::setMode,
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::previousMonth) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.statement_prev_month))
                    }
                    Text(
                        monthLabel(state.month),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = vm::nextMonth) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.statement_next_month))
                    }
                }
            }

            if (!state.monthValid || statement == null) {
                item {
                    Text(stringResource(R.string.statement_month_invalid), color = MaterialTheme.colorScheme.error)
                }
            } else {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SummaryRow(stringResource(R.string.statement_opening), rupees(statement.openingPaisa))
                            SummaryRow(stringResource(R.string.statement_milk_supplied), litres(statement.totalMl))
                            SummaryRow(stringResource(R.string.statement_total_sales), rupees(statement.salesPaisa))
                            SummaryRow(stringResource(R.string.statement_total_paid), rupees(statement.paidPaisa))
                            HorizontalDivider()
                            SummaryRow(stringResource(R.string.statement_closing), rupees(statement.closingPaisa), strong = true)
                        }
                    }
                }
                if (statement.isEmpty) {
                    item { Text(stringResource(R.string.statement_none), style = MaterialTheme.typography.bodyLarge) }
                }
                if (statement.deliveries.isNotEmpty()) {
                    item { Text(stringResource(R.string.statement_deliveries), style = MaterialTheme.typography.titleLarge) }
                    items(statement.deliveries, key = { "d" + it.id }) { d ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${dualDate(d.date)} · ${periodLabel(d.period)}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${litres(d.quantityMl.toLong())} × ${rupees(d.pricePaisaPerLitre.toLong())}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Text(rupees(d.totalPaisa), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                if (statement.payments.isNotEmpty()) {
                    item { Text(stringResource(R.string.statement_payments), style = MaterialTheme.typography.titleLarge) }
                    items(statement.payments, key = { "p" + it.id }) { p ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${dualDate(p.date)} · ${methodLabel(p.method)}", style = MaterialTheme.typography.bodyMedium)
                                    p.notes?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                    }
                                }
                                Text(
                                    rupees(p.amountPaisa),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.amountPaid,
                                )
                            }
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            scope.launch {
                                val file = runCatching {
                                    withContext(Dispatchers.IO) { PdfStatementWriter.write(context, statement) }
                                }.getOrNull()
                                if (file == null) {
                                    pdfError = true
                                } else {
                                    pdfError = false
                                    PdfStatementWriter.share(context, file)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Text(stringResource(R.string.statement_share), modifier = Modifier.padding(start = 8.dp))
                    }
                    if (pdfError) {
                        Text(stringResource(R.string.statement_pdf_error), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                OutlinedButton(onClick = { onRecordPayment(vm.customerId) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.payment_record))
                }
            }
        }
    }
}