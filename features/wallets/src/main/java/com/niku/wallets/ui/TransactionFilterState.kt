package com.niku.wallets.ui

import com.niku.moneybox.core.database.model.TransactionType

/**
 * Варианты быстрого фильтра по периоду времени.
 */
enum class PeriodFilter(val title: String) {
    ALL("Всё время"),
    WEEK("Неделя"),
    MONTH("Месяц"),
    YEAR("Год"),
    CUSTOM("Свой период")
}

/**
 * Сводка по результатам поиска и фильтрации транзакций.
 */
data class SearchSummary(
    val foundCount: Int = 0,
    val totalExpense: Double = 0.0,
    val totalIncome: Double = 0.0
)

/**
 * Состояние многокритериальных фильтров транзакций.
 */
data class TransactionFilterState(
    val searchQuery: String = "",
    val selectedPeriod: PeriodFilter = PeriodFilter.ALL,
    val startDate: Long? = null,
    val endDate: Long? = null,
    val selectedWalletIds: Set<Long> = emptySet(),
    val selectedCategoryIds: Set<Long> = emptySet(),
    val selectedTagIds: Set<Long> = emptySet(),
    val transactionType: TransactionType? = null
) {
    /**
     * Количество активных фильтров (для отображения бейджа).
     */
    val activeFiltersCount: Int
        get() {
            var count = 0
            if (searchQuery.isNotBlank()) count++
            if (selectedPeriod != PeriodFilter.ALL) count++
            if (selectedWalletIds.isNotEmpty()) count++
            if (selectedCategoryIds.isNotEmpty()) count++
            if (selectedTagIds.isNotEmpty()) count++
            if (transactionType != null) count++
            return count
        }
}
