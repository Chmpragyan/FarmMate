package com.example.farmmate.ui.customers

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
    val query = MutableStateFlow("")

    val items: StateFlow<List<CustomerListItem>> =
        combine(customers.observeAll(), deliveries.observeCustomerBalances(), query) { list, balances, q ->
            val byId = balances.associateBy { it.customerId }
            val filtered = if (q.isBlank()) list else list.filter {
                it.name.contains(q.trim(), ignoreCase = true) || it.code.contains(q.trim(), ignoreCase = true)
            }
            filtered.map { c ->
                val b = byId[c.id]
                CustomerListItem(c, if (b == null) 0 else MoneyCalculator.balancePaisa(b.salesPaisa, b.paidPaisa))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CustomersScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onEdit: (String) -> Unit = {},
    vm: CustomersViewModel = hiltViewModel()
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    var activeStatementCustomerId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = { FarmTopBar(stringResource(R.string.nav_customers)) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Customer Directory Header Card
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
                            text = "Customer directory",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${items.size} customers in this workspace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onAdd,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text(stringResource(R.string.customer_new), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { vm.query.value = it },
                    placeholder = { Text(stringResource(R.string.delivery_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
            }

            if (items.isEmpty()) {
                item { EmptyText() }
            } else {
                items(items, key = { it.customer.id }) { row ->
                    CustomerItemCard(
                        row = row,
                        onClick = { onOpen(row.customer.id) },
                        onStatement = { activeStatementCustomerId = row.customer.id }
                    )
                }
            }
        }
    }

    activeStatementCustomerId?.let { cid ->
        CustomerStatementDialog(
            customerId = cid,
            onDismiss = { activeStatementCustomerId = null },
            onEditCustomer = onEdit
        )
    }
}

@Composable
fun CustomerItemCard(row: CustomerListItem, onClick: () -> Unit, onStatement: () -> Unit) {
    val c = row.customer
    val initials = c.name.split(" ").let { parts ->
        if (parts.size >= 2) "${parts[0].take(1)}${parts[1].take(1)}"
        else c.name.take(2)
    }.uppercase()

    val subtitle = listOfNotNull(c.address, c.phone).joinToString(" · ").ifBlank { c.code }

    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        text = c.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.payment_balance),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = rupees(row.balancePaisa),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (row.balancePaisa > 0) MaterialTheme.colorScheme.amountDue else MaterialTheme.colorScheme.onSurface,
                    )
                }

                OutlinedButton(
                    onClick = onStatement,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.statement_title))
                }
            }
        }
    }
}
