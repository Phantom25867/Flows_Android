package com.gokhan.goflows.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.gokhan.goflows.data.model.TransactionType

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.NO_ACTION
        ),
        ForeignKey(
            entity = SubCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["subCategoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("categoryId"),
        Index("subCategoryId"),
        Index("accountId"),
        Index("timestamp"),
        Index("transferToAccountId")
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amount: Double,
    val currencyCode: String,
    val type: TransactionType,
    val categoryId: String,
    val subCategoryId: String?,
    val accountId: String,
    val timestamp: Long,
    val note: String,
    val isRecurring: Boolean,
    val recurringPeriod: String?,
    val receiptUri: String?,
    val paymentMethod: String,
    val isAiScanned: Boolean,
    val recurringDayOfWeek: Int,
    val recurringDayOfMonth: Int,
    val recurringId: String?,
    // Yalnızca transferde dolu: paranın girdiği hesap ve o hesabın biriminde giren tutar.
    val transferToAccountId: String? = null,
    val transferToAmount: Double? = null
)
