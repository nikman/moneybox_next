package com.niku.moneybox.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Реестр безопасных миграций базы данных Room.
 * Содержит все миграции от версии 1 до версии 7.
 */
object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE wallets ADD COLUMN excludeFromBalance INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS payment_templates (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, walletId INTEGER NOT NULL, categoryId INTEGER, amount REAL NOT NULL, type TEXT NOT NULL, FOREIGN KEY(walletId) REFERENCES wallets(id) ON DELETE CASCADE, FOREIGN KEY(categoryId) REFERENCES categories(id) ON DELETE SET NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_templates_walletId ON payment_templates(walletId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_templates_categoryId ON payment_templates(categoryId)")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS tags (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, usageCount INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags(name)")
            db.execSQL("CREATE TABLE IF NOT EXISTS transaction_tag_cross_ref (transactionId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(transactionId, tagId), FOREIGN KEY(transactionId) REFERENCES transactions(id) ON DELETE CASCADE, FOREIGN KEY(tagId) REFERENCES tags(id) ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_tag_cross_ref_transactionId ON transaction_tag_cross_ref(transactionId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_tag_cross_ref_tagId ON transaction_tag_cross_ref(tagId)")
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            try {
                db.execSQL("ALTER TABLE wallets ADD COLUMN excludeFromBalance INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Добавление поля sortOrder в таблицу wallets для ручной сортировки счетов
            db.execSQL("ALTER TABLE wallets ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Создание связующей таблицы многие-ко-многим для шаблонов и тегов
            db.execSQL("CREATE TABLE IF NOT EXISTS template_tag_cross_ref (templateId INTEGER NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY(templateId, tagId), FOREIGN KEY(templateId) REFERENCES payment_templates(id) ON DELETE CASCADE, FOREIGN KEY(tagId) REFERENCES tags(id) ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_template_tag_cross_ref_templateId ON template_tag_cross_ref(templateId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_template_tag_cross_ref_tagId ON template_tag_cross_ref(tagId)")
        }
    }

    /**
     * Массив всех миграций для передачи в Room builder.
     */
    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
    )
}
