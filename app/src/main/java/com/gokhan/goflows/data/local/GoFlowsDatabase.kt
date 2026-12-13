package com.gokhan.goflows.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.gokhan.goflows.data.local.dao.CategoryDao
import com.gokhan.goflows.data.local.dao.TransactionDao
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.local.entity.TransactionEntity
import java.util.concurrent.ConcurrentHashMap

@Database(
    entities = [CategoryEntity::class, SubCategoryEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class GoFlowsDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        // Her kullanıcının ayrı veritabanı dosyası vardır (bkz. UserDataStore.databaseName).
        private val instances = ConcurrentHashMap<String, GoFlowsDatabase>()

        fun getInstance(context: Context, userId: String): GoFlowsDatabase {
            val name = UserDataStore.databaseName(userId)
            return instances[name] ?: synchronized(this) {
                instances.getOrPut(name) {
                    Room.databaseBuilder(
                        context.applicationContext,
                        GoFlowsDatabase::class.java,
                        name
                    ).build()
                }
            }
        }
    }
}
