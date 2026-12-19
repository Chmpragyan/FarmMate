package com.example.farmmate.ui.customers


import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import com.example.farmmate.data.repository.FarmRepository
import com.example.farmmate.data.repository.SaveResult
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.ConfirmDialog
import com.example.farmmate.ui.components.FarmTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class CustomerFormState(
    val code: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val qtyText: String = "",
    val priceText: String = "",
    val schedule: String = "MORNING",
    val billing: String = "MONTHLY",
    val active: Boolean = true,
    val notes: String = "",
    val isEdit: Boolean = false,
    val invalid: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
)

@HiltViewModel
class CustomerEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val customers: CustomerRepository,
    private val farms: FarmRepository,
) : ViewModel() {

    private val editId: String? = savedState["id"]
    private val id: String = editId ?: UUID.randomUUID().toString()
    private val _state = MutableStateFlow(CustomerFormState(isEdit = editId != null))
    val state: StateFlow<CustomerFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val farm = farms.ensureFarm()
            if (editId != null) {
                customers.get(editId)?.let { c ->
                    _state.update {
                        it.copy(
                            code = c.code,
                            name = c.name,
                            phone = c.phone.orEmpty(),
                            address = c.address.orEmpty(),
                            qtyText = if (c.defaultQtyMl > 0) MoneyCalculator.formatLitres(c.defaultQtyMl.toLong()) else "",
                            priceText = MoneyCalculator.formatRupeesPlain(c.pricePaisaPerLitre.toLong()),
                            schedule = c.deliverySchedule,
                            billing = c.billingCycle,
                            active = c.status == "ACTIVE",
                            notes = c.notes.orEmpty(),
                        )
                    }
                }
            } else {
                _state.update {
                    it.copy(
                        code = customers.nextCode(farm.id),
                        priceText = if (farm.defaultPricePaisa > 0) MoneyCalculator.formatRupeesPlain(
                            farm.defaultPricePaisa.toLong()
                        ) else "",
                    )
                }
            }
        }
    }

    fun update(block: (CustomerFormState) -> CustomerFormState) =
        _state.update { block(it).copy(invalid = false) }

    @RequiresApi(Build.VERSION_CODES.O)
    fun save() {
        viewModelScope.launch {
            val s = _state.value
            val price = MoneyCalculator.parseRupeesToPaisa(s.priceText)
            val qtyMl = if (s.qtyText.isBlank()) 0 else MoneyCalculator.parseLitresToMl(s.qtyText)
            if (s.name.isBlank() || price == null || price > Int.MAX_VALUE || qtyMl == null) {
                _state.update { it.copy(invalid = true) }
                return@launch
            }
            val farm = farms.ensureFarm()
            val result = customers.save(
                CustomerEntity(
                    id = id, farmId = farm.id, code = s.code, name = s.name.trim(),
                    phone = s.phone.ifBlank { null }, address = s.address.ifBlank { null },
                    defaultQtyMl = qtyMl, pricePaisaPerLitre = price.toInt(),
                    deliverySchedule = s.schedule, billingCycle = s.billing,
                    status = if (s.active) "ACTIVE" else "INACTIVE",
                    notes = s.notes.ifBlank { null },
                    createdAt = 0, updatedAt = 0, // set by the repository
                ),
                today = Dates.today().toString(),
            )
            if (result is SaveResult.Saved) _state.update { it.copy(saved = true) } else _state.update {
                it.copy(
                    invalid = true
                )
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            customers.delete(id)
            _state.update { it.copy(deleted = true) }
        }
    }
}

@Composable
fun CustomerEditScreen(
    onDone: () -> Unit,
    onDeleted: () -> Unit = onDone,
    vm: CustomerEditViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(s.saved) { if (s.saved) onDone() }
    LaunchedEffect(s.deleted) { if (s.deleted) onDeleted() }

    Scaffold(
        topBar = {
            FarmTopBar(
                stringResource(if (s.isEdit) R.string.customer_edit else R.string.customer_new),
                onBack = onDone
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.code, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                s.name,
                { v -> vm.update { it.copy(name = v) } },
                label = { Text(stringResource(R.string.customer_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                s.phone,
                { v -> vm.update { it.copy(phone = v) } },
                label = { Text(stringResource(R.string.customer_phone)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                s.address,
                { v -> vm.update { it.copy(address = v) } },
                label = { Text(stringResource(R.string.customer_address)) },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                s.qtyText,
                { v -> vm.update { it.copy(qtyText = v) } },
                label = { Text(stringResource(R.string.customer_default_qty)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                s.priceText,
                { v -> vm.update { it.copy(priceText = v) } },
                label = { Text(stringResource(R.string.customer_price)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                stringResource(R.string.customer_schedule),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = listOf("MORNING", "EVENING", "BOTH"),
                selected = s.schedule,
                label = {
                    stringResource(
                        when (it) {
                            "MORNING" -> R.string.label_morning
                            "EVENING" -> R.string.label_evening
                            else -> R.string.schedule_both
                        }
                    )
                },
                onSelect = { v -> vm.update { it.copy(schedule = v) } },
            )

            Text(
                stringResource(R.string.customer_billing),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = listOf("DAILY", "WEEKLY", "MONTHLY"),
                selected = s.billing,
                label = {
                    stringResource(
                        when (it) {
                            "DAILY" -> R.string.billing_daily
                            "WEEKLY" -> R.string.billing_weekly
                            else -> R.string.billing_monthly
                        }
                    )
                },
                onSelect = { v -> vm.update { it.copy(billing = v) } },
            )

            Text(
                stringResource(R.string.customer_status),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = listOf(true, false),
                selected = s.active,
                label = { stringResource(if (it) R.string.label_active else R.string.label_inactive) },
                onSelect = { v -> vm.update { it.copy(active = v) } },
            )

            OutlinedTextField(
                s.notes,
                { v -> vm.update { it.copy(notes = v) } },
                label = { Text(stringResource(R.string.customer_notes)) },
                modifier = Modifier.fillMaxWidth()
            )

            if (s.invalid) Text(
                stringResource(R.string.error_invalid),
                color = MaterialTheme.colorScheme.error
            )

            Button(
                onClick = vm::save,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.action_save)) }
            if (s.isEdit) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            message = stringResource(R.string.confirm_delete),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { confirmDelete = false; vm.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}