package com.example.farmmate.ui.deliveries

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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.DateField
import com.example.farmmate.ui.components.DeliveryRow
import com.example.farmmate.ui.components.EmptyText
import com.example.farmmate.ui.components.FarmTopBar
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
    val from = MutableStateFlow(Dates.today().minusDays(29))
    @RequiresApi(Build.VERSION_CODES.O)
    val to = MutableStateFlow(Dates.today())
    val customerId = MutableStateFlow<String?>(null)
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
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: String) {
        viewModelScope.launch { deliveries.delete(id) }
    }

    fun setCustomer(id: String?) = customerId.update { id }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DeliveriesScreen(
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    vm: DeliveriesViewModel = hiltViewModel(),
) {
    val list by vm.items.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val selected by vm.customerId.collectAsStateWithLifecycle()
    val from by vm.from.collectAsStateWithLifecycle()
    val to by vm.to.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { vm.query.value = it },
                        label = { Text(stringResource(R.string.label_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ChipRow(
                        items = listOf<CustomerEntity?>(null) + customers,
                        selected = customers.firstOrNull { it.id == selected },
                        label = { it?.name ?: stringResource(R.string.label_all) },
                        onSelect = { vm.setCustomer(it?.id) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateField(stringResource(R.string.label_from), from, { vm.from.value = it }, Modifier.weight(1f))
                        DateField(stringResource(R.string.label_to), to, { vm.to.value = it }, Modifier.weight(1f))
                    }
                }
            }
            if (list.isEmpty()) {
                item { EmptyText() }
            } else {
                items(list, key = { it.id }) { d ->
                    DeliveryRow(d, onClick = { onOpen(d.id) }, onDelete = { vm.delete(d.id) })
                }
            }
        }
    }
}