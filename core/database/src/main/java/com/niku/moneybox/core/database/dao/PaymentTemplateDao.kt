package com.niku.moneybox.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.niku.moneybox.core.database.model.PaymentTemplateEntity
import com.niku.moneybox.core.database.model.TemplateTagCrossRef
import com.niku.moneybox.core.database.model.TemplateWithTags
import kotlinx.coroutines.flow.Flow

/**
 * DAO интерфейс для управления шаблонами платежей и их тегами.
 */
@Dao
interface PaymentTemplateDao {

    @Query("SELECT * FROM payment_templates ORDER BY name ASC")
    fun getTemplatesFlow(): Flow<List<PaymentTemplateEntity>>

    @Transaction
    @Query("SELECT * FROM payment_templates ORDER BY name ASC")
    fun getTemplatesWithTagsFlow(): Flow<List<TemplateWithTags>>

    @Query("SELECT * FROM payment_templates")
    suspend fun getAllTemplates(): List<PaymentTemplateEntity>

    @Transaction
    @Query("SELECT * FROM payment_templates")
    suspend fun getAllTemplatesWithTags(): List<TemplateWithTags>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: PaymentTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<PaymentTemplateEntity>): List<Long>

    @Update
    suspend fun updateTemplate(template: PaymentTemplateEntity): Int

    @Delete
    suspend fun deleteTemplate(template: PaymentTemplateEntity): Int

    @Query("DELETE FROM payment_templates")
    suspend fun deleteAllTemplates()

    // ---------- ТЕГИ ШАБЛОНОВ (CROSS REF) ----------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateTagCrossRefs(refs: List<TemplateTagCrossRef>)

    @Query("DELETE FROM template_tag_cross_ref WHERE templateId = :templateId")
    suspend fun deleteTemplateTagCrossRefs(templateId: Long)

    @Query("DELETE FROM template_tag_cross_ref")
    suspend fun deleteAllTemplateTagCrossRefs()

    @Query("SELECT * FROM template_tag_cross_ref")
    suspend fun getAllTemplateTagCrossRefs(): List<TemplateTagCrossRef>

    @Query("SELECT tagId FROM template_tag_cross_ref WHERE templateId = :templateId")
    suspend fun getTagIdsForTemplate(templateId: Long): List<Long>

    // ---------- ТРАНЗАКЦИОННЫЕ МЕТОДЫ ----------

    @Transaction
    suspend fun insertTemplateWithTags(
        template: PaymentTemplateEntity,
        tagIds: List<Long>
    ): Long {
        val templateId = insertTemplate(template)
        if (tagIds.isNotEmpty()) {
            val refs = tagIds.map { tagId -> TemplateTagCrossRef(templateId = templateId, tagId = tagId) }
            insertTemplateTagCrossRefs(refs)
        }
        return templateId
    }

    @Transaction
    suspend fun updateTemplateWithTags(
        template: PaymentTemplateEntity,
        tagIds: List<Long>
    ): Long {
        deleteTemplateTagCrossRefs(template.id)
        updateTemplate(template)
        if (tagIds.isNotEmpty()) {
            val refs = tagIds.map { tagId -> TemplateTagCrossRef(templateId = template.id, tagId = tagId) }
            insertTemplateTagCrossRefs(refs)
        }
        return template.id
    }
}
