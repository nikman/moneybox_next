package com.niku.wallets.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.niku.moneybox.core.database.AppDatabase
import com.niku.moneybox.core.database.backup.BackupManager
import com.niku.moneybox.core.database.csv.CsvImporter
import com.niku.moneybox.core.database.dao.CategoryDao
import com.niku.moneybox.core.database.dao.TransactionDao
import com.niku.moneybox.core.database.dao.WalletDao
import com.niku.moneybox.core.database.model.CategoryEntity
import com.niku.moneybox.core.database.model.CategoryType
import com.niku.moneybox.core.database.model.PaymentTemplateEntity
import com.niku.moneybox.core.database.model.TagEntity
import com.niku.moneybox.core.database.model.TemplateWithTags
import com.niku.moneybox.core.database.model.TransactionEntity
import com.niku.moneybox.core.database.model.TransactionType
import com.niku.moneybox.core.database.model.TransactionWithTags
import com.niku.moneybox.core.database.model.WalletEntity
import com.niku.moneybox.core.database.model.WalletType
import com.niku.preferences.AppPreferences
import com.niku.preferences.CurrencyFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Состояние UI для экрана управления кошельками и поиска.
 */
data class WalletsUiState(
    val wallets: List<WalletEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val transactionsWithTags: List<TransactionWithTags> = emptyList(),
    val filteredTransactionsWithTags: List<TransactionWithTags> = emptyList(),
    val searchSummary: SearchSummary = SearchSummary(),
    val filterState: TransactionFilterState = TransactionFilterState(),
    val categories: List<CategoryEntity> = emptyList(),
    val templates: List<PaymentTemplateEntity> = emptyList(),
    val templatesWithTags: List<TemplateWithTags> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val defaultCurrency: String = "RUB",
    val cachedRates: Map<String, Double> = emptyMap(),
    val totalBalance: Double = 0.0,
    val isLoading: Boolean = false,
    val userMessage: String? = null
)

/**
 * ViewModel для управления кошельками, транзакциями, переводами, шаблонами, тегами, поиском и фильтрами.
 */
class WalletsViewModel(
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val database: AppDatabase,
    private val appPreferences: AppPreferences
) : ViewModel() {

    private val templateDao = database.paymentTemplateDao()
    private val backupManager = BackupManager(database)

    private val walletsFlow = walletDao.getWalletsFlow()
    private val transactionsWithTagsFlow = transactionDao.getTransactionsWithTagsFlow()
    private val categoriesFlow = categoryDao.getCategoriesFlow()
    private val templatesFlow = templateDao.getTemplatesWithTagsFlow()
    private val tagsFlow = transactionDao.getTagsFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterState = MutableStateFlow(TransactionFilterState())
    val filterState: StateFlow<TransactionFilterState> = _filterState.asStateFlow()

    /**
     * Основной StateFlow состояния экрана с реактивной фильтрацией в фоновом потоке.
     */
    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<WalletsUiState> = combine(
        walletsFlow,
        transactionsWithTagsFlow,
        categoriesFlow,
        templatesFlow,
        tagsFlow,
        appPreferences.defaultCurrency,
        appPreferences.cachedRates,
        _filterState
    ) { flows ->
        val wallets = flows[0] as List<WalletEntity>
        val txsWithTags = flows[1] as List<TransactionWithTags>
        val categories = flows[2] as List<CategoryEntity>
        val templatesWithTags = flows[3] as List<TemplateWithTags>
        val tags = flows[4] as List<TagEntity>
        val defaultCurrency = flows[5] as String
        val rates = flows[6] as Map<String, Double>
        val filter = flows[7] as TransactionFilterState

        val walletMap = wallets.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }

        // Фильтрация транзакций
        val filtered = txsWithTags.filter { txWithTags ->
            val tx = txWithTags.transaction
            val category = tx.categoryId?.let { categoryMap[it] }
            val fromWallet = tx.fromWalletId?.let { walletMap[it] }
            val toWallet = tx.toWalletId?.let { walletMap[it] }
            val txTags = txWithTags.tags

            // 1. Текстовый поиск (по комментарию, названию категории, названию кошелька или имени тега)
            val matchesQuery = if (filter.searchQuery.isBlank()) {
                true
            } else {
                val q = filter.searchQuery.trim().lowercase(Locale.getDefault())
                val commentMatch = tx.comment?.lowercase(Locale.getDefault())?.contains(q) == true
                val categoryMatch = category?.name?.lowercase(Locale.getDefault())?.contains(q) == true
                val fromWalletMatch = fromWallet?.name?.lowercase(Locale.getDefault())?.contains(q) == true
                val toWalletMatch = toWallet?.name?.lowercase(Locale.getDefault())?.contains(q) == true
                val tagMatch = txTags.any { it.name.lowercase(Locale.getDefault()).contains(q) }
                commentMatch || categoryMatch || fromWalletMatch || toWalletMatch || tagMatch
            }

            // 2. Тип операции
            val matchesType = filter.transactionType == null || tx.type == filter.transactionType

            // 3. Кошельки (учитываем как fromWalletId, так и toWalletId)
            val matchesWallet = filter.selectedWalletIds.isEmpty() ||
                (tx.fromWalletId != null && tx.fromWalletId in filter.selectedWalletIds) ||
                (tx.toWalletId != null && tx.toWalletId in filter.selectedWalletIds)

            // 4. Категории
            val matchesCategory = filter.selectedCategoryIds.isEmpty() ||
                (tx.categoryId != null && tx.categoryId in filter.selectedCategoryIds)

            // 5. Теги
            val matchesTag = filter.selectedTagIds.isEmpty() ||
                txTags.any { it.id in filter.selectedTagIds }

            // 6. Период
            val matchesPeriod = when (filter.selectedPeriod) {
                PeriodFilter.ALL -> true
                PeriodFilter.WEEK -> {
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    tx.date >= cal.timeInMillis
                }
                PeriodFilter.MONTH -> {
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    tx.date >= cal.timeInMillis
                }
                PeriodFilter.YEAR -> {
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    tx.date >= cal.timeInMillis
                }
                PeriodFilter.CUSTOM -> {
                    val start = filter.startDate ?: 0L
                    val end = filter.endDate ?: Long.MAX_VALUE
                    tx.date in start..end
                }
            }

            matchesQuery && matchesType && matchesWallet && matchesCategory && matchesTag && matchesPeriod
        }

        // Расчет сводки по выборке (в основную валюту defaultCurrency)
        var totalExp = 0.0
        var totalInc = 0.0
        filtered.forEach { txWithTags ->
            val tx = txWithTags.transaction
            val walletCurrency = (tx.fromWalletId?.let { walletMap[it]?.currency }
                ?: tx.toWalletId?.let { walletMap[it]?.currency }) ?: defaultCurrency
            val convertedAmount = CurrencyFormatter.convert(tx.amount, walletCurrency, defaultCurrency, rates)

            when (tx.type) {
                TransactionType.EXPENSE -> totalExp += convertedAmount
                TransactionType.INCOME -> totalInc += convertedAmount
                TransactionType.TRANSFER -> {}
            }
        }

        val searchSummary = SearchSummary(
            foundCount = filtered.size,
            totalExpense = totalExp,
            totalIncome = totalInc
        )

        val transactions = txsWithTags.map { it.transaction }
        val templates = templatesWithTags.map { it.template }

        // Исключаем кошельки с флагом excludeFromBalance из общего итогового баланса
        val total = wallets
            .filter { !it.excludeFromBalance }
            .sumOf { wallet ->
                CurrencyFormatter.convert(wallet.balance, wallet.currency, defaultCurrency, rates)
            }

        WalletsUiState(
            wallets = wallets,
            transactions = transactions,
            transactionsWithTags = txsWithTags,
            filteredTransactionsWithTags = filtered,
            searchSummary = searchSummary,
            filterState = filter,
            categories = categories,
            templates = templates,
            templatesWithTags = templatesWithTags,
            tags = tags,
            defaultCurrency = defaultCurrency,
            cachedRates = rates,
            totalBalance = total,
            isLoading = false
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WalletsUiState(isLoading = true)
    )

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun updatePeriodFilter(period: PeriodFilter, startDate: Long? = null, endDate: Long? = null) {
        _filterState.value = _filterState.value.copy(
            selectedPeriod = period,
            startDate = startDate,
            endDate = endDate
        )
    }

    fun toggleWalletFilter(walletId: Long) {
        val current = _filterState.value.selectedWalletIds
        val updated = if (walletId in current) current - walletId else current + walletId
        _filterState.value = _filterState.value.copy(selectedWalletIds = updated)
    }

    fun toggleCategoryFilter(categoryId: Long) {
        val current = _filterState.value.selectedCategoryIds
        val updated = if (categoryId in current) current - categoryId else current + categoryId
        _filterState.value = _filterState.value.copy(selectedCategoryIds = updated)
    }

    fun toggleTagFilter(tagId: Long) {
        val current = _filterState.value.selectedTagIds
        val updated = if (tagId in current) current - tagId else current + tagId
        _filterState.value = _filterState.value.copy(selectedTagIds = updated)
    }

    fun setTransactionTypeFilter(type: TransactionType?) {
        _filterState.value = _filterState.value.copy(transactionType = type)
    }

    fun resetFilters() {
        _searchQuery.value = ""
        _filterState.value = TransactionFilterState()
    }

    fun createTag(name: String, onCreated: ((Long) -> Unit)? = null) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val tagId = transactionDao.insertTag(TagEntity(name = cleanName))
                onCreated?.invoke(tagId)
            }
        }
    }

    fun createTemplate(
        name: String,
        type: TransactionType,
        walletId: Long,
        categoryId: Long?,
        amount: Double,
        tagIds: List<Long>
    ) {
        viewModelScope.launch {
            runCatching {
                val template = PaymentTemplateEntity(
                    name = name,
                    walletId = walletId,
                    categoryId = categoryId,
                    amount = amount,
                    type = type
                )
                templateDao.insertTemplateWithTags(template, tagIds)
            }
        }
    }

    fun updateTemplate(
        template: PaymentTemplateEntity,
        tagIds: List<Long>
    ) {
        viewModelScope.launch {
            runCatching {
                templateDao.updateTemplateWithTags(template, tagIds)
            }
        }
    }

    fun deleteTemplate(template: PaymentTemplateEntity) {
        viewModelScope.launch {
            runCatching {
                templateDao.deleteTemplate(template)
            }
        }
    }

    fun addCategory(name: String, type: CategoryType, icon: String, color: String) {
        viewModelScope.launch {
            runCatching {
                val category = CategoryEntity(
                    name = name,
                    type = type,
                    icon = icon,
                    color = color
                )
                categoryDao.insertCategory(category)
            }
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            runCatching {
                categoryDao.deleteCategory(category)
            }
        }
    }

    fun createWallet(
        name: String,
        type: WalletType,
        currency: String = "RUB",
        initialBalance: Double = 0.0,
        excludeFromBalance: Boolean = false,
        sortOrder: Int = 0
    ) {
        viewModelScope.launch {
            runCatching {
                val wallet = WalletEntity(
                    name = name,
                    type = type,
                    currency = currency,
                    balance = initialBalance,
                    excludeFromBalance = excludeFromBalance,
                    sortOrder = sortOrder
                )
                walletDao.insertWallet(wallet)
            }
        }
    }

    fun updateWallet(wallet: WalletEntity) {
        viewModelScope.launch {
            runCatching {
                walletDao.updateWallet(wallet)
            }
        }
    }

    fun updateWallets(wallets: List<WalletEntity>) {
        viewModelScope.launch {
            runCatching {
                walletDao.updateWallets(wallets)
            }
        }
    }

    fun deleteWallet(walletId: Long) {
        viewModelScope.launch {
            runCatching {
                walletDao.deleteWalletWithTransactions(walletId)
            }
        }
    }

    fun addTransaction(
        amount: Double,
        type: TransactionType,
        fromWalletId: Long?,
        toWalletId: Long?,
        categoryId: Long? = null,
        comment: String? = null,
        date: Long = System.currentTimeMillis(),
        selectedTagIds: List<Long> = emptyList()
    ) {
        viewModelScope.launch {
            runCatching {
                val transaction = TransactionEntity(
                    fromWalletId = fromWalletId,
                    toWalletId = toWalletId,
                    amount = amount,
                    type = type,
                    categoryId = categoryId,
                    date = date,
                    comment = comment
                )
                transactionDao.insertTransactionWithTags(transaction, selectedTagIds)
            }
        }
    }

    fun addTransaction(
        amount: Double,
        type: TransactionType,
        walletId: Long,
        categoryId: Long? = null,
        comment: String? = null,
        date: Long = System.currentTimeMillis(),
        selectedTagIds: List<Long> = emptyList()
    ) {
        addTransaction(
            amount = amount,
            type = type,
            fromWalletId = if (type == TransactionType.EXPENSE) walletId else null,
            toWalletId = if (type == TransactionType.INCOME) walletId else null,
            categoryId = categoryId,
            comment = comment,
            date = date,
            selectedTagIds = selectedTagIds
        )
    }

    fun deleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            runCatching {
                transactionDao.deleteTransactionAndRevertBalance(transaction)
            }
        }
    }

    fun updateTransaction(
        oldTransaction: TransactionEntity,
        newTransaction: TransactionEntity,
        selectedTagIds: List<Long> = emptyList()
    ) {
        viewModelScope.launch {
            runCatching {
                transactionDao.updateTransactionWithTags(oldTransaction, newTransaction, selectedTagIds)
            }
        }
    }

    fun transferBetweenWallets(
        fromWalletId: Long,
        toWalletId: Long,
        amount: Double,
        comment: String? = null,
        date: Long = System.currentTimeMillis()
    ) {
        if (fromWalletId == toWalletId) return

        viewModelScope.launch {
            runCatching {
                val transferTransaction = TransactionEntity(
                    fromWalletId = fromWalletId,
                    toWalletId = toWalletId,
                    amount = amount,
                    type = TransactionType.TRANSFER,
                    categoryId = null,
                    date = date,
                    comment = comment ?: "Перевод между счетами"
                )
                transactionDao.insertTransactionAndUpdateBalance(transferTransaction)
            }
        }
    }

    fun exportBackup(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для записи")
                backupManager.exportBackup(outputStream).getOrThrow()
            }.onSuccess {
                onResult(true, "Резервная копия успешно экспортирована")
            }.onFailure { error ->
                onResult(false, "Ошибка экспорта: ${error.localizedMessage}")
            }
        }
    }

    fun importBackup(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для чтения")
                backupManager.importBackup(inputStream).getOrThrow()
            }.onSuccess {
                onResult(true, "Данные базы успешно восстановлены")
            }.onFailure { error ->
                onResult(false, "Ошибка импорта: ${error.localizedMessage}")
            }
        }
    }

    fun importCsv(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть CSV файл для чтения")
                val csvImporter = CsvImporter(database)
                csvImporter.importCsv(inputStream).getOrThrow()
            }.onSuccess { result ->
                val message = "Успешно импортировано из CSV:\n• Операций: ${result.transactionsCount}\n• Счетов: ${result.walletsCount}\n• Категорий: ${result.categoriesCount}\n• Тегов: ${result.tagsCount}"
                onResult(true, message)
            }.onFailure { error ->
                onResult(false, "Ошибка импорта CSV: ${error.localizedMessage}")
            }
        }
    }
}

/**
 * Фабрика ViewModel.
 */
class WalletsViewModelFactory(
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val database: AppDatabase,
    private val appPreferences: AppPreferences
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WalletsViewModel::class.java)) {
            return WalletsViewModel(walletDao, transactionDao, categoryDao, database, appPreferences) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}
