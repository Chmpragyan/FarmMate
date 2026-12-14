package com.example.farmmate.ui.customers

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.theme.amountDue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class CustomerListItem(val customer: CustomerEntity, val balancePaisa: Long)

@HiltViewModel
class CustomersViewModel @Inject constructor(
    customers: CustomerRepository,
    deliveries: DeliveryRepository,
) : ViewModel() {
    val items: StateFlow<List<CustomerListItem>> =
        combine(customers.observeAll(), deliveries.observeCustomerBalances()) { list, balances ->
            val byId = balances.associateBy { it.customerId }
            list.map { c ->
                val b = byId[c.id]
                CustomerListItem(c, if (b == null) 0 else MoneyCalculator.balancePaisa(b.salesPaisa, b.paidPaisa))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun CustomersScreen(onAdd: () -> Unit, onOpen: (String) -> Unit, vm: CustomersViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { FarmTopBar(stringResource(R.string.nav_customers)) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.customer_new))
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
                items(items, key = { it.customer.id }) { row ->
                    val c = row.customer
                    Card(Modifier.fillMaxWidth().clickable { onOpen(c.id) }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${rupees(c.pricePaisaPerLitre.toLong())} / ${stringResource(R.string.label_litres)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (c.status != "ACTIVE") {
                                    Text(stringResource(R.string.label_inactive), color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.payment_balance), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    rupees(row.balancePaisa),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (row.balancePaisa > 0) MaterialTheme.colorScheme.amountDue
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}