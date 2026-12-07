package com.niku.settings.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.niku.auth.biometric.BiometricAuthenticator
import com.niku.auth.biometric.BiometricStatus
import com.niku.auth.ui.components.PinPadScreen
import com.niku.preferences.AppThemeMode
import com.niku.preferences.CurrencyFormatter

/**
 * Состояния интерактивных диалогов системы безопасности в настройках.
 */
private sealed interface SecurityDialogFlow {
    data object None : SecurityDialogFlow
    data object EnableCreatePin : SecurityDialogFlow
    data class EnableConfirmPin(val firstPin: String) : SecurityDialogFlow
    data object DisableVerifyPin : SecurityDialogFlow
    data object ChangeVerifyOldPin : SecurityDialogFlow
    data object ChangeCreateNewPin : SecurityDialogFlow
    data class ChangeConfirmNewPin(val firstPin: String) : SecurityDialogFlow
}

/**
 * UI-экран Настроек приложения MoneyBox с разделами Валюты, Темы, Безопасности и Бэкапа.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentBaseCurrency by viewModel.defaultCurrency.collectAsState()
    val currentThemeMode by viewModel.themeMode.collectAsState()

    val pinHash by viewModel.pinHash.collectAsState()
    val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsState()

    val isPinSet = !pinHash.isNullOrEmpty()
    val biometricAuthenticator = remember { BiometricAuthenticator() }
    val isBiometricAvailable = remember(context) {
        biometricAuthenticator.checkBiometricStatus(context) == BiometricStatus.Available
    }

    var securityFlow by remember { mutableStateOf<SecurityDialogFlow>(SecurityDialogFlow.None) }
    var pinInputText by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val availableCurrencies = remember { listOf("RUB", "USD", "EUR", "CNY", "KZT", "BYN", "GBP", "TRY", "AED") }

    // SAF Лаунчеры
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { fileUri ->
            viewModel.exportBackup(context, fileUri) { _, message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportConfirmDialog by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { fileUri ->
            pendingImportUri = fileUri
            showImportConfirmDialog = true
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { fileUri ->
            viewModel.importCsv(context, fileUri) { _, message ->
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки", fontWeight = FontWeight.Bold) }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. РАЗДЕЛ: Основные настройки (Выбор основной валюты)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Основные настройки",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Основная валюта приложения:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(availableCurrencies) { code ->
                                val symbol = CurrencyFormatter.getSymbol(code)
                                FilterChip(
                                    selected = currentBaseCurrency == code,
                                    onClick = { viewModel.changeDefaultCurrency(code) },
                                    label = { Text("$code $symbol") }
                                )
                            }
                        }
                    }
                }
            }

            // 2. РАЗДЕЛ: Безопасность (PIN-код и Биометрия)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = "Безопасность",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // ПЕРЕКЛЮЧАТЕЛЬ 1: Вход по PIN-коду
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Вход по PIN-коду",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (isPinSet) "Защита включена" else "Запрашивать 4-значный код при входе",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Switch(
                                checked = isPinSet,
                                onCheckedChange = { shouldEnable ->
                                    pinInputText = ""
                                    dialogError = null
                                    if (shouldEnable) {
                                        securityFlow = SecurityDialogFlow.EnableCreatePin
                                    } else {
                                        securityFlow = SecurityDialogFlow.DisableVerifyPin
                                    }
                                }
                            )
                        }

                        // Кнопка "Изменить PIN-код" (видна только когда PIN включен)
                        if (isPinSet) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    pinInputText = ""
                                    dialogError = null
                                    securityFlow = SecurityDialogFlow.ChangeVerifyOldPin
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Изменить PIN-код")
                            }
                        }

                        // ПЕРЕКЛЮЧАТЕЛЬ 2: Вход по биометрии (активен только если поддерживается и включен PIN)
                        if (isBiometricAvailable) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Fingerprint,
                                            contentDescription = null,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                        Text(
                                            text = "Вход по биометрии",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                    Text(
                                        text = if (!isPinSet) "Сначала включите PIN-код" else "Вход по отпечатку пальца или Face ID",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Switch(
                                    checked = isBiometricEnabled,
                                    enabled = isPinSet,
                                    onCheckedChange = { enabled ->
                                        viewModel.setBiometricEnabled(enabled)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 3. РАЗДЕЛ: Оформление (Выбор темы)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Оформление",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Тема оформления:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = currentThemeMode == AppThemeMode.SYSTEM,
                                onClick = { viewModel.setThemeMode(AppThemeMode.SYSTEM) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                            ) {
                                Text("Система")
                            }
                            SegmentedButton(
                                selected = currentThemeMode == AppThemeMode.LIGHT,
                                onClick = { viewModel.setThemeMode(AppThemeMode.LIGHT) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                            ) {
                                Text("Светлая")
                            }
                            SegmentedButton(
                                selected = currentThemeMode == AppThemeMode.DARK,
                                onClick = { viewModel.setThemeMode(AppThemeMode.DARK) },
                                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                            ) {
                                Text("Темная")
                            }
                        }
                    }
                }
            }

            // 4. РАЗДЕЛ: Импорт банковских выписок (CSV)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Импорт выписки из CSV",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Автоматический импорт транзакций, автосоздание кошельков, категорий, сведение переводов и привязка тегов.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                csvImportLauncher.launch(arrayOf("*/*", "text/csv"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Выбрать CSV-файл выписки")
                        }
                    }
                }
            }

            // 5. РАЗДЕЛ: Резервное копирование и Восстановление (JSON Backup)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Резервное копирование JSON",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Полный экспорт и импорт базы данных MoneyBox.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportLauncher.launch("moneybox_backup_${System.currentTimeMillis()}.json")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Экспорт")
                            }

                            OutlinedButton(
                                onClick = {
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Импорт")
                            }
                        }
                    }
                }
            }

            // 6. РАЗДЕЛ: О приложении
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "MoneyBox",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Версия 1.0.0 • Личные финансы под контролем",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // ИНТЕРАКТИВНЫЕ ДИАЛОГИ УПРАВЛЕНИЯ СИСТЕМОЙ БЕЗОПАСНОСТИ
    if (securityFlow != SecurityDialogFlow.None) {
        Dialog(
            onDismissRequest = {
                securityFlow = SecurityDialogFlow.None
                pinInputText = ""
                dialogError = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            when (val flow = securityFlow) {
                SecurityDialogFlow.EnableCreatePin -> {
                    PinPadScreen(
                        title = "Придумайте PIN-код",
                        subtitle = "Новый 4-значный код для защиты",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                pinInputText = ""
                                securityFlow = SecurityDialogFlow.EnableConfirmPin(firstPin = newPin)
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                is SecurityDialogFlow.EnableConfirmPin -> {
                    PinPadScreen(
                        title = "Повторите PIN-код",
                        subtitle = "Введите тот же код для подтверждения",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                if (newPin == flow.firstPin) {
                                    viewModel.setPinCode(newPin)
                                    securityFlow = SecurityDialogFlow.None
                                    pinInputText = ""
                                    Toast.makeText(context, "PIN-код успешно установлен", Toast.LENGTH_SHORT).show()
                                } else {
                                    dialogError = "PIN-коды не совпадают. Попробуйте снова"
                                    pinInputText = ""
                                }
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                SecurityDialogFlow.DisableVerifyPin -> {
                    PinPadScreen(
                        title = "Введите текущий PIN-код",
                        subtitle = "Для отключения защиты приложения",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                if (viewModel.verifyPinCode(newPin)) {
                                    viewModel.disableSecurity()
                                    securityFlow = SecurityDialogFlow.None
                                    pinInputText = ""
                                    Toast.makeText(context, "Защита приложения отключена", Toast.LENGTH_SHORT).show()
                                } else {
                                    dialogError = "Неверный PIN-код"
                                    pinInputText = ""
                                }
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                SecurityDialogFlow.ChangeVerifyOldPin -> {
                    PinPadScreen(
                        title = "Введите старый PIN-код",
                        subtitle = "Подтвердите текущий код доступа",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                if (viewModel.verifyPinCode(newPin)) {
                                    pinInputText = ""
                                    dialogError = null
                                    securityFlow = SecurityDialogFlow.ChangeCreateNewPin
                                } else {
                                    dialogError = "Неверный PIN-код"
                                    pinInputText = ""
                                }
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                SecurityDialogFlow.ChangeCreateNewPin -> {
                    PinPadScreen(
                        title = "Введите новый PIN-код",
                        subtitle = "Придумайте новый 4-значный код",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                pinInputText = ""
                                securityFlow = SecurityDialogFlow.ChangeConfirmNewPin(firstPin = newPin)
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                is SecurityDialogFlow.ChangeConfirmNewPin -> {
                    PinPadScreen(
                        title = "Повторите новый PIN-код",
                        subtitle = "Подтвердите новый код доступа",
                        errorMessage = dialogError,
                        currentPin = pinInputText,
                        onPinChange = { newPin ->
                            pinInputText = newPin
                            dialogError = null
                            if (newPin.length == 4) {
                                if (newPin == flow.firstPin) {
                                    viewModel.setPinCode(newPin)
                                    securityFlow = SecurityDialogFlow.None
                                    pinInputText = ""
                                    Toast.makeText(context, "PIN-код успешно изменен", Toast.LENGTH_SHORT).show()
                                } else {
                                    dialogError = "PIN-коды не совпадают. Попробуйте снова"
                                    pinInputText = ""
                                }
                            }
                        },
                        onSkipClick = {
                            securityFlow = SecurityDialogFlow.None
                            pinInputText = ""
                            dialogError = null
                        },
                        skipButtonText = "Отмена"
                    )
                }

                SecurityDialogFlow.None -> {}
            }
        }
    }

    // Диалог подтверждения импорта бэкапа
    if (showImportConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showImportConfirmDialog = false },
            title = { Text("Восстановление данных") },
            text = { Text("Внимание! Текущие данные кошельков и операций будут заменены данными из импортируемого бэкапа. Продолжить?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImportConfirmDialog = false
                        pendingImportUri?.let { fileUri ->
                            viewModel.importBackup(context, fileUri) { _, message ->
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Импортировать", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportConfirmDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
