package com.example.farmmate.ui.payments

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.farmmate.ui.components.bsDate
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountPaid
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (items.isEmpty()) {
                item { EmptyText() }
            } else {
                items(items, key = { it.payment.id }) { row ->
                    PaymentItemCard(row = row, onDelete = { deleting = row.payment.id })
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

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun PaymentItemCard(row: PaymentListItem, onDelete: () -> Unit) {
    val p = row.payment
    val initials = row.customerName.split(" ").let { parts ->
        if (parts.size >= 2) "${parts[0].take(1)}${parts[1].take(1)}"
        else row.customerName.take(2)
    }.uppercase()

    val methodText = when (p.method) {
        "CASH" -> "💵 " + stringResource(R.string.payment_cash)
        "BANK_TRANSFER" -> "🏦 " + stringResource(R.string.payment_bank)
        "DIGITAL_WALLET" -> "📱 " + stringResource(R.string.payment_wallet)
        else -> "💳 " + stringResource(R.string.payment_other)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Initials Avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = row.customerName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            text = methodText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = bsDate(p.paymentDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!p.notes.isNullOrBlank()) {
                    Text(
                        text = p.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = rupees(p.amountPaisa),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.amountPaid
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
