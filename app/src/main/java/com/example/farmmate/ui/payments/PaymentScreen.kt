package com.example.farmmate.ui.payments

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.PaymentRepository
import com.example.farmmate.ui.components.ConfirmDialog
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.SyncBadge
import com.example.farmmate.ui.components.dualDate
import com.example.farmmate.ui.components.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PaymentListItem(val payment: PaymentEntity, val customerName: String)

@HiltViewModel
class PaymentsViewModel @Inject constructor(
    private val payments: PaymentRepository,
    customers: CustomerRepository,
) : ViewModel() {
    val items: StateFlow<List<PaymentListItem>> =
        combine(payments.observeAll(), customers.observeAll()) { ps, cs ->
            val names = cs.associate { it.id to it.name }
            ps.map { PaymentListItem(it, names[it.customerId].orEmpty()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: String) {
        viewModelScope.launch { payments.delete(id) }
    }
}

@Composable
fun methodLabel(method: String): String = stringResource(
    when (method) {
        "CASH" -> R.string.payment_cash
        "BANK_TRANSFER" -> R.string.payment_bank
        "DIGITAL_WALLET" -> R.string.payment_wallet
        else -> R.string.payment_other
    }
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun PaymentsScreen(onAdd: () -> Unit, vm: PaymentsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = { FarmTopBar(stringResource(R.string.nav_payments)) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.payment_record))
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (items.isEmpty()) {
                item { EmptyText() }
            } else {
                items(items, key = { it.payment.id }) { row ->
                    val p = row.payment
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.customerName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dualDate(p.paymentDate)} · ${methodLabel(p.method)}", style = MaterialTheme.typography.bodyMedium)
                                p.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2) }
                                SyncBadge(p.syncStatus)
                            }
                            Text(rupees(p.amountPaisa), style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { deleting = p.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { id ->
        ConfirmDialog(
            message = stringResource(R.string.confirm_delete),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { vm.delete(id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}