package com.example.farmmate.ui.deliveries

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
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
import com.example.farmmate.ui.components.ConfirmDialog
import com.example.farmmate.ui.components.DateField
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.periodLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@RequiresApi(Build.VERSION_CODES.O)
data class DeliveryEntryState(
    val customers: List<CustomerEntity> = emptyList(),
    val customerId: String? = null,
    val date: LocalDate = Dates.today(),
    val period: String = Dates.defaultPeriod(),
    val qtyText: String = "",
    val priceText: String = "",
    val notes: String = "",
    val isEdit: Boolean = false,
    /** Non-null while asking the user to confirm a possible duplicate (litres already recorded, in ml). */
    val duplicateMl: Long? = null,
    val invalid: Boolean = false,
    val saved: Boolean = false,
) {
    private val ml: Int? get() = MoneyCalculator.parseLitresToMl(qtyText)
    private val pricePaisa: Long? get() = MoneyCalculator.parseRupeesToPaisa(priceText)

    val totalPaisa: Long
        get() {
            val q = ml ?: return 0
            val p = pricePaisa ?: return 0
            return if (p <= Int.MAX_VALUE) MoneyCalculator.deliveryTotalPaisa(q, p.toInt()) else 0
        }
}

@RequiresApi(Build.VERSION_CODES.O)
@HiltViewModel
class DeliveryEntryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val customers: CustomerRepository,
    private val deliveries: DeliveryRepository,
    private val farms: FarmRepository,
) : ViewModel() {

    private val editId: String? = savedState["id"]
    private val _state = MutableStateFlow(DeliveryEntryState(isEdit = editId != null))
    val state: StateFlow<DeliveryEntryState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // When editing, the delivery's customer may since have been deactivated, so list everyone.
            val source = if (editId != null) customers.observeAll() else customers.observeActive()
            source.collect { list -> _state.update { it.copy(customers = list) } }
        }
        if (editId != null) {
            viewModelScope.launch {
                deliveries.get(editId)?.let { d ->
                    _state.update {
                        it.copy(
                            customerId = d.customerId,
                            date = LocalDate.parse(d.deliveryDate),
                            period = d.period,
                            qtyText = MoneyCalculator.formatLitres(d.quantityMl.toLong()),
                            // The price stored on the delivery, not the customer's current price.
                            priceText = MoneyCalculator.formatRupeesPlain(d.pricePaisaPerLitre.toLong()),
                            notes = d.notes.orEmpty(),
                        )
                    }
                }
            }
        }
    }

    fun selectCustomer(c: CustomerEntity) = _state.update {
        it.copy(
            customerId = c.id,
            qtyText = if (c.defaultQtyMl > 0) MoneyCalculator.formatLitres(c.defaultQtyMl.toLong()) else it.qtyText,
            priceText = MoneyCalculator.formatRupeesPlain(c.pricePaisaPerLitre.toLong()),
            invalid = false,
        )
    }

    fun setDate(d: LocalDate) = _state.update { it.copy(date = d) }
    fun setPeriod(p: String) = _state.update { it.copy(period = p) }
    fun setQty(t: String) = _state.update { it.copy(qtyText = t, invalid = false) }
    fun setPrice(t: String) = _state.update { it.copy(priceText = t, invalid = false) }
    fun setNotes(t: String) = _state.update { it.copy(notes = t) }
    fun dismissDuplicate() = _state.update { it.copy(duplicateMl = null) }

    // Remembers whether "Save and add next" triggered the duplicate dialog, so confirming keeps that choice.
    private var pendingNext = false
    fun confirmDuplicate() = save(next = pendingNext, confirmedDuplicate = true)

    fun addQty(extraMl: Int) = _state.update {
        val current = MoneyCalculator.parseLitresToMl(it.qtyText) ?: 0
        it.copy(
            qtyText = MoneyCalculator.formatLitres((current + extraMl).toLong()),
            invalid = false
        )
    }

    /** @param next when true, stay on the screen and clear it for the next customer (fast daily entry). */
    fun save(next: Boolean = false, confirmedDuplicate: Boolean = false) {
        viewModelScope.launch {
            val s = _state.value
            val ml = MoneyCalculator.parseLitresToMl(s.qtyText)
            val price = MoneyCalculator.parseRupeesToPaisa(s.priceText)
                ?: s.customers.firstOrNull { it.id == s.customerId }?.pricePaisaPerLitre?.toLong()
                ?: 5000L
            val cid = s.customerId
            if (cid == null || ml == null || price > Int.MAX_VALUE) {
                _state.update { it.copy(invalid = true) }
                return@launch
            }
            // Soft duplicate warning: a second delivery in the same period is allowed, but confirm first.
            if (!s.isEdit && !confirmedDuplicate) {
                val existing = deliveries.existingMl(cid, s.date.toString(), s.period)
                if (existing > 0) {
                    pendingNext = next
                    _state.update { it.copy(duplicateMl = existing) }
                    return@launch
                }
            }
            deliveries.save(
                id = editId,
                farmId = farms.ensureFarm().id,
                customerId = cid,
                date = s.date.toString(),
                period = s.period,
                quantityMl = ml,
                pricePaisaPerLitre = price.toInt(),
                notes = s.notes,
            )
            if (next) {
                _state.update {
                    it.copy(
                        customerId = null,
                        qtyText = "",
                        priceText = "",
                        notes = "",
                        duplicateMl = null,
                        invalid = false
                    )
                }
            } else {
                _state.update { it.copy(saved = true, duplicateMl = null) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DeliveryEntryScreen(onDone: () -> Unit, vm: DeliveryEntryViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.saved) { if (s.saved) onDone() }

    var customerExpanded by remember { mutableStateOf(false) }
    var shiftExpanded by remember { mutableStateOf(false) }

    val selectedCustomerName = s.customers.firstOrNull { it.id == s.customerId }?.name ?: ""

    Scaffold(
        topBar = {
            FarmTopBar(
                stringResource(if (s.isEdit) R.string.delivery_edit_title else R.string.delivery_add_title),
                onBack = onDone,
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.delivery_add_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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
                    label = { Text(stringResource(R.string.delivery_customer)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                ExposedDropdownMenu(
                    expanded = customerExpanded,
                    onDismissRequest = { customerExpanded = false }
                ) {
                    s.customers.forEach { customer ->
                        DropdownMenuItem(
                            text = { Text(customer.name) },
                            onClick = {
                                vm.selectCustomer(customer)
                                customerExpanded = false
                            }
                        )
                    }
                }
            }

            // Delivery Date
            DateField(
                stringResource(R.string.delivery_date),
                s.date,
                vm::setDate,
                Modifier.fillMaxWidth()
            )

            // Shift Dropdown
            ExposedDropdownMenuBox(
                expanded = shiftExpanded,
                onExpandedChange = { shiftExpanded = !shiftExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = periodLabel(s.period),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.delivery_shift_title)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = shiftExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                ExposedDropdownMenu(
                    expanded = shiftExpanded,
                    onDismissRequest = { shiftExpanded = false }
                ) {
                    listOf("MORNING", "EVENING").forEach { p ->
                        DropdownMenuItem(
                            text = { Text(periodLabel(p)) },
                            onClick = {
                                vm.setPeriod(p)
                                shiftExpanded = false
                            }
                        )
                    }
                }
            }

            // Quantity (litres)
            OutlinedTextField(
                value = s.qtyText,
                onValueChange = vm::setQty,
                label = { Text(stringResource(R.string.delivery_quantity)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            )

            // Time Field
            OutlinedTextField(
                value = "06:00 AM",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.delivery_time_label)) },
                trailingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            )

            if (s.invalid) {
                Text(
                    stringResource(R.string.error_invalid),
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Bottom Buttons (Cancel & Save Delivery)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { vm.save() },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_save_delivery))
                }
            }
        }
    }

    s.duplicateMl?.let { existing ->
        ConfirmDialog(
            message = stringResource(R.string.delivery_duplicate_warning, litres(existing)),
            confirmLabel = stringResource(R.string.action_add_anyway),
            onConfirm = vm::confirmDuplicate,
            onDismiss = vm::dismissDuplicate,
        )
    }
}
