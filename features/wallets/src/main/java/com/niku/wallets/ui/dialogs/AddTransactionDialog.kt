package com.niku.wallets.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.niku.moneybox.core.database.model.CategoryEntity
import com.niku.moneybox.core.database.model.CategoryType
import com.niku.moneybox.core.database.model.TagEntity
import com.niku.moneybox.core.database.model.TransactionEntity
import com.niku.moneybox.core.database.model.TransactionType
import com.niku.moneybox.core.database.model.WalletEntity
import com.niku.preferences.CurrencyFormatter
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Диалог создания или редактирования финансовой операции (Расход, Доход или Перевод).
 * Поддерживает:
 * - Выбор типа операции (Расход / Доход / Перевод).
 * - При переводе отображает два поля выбора кошельков: «Откуда» (fromWalletId) и «Куда» (toWalletId).
 * - Выбор даты и времени.
 * - Множественный выбор тегов и создание новых тегов на лету.
 * - Предзаполнение всех полей при редактировании существующей транзакции.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTransactionDialog(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    allTags: List<TagEntity> = emptyList(),
    initialTransaction: TransactionEntity? = null,
    initialAmount: Double? = null,
    initialType: TransactionType = TransactionType.EXPENSE,
    initialWalletId: Long? = null,
    initialFromWalletId: Long? = null,
    initialToWalletId: Long? = null,
    initialCategoryId: Long? = null,
    initialComment: String? = null,
    initialDate: Long = System.currentTimeMillis(),
    initialSelectedTagIds: List<Long> = emptyList(),
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onCreateNewTag: ((name: String, onCreated: (Long) -> Unit) -> Unit)? = null,
    onConfirm: (
        amount: Double,
        type: TransactionType,
        fromWalletId: Long?,
        toWalletId: Long?,
        categoryId: Long?,
        comment: String?,
        date: Long,
        selectedTagIds: List<Long>,
        isNew: Boolean
    ) -> Unit
) {
    // Определяем режим и начальные значения с приоритетом initialTransaction
    val resolvedIsEditing = isEditing || (initialTransaction != null && initialTransaction.id != 0L)
    var isDuplicating by remember { mutableStateOf(false) }
    val resolvedType = initialTransaction?.type ?: initialType
    val resolvedAmount = initialTransaction?.amount?.toString() ?: initialAmount?.toString() ?: ""
    val resolvedComment = initialTransaction?.comment ?: initialComment ?: ""
    val resolvedDate = if (initialTransaction != null && initialTransaction.id == 0L) {
        if (initialTransaction.date > 0L) initialTransaction.date else System.currentTimeMillis()
    } else {
        initialTransaction?.date ?: initialDate
    }
    val resolvedFromWalletId = initialTransaction?.fromWalletId
        ?: initialFromWalletId
        ?: (if (resolvedType != TransactionType.INCOME) initialWalletId else null)
    val resolvedToWalletId = initialTransaction?.toWalletId
        ?: initialToWalletId
        ?: (if (resolvedType == TransactionType.INCOME) initialWalletId else null)
    val resolvedCategoryId = initialTransaction?.categoryId ?: initialCategoryId

    var amountText by remember { mutableStateOf(resolvedAmount) }
    var selectedType by remember { mutableStateOf(resolvedType) }

    // Кошелек-источник (для Расхода и Перевода)
    var selectedFromWallet by remember {
        mutableStateOf(
            wallets.find { it.id == resolvedFromWalletId } ?: wallets.firstOrNull()
        )
    }

    // Кошелек-приемник (для Дохода и Перевода)
    var selectedToWallet by remember {
        mutableStateOf(
            wallets.find { it.id == resolvedToWalletId }
                ?: wallets.firstOrNull { it.id != selectedFromWallet?.id }
                ?: wallets.getOrNull(1)
                ?: wallets.firstOrNull()
        )
    }

    var selectedCategory by remember {
        mutableStateOf(categories.find { it.id == resolvedCategoryId })
    }
    var comment by remember { mutableStateOf(resolvedComment) }
    var selectedDateMillis by remember { mutableStateOf(resolvedDate) }
    var selectedTagIds by remember { mutableStateOf(initialSelectedTagIds.toSet()) }

    // Фиксируем исходный набор тегов, прикрепленных к операции при открытии диалога, чтобы чипсы не прыгали при кликах
    val initialAssignedTagIds = remember { initialSelectedTagIds.toSet() }

    // Умная сортировка тегов:
    // 1) При создании новой операции: теги идут строго по популярности (usageCount DESC, name ASC)
    // 2) При редактировании: сначала теги, уже присвоенные этой операции, а затем остальные по популярности
    val orderedTags = remember(allTags) {
        if (resolvedIsEditing && initialAssignedTagIds.isNotEmpty()) {
            val (assigned, unassigned) = allTags.partition { it.id in initialAssignedTagIds }
            val sortedAssigned = assigned.sortedWith(compareByDescending<TagEntity> { it.usageCount }.thenBy { it.name })
            val sortedUnassigned = unassigned.sortedWith(compareByDescending<TagEntity> { it.usageCount }.thenBy { it.name })
            sortedAssigned + sortedUnassigned
        } else {
            allTags.sortedWith(compareByDescending<TagEntity> { it.usageCount }.thenBy { it.name })
        }
    }

    var tagSearchQuery by remember { mutableStateOf("") }

    // Фильтрация тегов по компактному поисковому запросу
    val displayedTags = remember(orderedTags, tagSearchQuery) {
        if (tagSearchQuery.isBlank()) {
            orderedTags
        } else {
            val query = tagSearchQuery.trim().removePrefix("#").lowercase(Locale.getDefault())
            orderedTags.filter { it.name.lowercase(Locale.getDefault()).contains(query) }
        }
    }

    var fromWalletExpanded by remember { mutableStateOf(false) }
    var toWalletExpanded by remember { mutableStateOf(false) }
    var singleWalletExpanded by remember { mutableStateOf(false) }
    var showCategorySelectDialog by remember { mutableStateOf(false) }

    val amountFocusRequester = remember { FocusRequester() }
    val shouldFocusAmount = !resolvedIsEditing || isDuplicating

    LaunchedEffect(Unit) {
        if (shouldFocusAmount) {
            delay(100)
            runCatching { amountFocusRequester.requestFocus() }
        }
    }

    // Фильтрация категорий по типу транзакции (для перевода категория не требуется)
    val filteredCategories = remember(categories, selectedType) {
        val targetCategoryType = if (selectedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.type == targetCategoryType }
    }

    // Проверка валидности ввода
    val parsedAmount = amountText.toDoubleOrNull()
    val isAmountValid = parsedAmount != null && parsedAmount > 0
    val isTransfer = selectedType == TransactionType.TRANSFER
    val isTransferValid = isTransfer && selectedFromWallet != null && selectedToWallet != null && selectedFromWallet?.id != selectedToWallet?.id
    val isExpenseValid = selectedType == TransactionType.EXPENSE && selectedFromWallet != null
    val isIncomeValid = selectedType == TransactionType.INCOME && (selectedToWallet != null || selectedFromWallet != null)
    val isFormValid = isAmountValid && (isTransferValid || isExpenseValid || isIncomeValid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isDuplicating -> when (selectedType) {
                            TransactionType.TRANSFER -> "Копирование перевода"
                            TransactionType.INCOME -> "Копирование дохода"
                            TransactionType.EXPENSE -> "Копирование расхода"
                        }
                        resolvedIsEditing -> when (selectedType) {
                            TransactionType.TRANSFER -> "Редактировать перевод"
                            TransactionType.INCOME -> "Редактировать доход"
                            TransactionType.EXPENSE -> "Редактировать расход"
                        }
                        else -> when (selectedType) {
                            TransactionType.TRANSFER -> "Новый перевод"
                            TransactionType.INCOME -> "Новый доход"
                            TransactionType.EXPENSE -> "Новый расход"
                        }
                    },
                    style = MaterialTheme.typography.titleLarge
                )

                if (resolvedIsEditing && !isDuplicating) {
                    IconButton(
                        onClick = {
                            isDuplicating = true
                            selectedDateMillis = System.currentTimeMillis()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Копировать операцию",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
            ) {
                // 1. Переключатель типов операций (Расход / Доход / Перевод)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedType == TransactionType.EXPENSE,
                        onClick = {
                            selectedType = TransactionType.EXPENSE
                            selectedCategory = null
                        },
                        label = { Text("Расход") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedType == TransactionType.INCOME,
                        onClick = {
                            selectedType = TransactionType.INCOME
                            selectedCategory = null
                        },
                        label = { Text("Доход") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedType == TransactionType.TRANSFER,
                        onClick = {
                            selectedType = TransactionType.TRANSFER
                            selectedCategory = null
                            if (selectedToWallet?.id == selectedFromWallet?.id) {
                                selectedToWallet = wallets.firstOrNull { it.id != selectedFromWallet?.id }
                                    ?: selectedToWallet
                            }
                        },
                        label = { Text("Перевод") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Поле ввода суммы (с фокусом и цифровой клавиатурой)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Сумма") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocusRequester)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 3. Компактное расположение Кошельков и Категорий в одну строку Row
                if (isTransfer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Кошелек списания («Откуда»)
                        ExposedDropdownMenuBox(
                            expanded = fromWalletExpanded,
                            onExpandedChange = { fromWalletExpanded = !fromWalletExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedFromWallet?.name ?: "Откуда",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Со счета") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = fromWalletExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = fromWalletExpanded,
                                onDismissRequest = { fromWalletExpanded = false }
                            ) {
                                wallets.forEach { wallet ->
                                    val formattedBalance = String.format(Locale.getDefault(), "%,.2f %s", wallet.balance, CurrencyFormatter.getSymbol(wallet.currency))
                                    DropdownMenuItem(
                                        text = { Text("${wallet.name} ($formattedBalance)") },
                                        onClick = {
                                            selectedFromWallet = wallet
                                            fromWalletExpanded = false
                                            if (selectedToWallet?.id == wallet.id) {
                                                selectedToWallet = wallets.firstOrNull { it.id != wallet.id }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Кошелек зачисления («Куда»)
                        ExposedDropdownMenuBox(
                            expanded = toWalletExpanded,
                            onExpandedChange = { toWalletExpanded = !toWalletExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedToWallet?.name ?: "Куда",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("На счет") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = toWalletExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = toWalletExpanded,
                                onDismissRequest = { toWalletExpanded = false }
                            ) {
                                wallets.forEach { wallet ->
                                    val formattedBalance = String.format(Locale.getDefault(), "%,.2f %s", wallet.balance, CurrencyFormatter.getSymbol(wallet.currency))
                                    DropdownMenuItem(
                                        text = { Text("${wallet.name} ($formattedBalance)") },
                                        onClick = {
                                            selectedToWallet = wallet
                                            toWalletExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (selectedFromWallet != null && selectedToWallet != null && selectedFromWallet?.id == selectedToWallet?.id) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Счета списания и зачисления должны отличаться",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    val isIncome = selectedType == TransactionType.INCOME
                    val currentWallet = if (isIncome) (selectedToWallet ?: selectedFromWallet) else selectedFromWallet

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Кошелек
                        ExposedDropdownMenuBox(
                            expanded = singleWalletExpanded,
                            onExpandedChange = { singleWalletExpanded = !singleWalletExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = currentWallet?.name ?: "Кошелек",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(if (isIncome) "На счет" else "Со счета") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = singleWalletExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = singleWalletExpanded,
                                onDismissRequest = { singleWalletExpanded = false }
                            ) {
                                wallets.forEach { wallet ->
                                    val formattedBalance = String.format(Locale.getDefault(), "%,.2f %s", wallet.balance, CurrencyFormatter.getSymbol(wallet.currency))
                                    DropdownMenuItem(
                                        text = { Text("${wallet.name} ($formattedBalance)") },
                                        onClick = {
                                            if (isIncome) {
                                                selectedToWallet = wallet
                                            } else {
                                                selectedFromWallet = wallet
                                            }
                                            singleWalletExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Категория
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showCategorySelectDialog = true }
                        ) {
                            OutlinedTextField(
                                value = selectedCategory?.name ?: "Категория",
                                onValueChange = {},
                                readOnly = true,
                                enabled = false,
                                label = { Text("Категория") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Выбрать категорию"
                                    )
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    disabledTextColor = MaterialTheme.colorScheme.onSurface,
                                    disabledBorderColor = MaterialTheme.colorScheme.outline,
                                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. РАЗДЕЛ ТЕГОВ (поднят сразу под Кошелек / Категорию!)
                Text(
                    text = "Теги",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = tagSearchQuery,
                    onValueChange = { tagSearchQuery = it },
                    placeholder = { Text("Найти или создать тег...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Поиск тегов",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (tagSearchQuery.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                IconButton(
                                    onClick = { tagSearchQuery = "" },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Очистить запрос тега",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val cleanQuery = tagSearchQuery.trim().removePrefix("#")
                                        if (cleanQuery.isNotBlank()) {
                                            val existingTag = allTags.find { it.name.equals(cleanQuery, ignoreCase = true) }
                                            if (existingTag != null) {
                                                selectedTagIds = selectedTagIds + existingTag.id
                                                tagSearchQuery = ""
                                            } else {
                                                onCreateNewTag?.invoke(cleanQuery) { createdId ->
                                                    selectedTagIds = selectedTagIds + createdId
                                                }
                                                tagSearchQuery = ""
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Добавить тег",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (displayedTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        displayedTags.forEach { tag ->
                            val isSelected = selectedTagIds.contains(tag.id)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedTagIds = if (isSelected) {
                                        selectedTagIds - tag.id
                                    } else {
                                        selectedTagIds + tag.id
                                    }
                                },
                                label = { Text("#${tag.name}") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (tagSearchQuery.isNotBlank()) {
                    Text(
                        text = "Тег «#${tagSearchQuery.trim().removePrefix("#")}» не найден. Нажмите «+», чтобы создать его.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5. ДАТА/ВРЕМЯ И КОММЕНТАРИЙ (опущены в самый низ)
                DateTimePickerField(
                    selectedTimestamp = selectedDateMillis,
                    onTimestampSelected = { selectedDateMillis = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Комментарий (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = isFormValid,
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@TextButton
                    val isNew = !resolvedIsEditing || isDuplicating
                    when (selectedType) {
                        TransactionType.EXPENSE -> {
                            val wallet = selectedFromWallet ?: return@TextButton
                            onConfirm(
                                amount,
                                TransactionType.EXPENSE,
                                wallet.id,
                                null,
                                selectedCategory?.id,
                                comment.ifBlank { null },
                                selectedDateMillis,
                                selectedTagIds.toList(),
                                isNew
                            )
                        }
                        TransactionType.INCOME -> {
                            val wallet = selectedToWallet ?: selectedFromWallet ?: return@TextButton
                            onConfirm(
                                amount,
                                TransactionType.INCOME,
                                null,
                                wallet.id,
                                selectedCategory?.id,
                                comment.ifBlank { null },
                                selectedDateMillis,
                                selectedTagIds.toList(),
                                isNew
                            )
                        }
                        TransactionType.TRANSFER -> {
                            val from = selectedFromWallet ?: return@TextButton
                            val to = selectedToWallet ?: return@TextButton
                            if (from.id == to.id) return@TextButton
                            onConfirm(
                                amount,
                                TransactionType.TRANSFER,
                                from.id,
                                to.id,
                                null,
                                comment.ifBlank { null },
                                selectedDateMillis,
                                selectedTagIds.toList(),
                                isNew
                            )
                        }
                    }
                }
            ) {
                Text(if (resolvedIsEditing && !isDuplicating) "Сохранить" else "Создать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )

    // Отдельный диалог выбора категории с поиском и клавиатурой
    if (showCategorySelectDialog) {
        CategorySelectionDialog(
            categories = filteredCategories,
            onCategorySelected = { selectedCategory = it },
            onDismiss = { showCategorySelectDialog = false }
        )
    }
}

/**
 * Отдельный диалог выбора категории с поиском и автоматическим вызовом клавиатуры.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorySelectionDialog(
    categories: List<CategoryEntity>,
    onCategorySelected: (CategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    val filtered = remember(categories, searchQuery) {
        if (searchQuery.isBlank()) {
            categories
        } else {
            val q = searchQuery.trim().lowercase(Locale.getDefault())
            categories.filter { it.name.lowercase(Locale.getDefault()).contains(q) }
        }
    }

    LaunchedEffect(Unit) {
        delay(100)
        runCatching { searchFocusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбор категории") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Поле поиска категории с кнопкой очистки и фокусом
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск категории...") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Очистить",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester)
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (filtered.isEmpty()) {
                    Text(
                        text = "Категории не найдены",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.id }) { category ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onCategorySelected(category)
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(18.dp),
                                    shape = CircleShape,
                                    color = parseColorHex(category.color)
                                ) {}
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

/**
 * Компонент выбора даты и времени операции.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerField(
    selectedTimestamp: Long,
    onTimestampSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    var pendingDateCalendar by remember { mutableStateOf<Calendar?>(null) }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("ru")) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = dateFormat.format(Date(selectedTimestamp)),
            onValueChange = {},
            readOnly = true,
            label = { Text("Дата и время") },
            trailingIcon = {
                IconButton(onClick = { showDatePicker = true }) {
                    Icon(imageVector = Icons.Default.DateRange, contentDescription = "Выбрать дату")
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showDatePicker = true }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedTimestamp
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = millis
                            }
                            val localCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, cal.get(Calendar.YEAR))
                                set(Calendar.MONTH, cal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, cal.get(Calendar.DAY_OF_MONTH))
                            }
                            pendingDateCalendar = localCal
                            showDatePicker = false
                            showTimePicker = true
                        }
                    }
                ) {
                    Text("Далее")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Отмена")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialCal = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
        val timePickerState = rememberTimePickerState(
            initialHour = initialCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = initialCal.get(Calendar.MINUTE),
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Выберите время") },
            text = {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cal = pendingDateCalendar ?: Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
                        cal.set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                        cal.set(Calendar.MINUTE, timePickerState.minute)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)

                        onTimestampSelected(cal.timeInMillis)
                        showTimePicker = false
                    }
                ) {
                    Text("Готово")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
