package com.example.farmmate.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.farmmate.R
import com.example.farmmate.data.local.dao.SyncQueueDao
import com.example.farmmate.data.repository.FarmRepository
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.ui.components.ChipRow
import com.example.farmmate.ui.components.FarmTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val farms: FarmRepository,
    syncQueue: SyncQueueDao,
) : ViewModel() {
    val pendingCount: StateFlow<Int> =
        syncQueue.observePendingCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val farm = farms.observeFarm()

    fun save(name: String, priceText: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            val price =
                if (priceText.isBlank()) 0L else MoneyCalculator.parseRupeesToPaisa(priceText)
                    ?: return@launch
            if (price > Int.MAX_VALUE) return@launch
            farms.update(name, price.toInt())
            onSaved()
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val pending by vm.pendingCount.collectAsStateWithLifecycle()
    val farm by vm.farm.collectAsStateWithLifecycle(initialValue = null)

    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    // Fill the fields once when the saved farm first loads.
    LaunchedEffect(farm?.id) {
        farm?.let {
            name = it.name
            price =
                if (it.defaultPricePaisa > 0) MoneyCalculator.formatRupeesPlain(it.defaultPricePaisa.toLong()) else ""
        }
    }

    val currentLang = AppCompatDelegate.getApplicationLocales()[0]?.language ?: "en"

    Scaffold(topBar = {
        FarmTopBar(
            stringResource(R.string.settings_title),
            onBack = onBack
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
                stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium
            )
            ChipRow(
                items = listOf("en", "ne"),
                selected = currentLang,
                label = { stringResource(if (it == "ne") R.string.settings_lang_ne else R.string.settings_lang_en) },
                onSelect = {
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(
                            it
                        )
                    )
                },
            )

            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(stringResource(R.string.settings_farm_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = price, onValueChange = { price = it },
                label = { Text(stringResource(R.string.settings_default_price)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { vm.save(name, price, onBack) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_save))
            }

            Text(
                if (pending == 0) stringResource(R.string.settings_sync_ok)
                else "${stringResource(R.string.settings_sync)}: $pending",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}