package com.niku.wallets.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.niku.moneybox.core.database.model.CategoryEntity
import com.niku.moneybox.core.database.model.CategoryType
import com.niku.moneybox.core.database.model.PaymentTemplateEntity
import com.niku.moneybox.core.database.model.TagEntity
import com.niku.moneybox.core.database.model.TransactionType
import com.niku.moneybox.core.database.model.WalletEntity
import com.niku.preferences.CurrencyFormatter
import java.util.Locale

/**
 * Диалог создания или редактирования шаблона платежа с поддержкой тегов и удобным вводом.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTemplateDialog(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    allTags: List<TagEntity> = emptyList(),
    initialTemplate: PaymentTemplateEntity? = null,
    initialSelectedTagIds: List<Long> = emptyList(),
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onCreateNewTag: ((name: String, onCreated: (Long) -> Unit) -> Unit)? = null,
    onConfirm: (name: String, type: TransactionType, walletId: Long, categoryId: Long?, amount: Double, tagIds: List<Long>) -> Unit
) {
    var name by remember { mutableStateOf(initialTemplate?.name ?: "") }
    var selectedType by remember { mutableStateOf(initialTemplate?.type ?: TransactionType.EXPENSE) }
    var selectedWallet by remember {
        mutableStateOf(wallets.find { it.id == initialTemplate?.walletId } ?: wallets.firstOrNull())
    }
    var selectedCategory by remember {
        mutableStateOf(categories.find { it.id == initialTemplate?.categoryId })
    }
    var amountText by remember { mutableStateOf(initialTemplate?.amount?.toString() ?: "") }

    var selectedTagIds by remember { mutableStateOf(initialSelectedTagIds.toSet()) }
    var tagSearchQuery by remember { mutableStateOf("") }
    var categorySearchQuery by remember { mutableStateOf("") }

    var walletExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val filteredCategories = remember(categories, selectedType) {
        val targetType = if (selectedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.type == targetType }
    }

    val displayedCategories = remember(filteredCategories, categorySearchQuery) {
        if (categorySearchQuery.isBlank()) {
            filteredCategories
        } else {
            val query = categorySearchQuery.trim().lowercase(Locale.getDefault())
            filteredCategories.filter { it.name.lowercase(Locale.getDefault()).contains(query) }
        }
    }

    val resolvedIsEditing = initialTemplate != null
    val initialAssignedTagIds = remember { initialSelectedTagIds.toSet() }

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

    val displayedTags = remember(orderedTags, tagSearchQuery) {
        if (tagSearchQuery.isBlank()) {
            orderedTags
        } else {
            val query = tagSearchQuery.trim().removePrefix("#").lowercase(Locale.getDefault())
            orderedTags.filter { it.name.lowercase(Locale.getDefault()).contains(query) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = if (initialTemplate != null) "Редактировать шаблон" else "Новый шаблон") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название шаблона (например: Кофе с собой)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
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
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Сумма") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Кошелек с округленным балансом
                ExposedDropdownMenuBox(
                    expanded = walletExpanded,
                    onExpandedChange = { walletExpanded = !walletExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedWallet?.name ?: "Выберите кошелек",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Кошелек") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = walletExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )

                    ExposedDropdownMenu(
                        expanded = walletExpanded,
                        onDismissRequest = { walletExpanded = false }
                    ) {
                        wallets.forEach { wallet ->
                            val formattedBalance = String.format(Locale.getDefault(), "%,.2f %s", wallet.balance, CurrencyFormatter.getSymbol(wallet.currency))
                            DropdownMenuItem(
                                text = { Text("${wallet.name} ($formattedBalance)") },
                                onClick = {
                                    selectedWallet = wallet
                                    walletExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Категория с поиском
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory?.name ?: "Выберите категорию",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Категория") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )

                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = {
                            categoryExpanded = false
                            categorySearchQuery = ""
                        }
                    ) {
                        OutlinedTextField(
                            value = categorySearchQuery,
                            onValueChange = { categorySearchQuery = it },
                            placeholder = { Text("Поиск категории...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (categorySearchQuery.isNotBlank()) {
                                    IconButton(onClick = { categorySearchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Очистить",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )

                        if (displayedCategories.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Категории не найдены", style = MaterialTheme.typography.bodySmall) },
                                onClick = {}
                            )
                        } else {
                            displayedCategories.forEach { category ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                modifier = Modifier.size(16.dp),
                                                shape = CircleShape,
                                                color = parseColorHex(category.color)
                                            ) {}
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(text = category.name, modifier = Modifier.padding(start = 8.dp))
                                        }
                                    },
                                    onClick = {
                                        selectedCategory = category
                                        categoryExpanded = false
                                        categorySearchQuery = ""
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Блок тегов шаблона
                Text(
                    text = "Теги шаблона",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = tagSearchQuery,
                    onValueChange = { tagSearchQuery = it },
                    label = { Text("Поиск или создание тега (#тег)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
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
                                        contentDescription = "Очистить тег",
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
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (displayedTags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(
                    onClick = {
                        val amount = amountText.toDoubleOrNull()
                        val wallet = selectedWallet
                        if (name.isNotBlank() && amount != null && amount > 0 && wallet != null) {
                            onConfirm(
                                name.trim(),
                                selectedType,
                                wallet.id,
                                selectedCategory?.id,
                                amount,
                                selectedTagIds.toList()
                            )
                        }
                    }
                ) {
                    Text(if (initialTemplate != null) "Сохранить" else "Создать")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
