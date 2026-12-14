package com.gokhan.goflows.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gokhan.goflows.data.local.dao.AccountDao
import com.gokhan.goflows.data.local.dao.CategoryDao
import com.gokhan.goflows.data.local.dao.TransactionDao
import com.gokhan.goflows.data.local.entity.AccountEntity
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import com.gokhan.goflows.data.local.dao.InvestmentDao
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import java.util.concurrent.ConcurrentHashMap

@Database(
    entities = [CategoryEntity::class, SubCategoryEntity::class, TransactionEntity::class, AccountEntity::class,
        AssetEntity::class, AssetTradeEntity::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class GoFlowsDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun investmentDao(): InvestmentDao

    companion object {
        // Her kullanıcının ayrı veritabanı dosyası vardır (bkz. UserDataStore.databaseName).
        private val instances = ConcurrentHashMap<String, GoFlowsDatabase>()

        /**
         * v1 → v2: hesaplar tablosu ve transfer alanları eklenir. Mevcut işlemler zaten
         * "default" hesabına bağlıdır; o hesap uygulama açılışında ana para birimiyle oluşturulur.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, `currencyCode` TEXT NOT NULL, `openingBalance` REAL NOT NULL, " +
                        "`colorHex` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `transferToAccountId` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `transferToAmount` REAL")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_transferToAccountId` " +
                        "ON `transactions` (`transferToAccountId`)"
                )
            }
        }

        /** v2 → v3: yatırım varlıkları ve alım/satım işlemleri tabloları eklenir. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `assets` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, `symbol` TEXT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, " +
                        "`currencyCode` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_assets_source_symbol_currencyCode` " +
                        "ON `assets` (`source`, `symbol`, `currencyCode`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `asset_trades` (`id` TEXT NOT NULL, `assetId` TEXT NOT NULL, " +
                        "`side` TEXT NOT NULL, `quantity` REAL NOT NULL, `unitPrice` REAL NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, `accountId` TEXT, `cashAmount` REAL, `note` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), FOREIGN KEY(`assetId`) REFERENCES `assets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_asset_trades_assetId` ON `asset_trades` (`assetId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_asset_trades_accountId` ON `asset_trades` (`accountId`)")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        /**
         * Hesap silinirken: örneği önbellekten çıkarır. Kapatılmaz; ekrandaki akışlar ViewModel
         * temizlenene kadar açık bağlantıyı kullanmayı sürdürebilir (dosya silinse de bağlantı çalışır).
         */
        fun forgetInstance(userId: String) {
            synchronized(this) { instances.remove(UserDataStore.databaseName(userId)) }
        }

        fun getInstance(context: Context, userId: String): GoFlowsDatabase {
            val name = UserDataStore.databaseName(userId)
            return instances[name] ?: synchronized(this) {
                instances.getOrPut(name) {
                    Room.databaseBuilder(
                        context.applicationContext,
                        GoFlowsDatabase::class.java,
                        name
                    ).addMigrations(*ALL_MIGRATIONS).build()
                }
            }
        }
    }
}
