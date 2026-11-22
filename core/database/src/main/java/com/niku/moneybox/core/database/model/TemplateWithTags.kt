package com.niku.moneybox.core.database.model

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

/**
 * Модель шаблона платежа со списком привязанных к нему тегов.
 */
data class TemplateWithTags(
    @Embedded
    val template: PaymentTemplateEntity,

    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TemplateTagCrossRef::class,
            parentColumn = "templateId",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity>
)
