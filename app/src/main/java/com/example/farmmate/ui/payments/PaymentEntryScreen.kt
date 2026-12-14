package com.example.farmmate.ui.payments

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.DateField
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class PaymentFormState @RequiresApi(Build.VERSION_CODES.O) constructor(
    val customerId: String? = null,
    val date: LocalDate = Dates.today(),
    val amountText: String = "",
    val method: String = "CASH",
    val notes: String = "",
    val invalid: Boolean = false,
    val saved: Boolean = false,
)

@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PaymentEntryViewModel @Inject constructor(
    customerRepo: CustomerRepository,
    private val deliveries: DeliveryRepository,
    private val payments: PaymentRepository,
    private val farms: FarmRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PaymentFormState())
    val state: StateFlow<PaymentFormState> = _state.asStateFlow()

    val customers: StateFlow<List<CustomerEntity>> =
        customerRepo.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Current outstanding balance of the selected customer, in paisa. Null until a customer is chosen. */
    val balancePaisa: StateFlow<Long?> = _state.map { it.customerId }
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else deliveries.observeCustomerBalance(id).map { b ->
                b?.let { MoneyCalculator.balancePaisa(it.salesPaisa, it.paidPaisa) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectCustomer(id: String) = _state.update { it.copy(customerId = id, invalid = false) }
    fun setDate(d: LocalDate) = _state.update { it.copy(date = d) }
    fun setAmount(t: String) = _state.update { it.copy(amountText = t, invalid = false) }
    fun setMethod(m: String) = _state.update { it.copy(method = m) }
    fun setNotes(t: String) = _state.update { it.copy(notes = t) }

    fun payFull() {
        val b = balancePaisa.value ?: return
        if (b > 0) _state.update { it.copy(amountText = MoneyCalculator.formatRupeesPlain(b)) }
    }

    fun save() {
        viewModelScope.launch {
            val s = _state.value
            val amount = MoneyCalculator.parseRupeesToPaisa(s.amountText)
            val cid = s.customerId
            if (cid == null || amount == null || amount <= 0) {
                _state.update { it.copy(invalid = true) }
                return@launch
            }
            // Recording a payment only adds a payment row; delivery amounts are never touched.
            payments.save(
                id = null,
                farmId = farms.ensureFarm().id,
                customerId = cid,
                date = s.date.toString(),
                amountPaisa = amount,
                method = s.method,
                notes = s.notes,
            )
            _state.update { it.copy(saved = true) }
        }
    }
}

@Composable
fun PaymentEntryScreen(onDone: () -> Unit, vm: PaymentEntryViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val balance by vm.balancePaisa.collectAsStateWithLifecycle()
    LaunchedEffect(s.saved) { if (s.saved) onDone() }

    Scaffold(topBar = {
        FarmTopBar(
            stringResource(R.string.payment_record),
            onBack = onDone
        )
    }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.delivery_customer),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = customers,
                selected = customers.firstOrNull { it.id == s.customerId },
                label = { it.name },
                onSelect = { vm.selectCustomer(it.id) },
            )

            balance?.let {
                Text(
                    "${stringResource(R.string.payment_balance)}: ${rupees(it)}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (it > 0) MaterialTheme.colorScheme.amountDue else MaterialTheme.colorScheme.amountPaid,
                )
            }

            DateField(
                stringResource(R.string.delivery_date),
                s.date,
                vm::setDate,
                Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = s.amountText,
                onValueChange = vm::setAmount,
                label = { Text(stringResource(R.string.payment_amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if ((balance ?: 0L) > 0) {
                AssistChip(
                    onClick = vm::payFull,
                    label = { Text(stringResource(R.string.payment_pay_full)) })
            }

            Text(
                stringResource(R.string.payment_method),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = listOf("CASH", "BANK_TRANSFER", "DIGITAL_WALLET", "OTHER"),
                selected = s.method,
                label = { methodLabel(it) },
                onSelect = vm::setMethod,
            )

            OutlinedTextField(
                value = s.notes,
                onValueChange = vm::setNotes,
                label = { Text(stringResource(R.string.delivery_notes)) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (s.invalid) Text(
                stringResource(R.string.error_invalid),
                color = MaterialTheme.colorScheme.error
            )

            Button(
                onClick = vm::save,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.action_save)) }
        }
    }
}