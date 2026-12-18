package com.example.farmmate.ui.quick

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.data.repository.FarmRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.ConfirmDialog
import com.example.farmmate.ui.components.DateField
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.periodLabel
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject

/** One customer in the quick-record list for the chosen date and period. */
data class QuickRow(
    val customer: CustomerEntity,
    /** Quantity that will be recorded when Record is tapped (usual quantity, or as adjusted with -/+). */
    val qtyMl: Int,
    /** Millilitres already recorded for this customer on this date and period; 0 if none. */
    val recordedMl: Long,
    /** A delivery to open for editing when the row is already recorded. */
    val recordedId: String?,
) {
    val isRecorded: Boolean get() = recordedMl > 0
    val totalPaisa: Long get() = MoneyCalculator.deliveryTotalPaisa(qtyMl, customer.pricePaisaPerLitre)
}

data class QuickUi(val date: LocalDate, val period: String, val rows: List<QuickRow>) {
    val remaining: List<QuickRow> get() = rows.filter { !it.isRecorded && it.qtyMl > 0 }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuickRecordViewModel @Inject constructor(
    customers: CustomerRepository,
    private val deliveries: DeliveryRepository,
    private val farms: FarmRepository,
) : ViewModel() {

    @RequiresApi(Build.VERSION_CODES.O)
    private val date = MutableStateFlow(Dates.today())
    @RequiresApi(Build.VERSION_CODES.O)
    private val period = MutableStateFlow(Dates.defaultPeriod())

    /** Quantities the user adjusted with -/+ before recording, keyed by customer id. */
    private val adjusted = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Makes "check for an existing delivery, then save" one step, so a double tap cannot record twice. */
    private val saveLock = Mutex()

    @RequiresApi(Build.VERSION_CODES.O)
    private val recorded = combine(date, period) { d, p -> d to p }
        .flatMapLatest { (d, p) -> deliveries.observeForDatePeriod(d.toString(), p) }

    @RequiresApi(Build.VERSION_CODES.O)
    val ui: StateFlow<QuickUi> = combine(date, period, customers.observeActive(), recorded, adjusted) { d, p, active, done, adj ->
        val byCustomer = done.groupBy { it.customerId }
        val rows = active
            .filter { c -> c.deliverySchedule == p || c.deliverySchedule == "BOTH" || byCustomer.containsKey(c.id) }
            .map { c ->
                val existing = byCustomer[c.id].orEmpty()
                QuickRow(
                    customer = c,
                    qtyMl = adj[c.id] ?: c.defaultQtyMl,
                    recordedMl = existing.sumOf { it.quantityMl.toLong() },
                    recordedId = existing.firstOrNull()?.id,
                )
            }
        QuickUi(d, p, rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickUi(Dates.today(), Dates.defaultPeriod(), emptyList()))

    @RequiresApi(Build.VERSION_CODES.O)
    fun setDate(d: LocalDate) {
        date.value = d
        adjusted.value = emptyMap()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun setPeriod(p: String) {
        period.value = p
        adjusted.value = emptyMap()
    }

    fun adjust(row: QuickRow, deltaMl: Int) {
        adjusted.update { it + (row.customer.id to (row.qtyMl + deltaMl).coerceAtLeast(0)) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun record(row: QuickRow) {
        viewModelScope.launch { recordOne(row.customer, row.qtyMl) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun recordAllRemaining() {
        viewModelScope.launch {
            ui.value.remaining.forEach { recordOne(it.customer, it.qtyMl) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun recordOne(customer: CustomerEntity, qtyMl: Int) {
        if (qtyMl <= 0) return
        saveLock.withLock {
            val d = date.value.toString()
            val p = period.value
            // Never add a second delivery from this screen. A genuine second delivery in the same
            // period is entered on the normal delivery form, which asks for confirmation.
            if (deliveries.existingMl(customer.id, d, p) > 0) return
            deliveries.save(
                id = null,
                farmId = farms.ensureFarm().id,
                customerId = customer.id,
                date = d,
                period = p,
                quantityMl = qtyMl,
                pricePaisaPerLitre = customer.pricePaisaPerLitre,
                notes = null,
            )
            adjusted.update { it - customer.id }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun QuickRecordScreen(
    onBack: () -> Unit,
    onEditDelivery: (String) -> Unit,
    vm: QuickRecordViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf(false) }

    Scaffold(topBar = { FarmTopBar(stringResource(R.string.action_quick_round), onBack = onBack) }) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(stringResource(R.string.quick_hint), style = MaterialTheme.typography.bodyMedium) }
            item { DateField(stringResource(R.string.delivery_date), ui.date, vm::setDate, Modifier.fillMaxWidth()) }
            item {
                ChipRow(
                    items = listOf("MORNING", "EVENING"),
                    selected = ui.period,
                    label = { periodLabel(it) },
                    onSelect = vm::setPeriod,
                )
            }

            val remaining = ui.remaining
            if (remaining.isNotEmpty()) {
                item {
                    Button(onClick = { confirmAll = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${stringResource(R.string.quick_record_all)} (${remaining.size})")
                    }
                }
            }

            if (ui.rows.isEmpty()) {
                item { Text(stringResource(R.string.quick_empty), style = MaterialTheme.typography.bodyLarge) }
            } else {
                if (remaining.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.quick_all_done),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.amountPaid,
                        )
                    }
                }
                items(ui.rows, key = { it.customer.id }) { row ->
                    QuickRowCard(row, vm, onEditDelivery)
                }
            }
        }
    }

    if (confirmAll) {
        ConfirmDialog(
            message = stringResource(R.string.quick_record_all_confirm, ui.remaining.size),
            confirmLabel = stringResource(R.string.quick_record),
            onConfirm = { confirmAll = false; vm.recordAllRemaining() },
            onDismiss = { confirmAll = false },
        )
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun QuickRowCard(row: QuickRow, vm: QuickRecordViewModel, onEditDelivery: (String) -> Unit) {
    val modifier = if (row.isRecorded && row.recordedId != null) {
        Modifier.fillMaxWidth().clickable { onEditDelivery(row.recordedId) }
    } else {
        Modifier.fillMaxWidth()
    }
    Card(modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                row.customer.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.isRecorded) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.amountPaid)
                    Text(
                        "${stringResource(R.string.quick_recorded)}: ${litres(row.recordedMl)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.amountPaid,
                    )
                }
            } else {
                Text(
                    "${litres(row.qtyMl.toLong())} × ${rupees(row.customer.pricePaisaPerLitre.toLong())} = ${rupees(row.totalPaisa)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { vm.adjust(row, -500) }, enabled = row.qtyMl > 0) {
                        Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.quick_decrease))
                    }
                    OutlinedButton(onClick = { vm.adjust(row, 500) }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.quick_increase))
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { vm.record(row) }, enabled = row.qtyMl > 0) {
                        Text(stringResource(R.string.quick_record))
                    }
                }
            }
        }
    }
}