package com.niku.moneybox.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Связующая сущность для связи "многие-ко-многим" между шаблонами платежей и тегами.
 */
@Entity(
    tableName = "template_tag_cross_ref",
    primaryKeys = ["templateId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = PaymentTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["templateId"]),
        Index(value = ["tagId"])
    ]
)
data class TemplateTagCrossRef(
    @ColumnInfo(name = "templateId")
    val templateId: Long,

    @ColumnInfo(name = "tagId")
    val tagId: Long
)
