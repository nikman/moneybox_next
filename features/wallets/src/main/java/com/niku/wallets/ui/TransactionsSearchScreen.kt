package com.niku.wallets.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.niku.moneybox.core.database.model.TransactionEntity
import com.niku.moneybox.core.database.model.TransactionType
import com.niku.preferences.CurrencyFormatter
import com.niku.wallets.ui.dialogs.AddTransactionDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Экран поиска и многокритериальной фильтрации транзакций.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionsSearchScreen(
    viewModel: WalletsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsState()
    val filterState by viewModel.filterState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val summary = uiState.searchSummary
    val transactions = uiState.filteredTransactionsWithTags

    var searchQueryText by rememberSaveable { mutableStateOf(searchQuery) }

    // Реактивная синхронизация текстового поля при внешнем сбросе строки поиска во ViewModel
    LaunchedEffect(searchQuery) {
        if (searchQueryText != searchQuery) {
            searchQueryText = searchQuery
        }
    }

    // Передача мгновенных изменений текстового ввода во ViewModel
    LaunchedEffect(searchQueryText) {
        if (searchQueryText != searchQuery) {
            viewModel.updateSearchQuery(searchQueryText)
        }
    }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showCustomDateDialog by remember { mutableStateOf(false) }

    var pendingEditTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var pendingCopyTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var pendingDeleteTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    val categoryMap = remember(uiState.categories) { uiState.categories.associateBy { it.id } }
    val walletMap = remember(uiState.wallets) { uiState.wallets.associateBy { it.id } }
    val txWithTagsMap = remember(uiState.transactionsWithTags) { uiState.transactionsWithTags.associateBy { it.transaction.id } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = searchQueryText,
                        onValueChange = { searchQueryText = it },
                        placeholder = { Text("Поиск операций...") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(imageVector = Icons.Default.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (searchQueryText.isNotBlank()) {
                                IconButton(onClick = {
                                    searchQueryText = ""
                                    viewModel.updateSearchQuery("")
                                }) {
                                    Icon(imageVector = Icons.Default.Clear, contentDescription = "Очистить")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (filterState.activeFiltersCount > 0) {
                                    Badge { Text("${filterState.activeFiltersCount}") }
                                }
                            }
                        ) {
                            Icon(imageVector = Icons.Default.FilterList, contentDescription = "Фильтры")
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Плашка итогов выборки
            SearchSummaryBanner(
                summary = summary,
                currencySymbol = CurrencyFormatter.getSymbol(uiState.defaultCurrency),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // Список найденных транзакций
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (transactions.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Операции не найдены",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Попробуйте изменить поисковый запрос или параметры фильтрации.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                } else {
                    items(transactions, key = { it.transaction.id }) { txWithTags ->
                        val transaction = txWithTags.transaction
                        val category = transaction.categoryId?.let { categoryMap[it] }
                        val walletCurrency = (transaction.fromWalletId ?: transaction.toWalletId)?.let { walletMap[it]?.currency } ?: uiState.defaultCurrency
                        val tags = txWithTags.tags

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dismissValue ->
                                if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                    pendingDeleteTransaction = transaction
                                    false
                                } else {
                                    false
                                }
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            backgroundContent = {
                                val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    Color.Transparent
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(color, shape = RoundedCornerShape(12.dp))
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Удалить",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            },
                            content = {
                                TransactionItem(
                                    transaction = transaction,
                                    category = category,
                                    tags = tags,
                                    walletCurrency = walletCurrency,
                                    onClick = { pendingEditTransaction = transaction },
                                    onCopy = { pendingCopyTransaction = transaction }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    // Модальная панель фильтров
    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Фильтры поиска",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    TextButton(
                        onClick = {
                            viewModel.resetFilters()
                            searchQueryText = ""
                        }
                    ) {
                        Text("Сбросить")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Период
                Text("Период", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PeriodFilter.entries.forEach { period ->
                        val isSelected = filterState.selectedPeriod == period
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (period == PeriodFilter.CUSTOM) {
                                    showCustomDateDialog = true
                                } else {
                                    viewModel.updatePeriodFilter(period)
                                }
                            },
                            label = {
                                Text(
                                    if (period == PeriodFilter.CUSTOM && filterState.startDate != null) {
                                        val sdf = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
                                        "${filterState.startDate?.let { sdf.format(Date(it)) }} - ${filterState.endDate?.let { sdf.format(Date(it)) }}"
                                    } else {
                                        period.title
                                    }
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Тип операции
                Text("Тип операции", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val types = listOf(null to "Все", TransactionType.EXPENSE to "Расходы", TransactionType.INCOME to "Доходы", TransactionType.TRANSFER to "Переводы")
                    types.forEach { (type, label) ->
                        FilterChip(
                            selected = filterState.transactionType == type,
                            onClick = { viewModel.setTransactionTypeFilter(type) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Кошельки
                if (uiState.wallets.isNotEmpty()) {
                    Text("Счета / Кошельки", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        uiState.wallets.forEach { wallet ->
                            val isSelected = wallet.id in filterState.selectedWalletIds
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.toggleWalletFilter(wallet.id) },
                                label = { Text(wallet.name) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Категории
                if (uiState.categories.isNotEmpty()) {
                    Text("Категории", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        uiState.categories.forEach { category ->
                            val isSelected = category.id in filterState.selectedCategoryIds
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.toggleCategoryFilter(category.id) },
                                label = { Text(category.name) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Теги
                if (uiState.tags.isNotEmpty()) {
                    Text("Теги", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        uiState.tags.forEach { tag ->
                            val isSelected = tag.id in filterState.selectedTagIds
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.toggleTagFilter(tag.id) },
                                label = { Text("#${tag.name}") }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Диалог выбора произвольного диапазона дат (DateRangePicker)
    if (showCustomDateDialog) {
        val dateRangePickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomDateDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = dateRangePickerState.selectedStartDateMillis
                        val end = dateRangePickerState.selectedEndDateMillis ?: start
                        if (start != null) {
                            viewModel.updatePeriodFilter(PeriodFilter.CUSTOM, start, end)
                        }
                        showCustomDateDialog = false
                    }
                ) {
                    Text("ОК")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDateDialog = false }) {
                    Text("Отмена")
                }
            }
        ) {
            DateRangePicker(state = dateRangePickerState)
        }
    }

    // Диалог редактирования транзакции
    if (pendingEditTransaction != null) {
        val oldTx = pendingEditTransaction!!
        val currentTxTags = txWithTagsMap[oldTx.id]?.tags?.map { it.id } ?: emptyList()

        AddTransactionDialog(
            wallets = uiState.wallets,
            categories = uiState.categories,
            allTags = uiState.tags,
            initialTransaction = oldTx,
            initialSelectedTagIds = currentTxTags,
            isEditing = true,
            onDismiss = { pendingEditTransaction = null },
            onCreateNewTag = { tagName, callback -> viewModel.createTag(tagName, callback) },
            onConfirm = { amount, type, fromWalletId, toWalletId, categoryId, comment, date, tagIds, isNew ->
                if (isNew) {
                    viewModel.addTransaction(amount, type, fromWalletId, toWalletId, categoryId, comment, date, tagIds)
                } else {
                    val newTx = oldTx.copy(
                        amount = amount,
                        type = type,
                        fromWalletId = fromWalletId,
                        toWalletId = toWalletId,
                        categoryId = categoryId,
                        comment = comment,
                        date = date
                    )
                    viewModel.updateTransaction(oldTx, newTx, tagIds)
                }
                pendingEditTransaction = null
            }
        )
    }

    // Диалог копирования транзакции
    if (pendingCopyTransaction != null) {
        val originalTx = pendingCopyTransaction!!
        val currentTxTags = txWithTagsMap[originalTx.id]?.tags?.map { it.id } ?: emptyList()
        val copyTx = originalTx.copy(id = 0L, date = System.currentTimeMillis())

        AddTransactionDialog(
            wallets = uiState.wallets,
            categories = uiState.categories,
            allTags = uiState.tags,
            initialTransaction = copyTx,
            initialSelectedTagIds = currentTxTags,
            isEditing = false,
            initialDate = System.currentTimeMillis(),
            onDismiss = { pendingCopyTransaction = null },
            onCreateNewTag = { tagName, callback -> viewModel.createTag(tagName, callback) },
            onConfirm = { amount, type, fromWalletId, toWalletId, categoryId, comment, date, tagIds, _ ->
                viewModel.addTransaction(amount, type, fromWalletId, toWalletId, categoryId, comment, date, tagIds)
                pendingCopyTransaction = null
            }
        )
    }

    // Диалог подтверждения удаления транзакции
    if (pendingDeleteTransaction != null) {
        val txToDelete = pendingDeleteTransaction!!
        AlertDialog(
            onDismissRequest = { pendingDeleteTransaction = null },
            title = { Text("Удаление операции") },
            text = { Text("Удалить транзакцию на сумму ${txToDelete.amount}? Баланс кошелька будет пересчитан.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pendingDeleteTransaction
                        pendingDeleteTransaction = null
                        target?.let { viewModel.deleteTransaction(it) }
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTransaction = null }) { Text("Отмена") }
            }
        )
    }
}

/**
 * Плашка сводки по результатам поиска и фильтрации.
 */
@Composable
fun SearchSummaryBanner(
    summary: SearchSummary,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Найдено операций: ${summary.foundCount}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Расход: ${String.format(Locale.getDefault(), "-%,.2f %s", summary.totalExpense, currencySymbol)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFC62828)
                )
                Text(
                    text = "Доход: ${String.format(Locale.getDefault(), "+%,.2f %s", summary.totalIncome, currencySymbol)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF2E7D32)
                )
            }
        }
    }
}
