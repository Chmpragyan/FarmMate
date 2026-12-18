package com.example.farmmate.ui.deliveries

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.repository.CustomerRepository
import com.example.farmmate.data.repository.DeliveryRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.ui.components.ConfirmDialog
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
import com.example.farmmate.ui.components.litres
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
import java.time.LocalDate
import javax.inject.Inject

private data class Filter(val customerId: String?, val from: LocalDate, val to: LocalDate)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DeliveriesViewModel @Inject constructor(
    private val deliveries: DeliveryRepository,
    customerRepo: CustomerRepository,
) : ViewModel() {

    @RequiresApi(Build.VERSION_CODES.O)
    val from = MutableStateFlow(Dates.today())
    @RequiresApi(Build.VERSION_CODES.O)
    val to = MutableStateFlow(Dates.today())
    val customerId = MutableStateFlow<String?>(null)
    val shift = MutableStateFlow<String?>(null) // null = All, "MORNING", "EVENING"
    val query = MutableStateFlow("")

    val customers: StateFlow<List<CustomerEntity>> =
        customerRepo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @RequiresApi(Build.VERSION_CODES.O)
    val items: StateFlow<List<DeliveryWithCustomer>> =
        combine(customerId, from, to) { c, f, t -> Filter(c, f, t) }
            .flatMapLatest { f -> deliveries.observeFiltered(f.customerId, f.from.toString(), f.to.toString()) }
            .combine(query) { list, q ->
                if (q.isBlank()) list else list.filter { it.customerName.contains(q.trim(), ignoreCase = true) }
            }
            .combine(shift) { list, s ->
                if (s == null) list else list.filter { it.period == s }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @RequiresApi(Build.VERSION_CODES.O)
    val allItemsForSummary: StateFlow<List<DeliveryWithCustomer>> =
        combine(customerId, from, to) { c, f, t -> Filter(c, f, t) }
            .flatMapLatest { f -> deliveries.observeFiltered(f.customerId, f.from.toString(), f.to.toString()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: String) {
        viewModelScope.launch { deliveries.delete(id) }
    }

    fun setCustomer(id: String?) = customerId.update { id }
    fun setShift(s: String?) = shift.update { s }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DeliveriesScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    vm: DeliveriesViewModel = hiltViewModel(),
) {
    val list by vm.items.collectAsStateWithLifecycle()
    val allItems by vm.allItemsForSummary.collectAsStateWithLifecycle()
    val selectedShift by vm.shift.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

    val morningDeliveries = allItems.filter { it.period == "MORNING" }
    val eveningDeliveries = allItems.filter { it.period == "EVENING" }
    val morningMl = morningDeliveries.sumOf { it.quantityMl.toLong() }
    val eveningMl = eveningDeliveries.sumOf { it.quantityMl.toLong() }

    Scaffold(
        topBar = { FarmTopBar(stringResource(R.string.nav_deliveries)) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_record_delivery))
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Summary Cards for Morning & Evening
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "☀️", fontSize = 16.sp)
                                Text(
                                    stringResource(R.string.delivery_morning_deliveries),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                litres(morningMl),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(R.string.delivery_deliveries_count, morningDeliveries.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "🌙", fontSize = 16.sp)
                                Text(
                                    stringResource(R.string.delivery_evening_deliveries),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                litres(eveningMl),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(R.string.delivery_deliveries_count, eveningDeliveries.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Section Header & Search
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.delivery_records),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        stringResource(R.string.delivery_records_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = query,
                        onValueChange = { vm.query.value = it },
                        placeholder = { Text(stringResource(R.string.delivery_search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        shape = MaterialTheme.shapes.medium,
                    )

                    // Shift Filter Chips
                    val shifts = listOf<String?>(null, "MORNING", "EVENING")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        shifts.forEach { s ->
                            val label = when (s) {
                                null -> stringResource(R.string.delivery_shift_all)
                                "MORNING" -> "☀️ " + stringResource(R.string.delivery_shift_morning)
                                else -> "🌙 " + stringResource(R.string.delivery_shift_evening)
                            }
                            OutlinedButton(
                                onClick = { vm.setShift(s) },
                                modifier = Modifier.weight(1f).height(40.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selectedShift == s) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    contentColor = if (selectedShift == s) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (list.isEmpty()) {
                item { EmptyText() }
            } else {
                items(list, key = { it.id }) { d ->
                    DeliveryItemCard(
                        delivery = d,
                        onClick = { onOpen(d.id) },
                        onDelete = { vm.delete(d.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun DeliveryItemCard(
    delivery: DeliveryWithCustomer,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val initials = delivery.customerName.split(" ").let { parts ->
        if (parts.size >= 2) "${parts[0].take(1)}${parts[1].take(1)}"
        else delivery.customerName.take(2)
    }.uppercase()

    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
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
                    text = delivery.customerName,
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
                            text = if (delivery.period == "MORNING") "☀️ " + stringResource(R.string.delivery_shift_morning) else "🌙 " + stringResource(R.string.delivery_shift_evening),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = litres(delivery.quantityMl.toLong()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            message = stringResource(R.string.confirm_delete),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}
