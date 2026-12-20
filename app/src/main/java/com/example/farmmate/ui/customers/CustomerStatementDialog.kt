package com.example.farmmate.ui.customers

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.export.PdfStatementWriter
import com.example.farmmate.data.local.entity.Statement
import com.example.farmmate.data.repository.StatementRepository
import com.example.farmmate.domain.Dates
import com.example.farmmate.ui.components.bsDate
import com.example.farmmate.ui.components.litres
import com.example.farmmate.ui.components.periodLabel
import com.example.farmmate.ui.components.rupees
import com.example.farmmate.ui.payments.methodLabel
import com.example.farmmate.ui.theme.amountDue
import com.example.farmmate.ui.theme.amountPaid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class CustomerStatementDialogViewModel @Inject constructor(
    private val statementRepo: StatementRepository,
) : ViewModel() {
    private val _statement = MutableStateFlow<Statement?>(null)
    val statement: StateFlow<Statement?> = _statement.asStateFlow()

    private val _balancePaisa = MutableStateFlow<Long>(0L)
    val balancePaisa: StateFlow<Long> = _balancePaisa.asStateFlow()

    @RequiresApi(Build.VERSION_CODES.O)
    fun load(customerId: String) {
        viewModelScope.launch {
            val from = LocalDate.of(2020, 1, 1)
            val to = Dates.today()
            val stmt = statementRepo.build(customerId, from, to)
            _statement.value = stmt
            stmt?.let {
                _balancePaisa.value = it.closingPaisa
            }
        }
    }
}

sealed interface TimelineItem {
    val date: String
    data class DeliveryItem(val id: String, override val date: String, val period: String, val quantityMl: Int, val totalPaisa: Long) : TimelineItem
    data class PaymentItem(val id: String, override val date: String, val amountPaisa: Long, val method: String) : TimelineItem
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CustomerStatementDialog(
    customerId: String,
    onDismiss: () -> Unit,
    onEditCustomer: (String) -> Unit,
    vm: CustomerStatementDialogViewModel = hiltViewModel()
) {
    LaunchedEffect(customerId) {
        vm.load(customerId)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statement by vm.statement.collectAsStateWithLifecycle()
    val balance by vm.balancePaisa.collectAsStateWithLifecycle()

    val timeline = remember(statement) {
        val list = mutableListOf<TimelineItem>()
        statement?.deliveries?.forEach {
            list.add(TimelineItem.DeliveryItem(it.id, it.date, it.period, it.quantityMl, it.totalPaisa))
        }
        statement?.payments?.forEach {
            list.add(TimelineItem.PaymentItem(it.id, it.date, it.amountPaisa, it.method))
        }
        list.sortedByDescending { it.date }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Customer Statement",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                }

                // Customer Summary Card
                statement?.let { stmt ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stmt.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Outstanding balance",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = rupees(balance),
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (balance > 0) MaterialTheme.colorScheme.amountDue else MaterialTheme.colorScheme.amountPaid
                            )
                        }
                    }
                }

                // Timeline List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(timeline, key = {
                        when (it) {
                            is TimelineItem.DeliveryItem -> "d_${it.id}"
                            is TimelineItem.PaymentItem -> "p_${it.id}"
                        }
                    }) { item ->
                        when (item) {
                            is TimelineItem.DeliveryItem -> {
                                StatementRow(
                                    title = "Milk delivery",
                                    subtitle = "${litres(item.quantityMl.toLong())} · ${periodLabel(item.period)}",
                                    amount = rupees(item.totalPaisa),
                                    date = bsDate(item.date),
                                    isMilk = true
                                )
                            }
                            is TimelineItem.PaymentItem -> {
                                StatementRow(
                                    title = "Payment",
                                    subtitle = methodLabel(item.method),
                                    amount = rupees(item.amountPaisa),
                                    date = bsDate(item.date),
                                    isMilk = false
                                )
                            }
                        }
                    }
                }

                // Bottom Action Buttons (Share PDF & Edit Customer)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            statement?.let { st ->
                                scope.launch(Dispatchers.IO) {
                                    val file = PdfStatementWriter.write(context, st)
                                    withContext(Dispatchers.Main) {
                                        PdfStatementWriter.share(context, file)
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(
                            text = stringResource(R.string.statement_share),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    OutlinedButton(
                        onClick = { onDismiss(); onEditCustomer(customerId) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = stringResource(R.string.customer_edit),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun StatementRow(
    title: String,
    subtitle: String,
    amount: String,
    date: String,
    isMilk: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (isMilk) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.shapes.small
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isMilk) Icons.Filled.WaterDrop else Icons.Filled.Payments,
                    contentDescription = null,
                    tint = if (isMilk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isMilk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.amountPaid
                )
                Text(
                    text = date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
