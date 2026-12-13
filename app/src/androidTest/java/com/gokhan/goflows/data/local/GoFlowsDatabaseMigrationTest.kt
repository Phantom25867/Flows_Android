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

/** v1 (hesapsız) veritabanının mevcut kayıtlar bozulmadan v2'ye taşındığını doğrular. */
@RunWith(AndroidJUnit4::class)
class GoFlowsDatabaseMigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GoFlowsDatabase::class.java
    )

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
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
