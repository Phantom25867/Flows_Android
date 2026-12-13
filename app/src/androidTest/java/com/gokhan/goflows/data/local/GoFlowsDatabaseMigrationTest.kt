package com.gokhan.goflows.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Eski veritabanlarının mevcut kayıtlar bozulmadan güncel sürüme taşındığını doğrular. */
@RunWith(AndroidJUnit4::class)
class GoFlowsDatabaseMigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GoFlowsDatabase::class.java
    )

    @Test
    fun v2den_v3e_gecis_hesaplari_korur_ve_yatirim_tablolarini_ekler() {
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO accounts (id, name, type, currencyCode, openingBalance, colorHex, sortOrder, isArchived, createdAt) " +
                    "VALUES ('eur', 'Euro', 'BANK', 'EUR', 500.0, '#10B981', 1, 0, 1700000000000)"
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 3, true, GoFlowsDatabase.MIGRATION_2_3).apply {
            execSQL(
                "INSERT INTO assets (id, kind, source, symbol, name, unit, currencyCode, sortOrder, createdAt) " +
                    "VALUES ('a1', 'GOLD', 'ALTINKAYNAK', 'tr_quarter', '', 'PIECE', 'TRY', 0, 1)"
            )
            execSQL(
                "INSERT INTO asset_trades (id, assetId, side, quantity, unitPrice, timestamp, accountId, cashAmount, note) " +
                    "VALUES ('t1', 'a1', 'BUY', 2.0, 10000.0, 1, 'eur', 400.0, '')"
            )
            // Varlık silinince işlemleri de silinir (CASCADE).
            execSQL("PRAGMA foreign_keys = ON")
            execSQL("DELETE FROM assets WHERE id = 'a1'")
            query("SELECT COUNT(*) FROM asset_trades").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            query("SELECT openingBalance FROM accounts WHERE id = 'eur'").use { cursor ->
                cursor.moveToFirst()
                assertEquals(500.0, cursor.getDouble(0), 0.0)
            }
            close()
        }
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(dbName)
    }

    @Test
    fun v1den_v2ye_gecis_kayitlari_korur() {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO categories (id, type, nameKey, iconName, colorHex, isCustom, sortOrder) " +
                    "VALUES ('exp_dining', 'EXPENSE', 'exp_dining', 'restaurant', '#D97A66', 0, 0)"
            )
            execSQL(
                "INSERT INTO transactions (id, title, amount, currencyCode, type, categoryId, subCategoryId, " +
                    "accountId, timestamp, note, isRecurring, recurringPeriod, receiptUri, paymentMethod, " +
                    "isAiScanned, recurringDayOfWeek, recurringDayOfMonth, recurringId) VALUES " +
                    "('t1', 'Market', 250.5, 'TRY', 'EXPENSE', 'exp_dining', NULL, 'default', 1700000000000, " +
                    "'', 0, NULL, NULL, 'CASH', 0, 1, 1, NULL)"
            )
            close()
        }

        // Room, geçiş sonrası şemanın v2 varlıklarıyla birebir aynı olduğunu da denetler.
        helper.runMigrationsAndValidate(dbName, 2, true, GoFlowsDatabase.MIGRATION_1_2).close()
        helper.runMigrationsAndValidate(dbName, 3, true, GoFlowsDatabase.MIGRATION_2_3).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, GoFlowsDatabase::class.java, dbName)
            .addMigrations(*GoFlowsDatabase.ALL_MIGRATIONS)
            .build()
        try {
            val stored = runBlocking { db.transactionDao().getAllTransactions() }
            assertEquals(1, stored.size)
            assertEquals("Market", stored[0].title)
            assertEquals(250.5, stored[0].amount, 0.0)
            assertEquals("default", stored[0].accountId)
            assertNull(stored[0].transferToAccountId)
            assertEquals(0, runBlocking { db.accountDao().count() })
            assertEquals(0, runBlocking { db.investmentDao().getAssets().size })
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
