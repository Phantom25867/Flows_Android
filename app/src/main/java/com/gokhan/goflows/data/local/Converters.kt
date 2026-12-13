package com.gokhan.goflows.data.local

import androidx.room.TypeConverter
import com.gokhan.goflows.data.model.TransactionType

class Converters {
    @TypeConverter
    fun transactionTypeToString(value: TransactionType): String = value.name

    @TypeConverter
    fun stringToTransactionType(value: String): TransactionType =
        runCatching { TransactionType.valueOf(value) }.getOrDefault(TransactionType.EXPENSE)
}
