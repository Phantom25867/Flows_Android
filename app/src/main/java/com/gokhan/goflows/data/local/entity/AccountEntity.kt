package com.gokhan.goflows.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Para tutulan yer: nakit, banka, kredi kartı, birikim. Her hesabın kendi para birimi vardır.
 * [name] boşsa (ilk oluşturulan varsayılan hesap) arayüz dilindeki "Ana hesap" adı gösterilir.
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val currencyCode: String,
    val openingBalance: Double,
    val colorHex: String,
    val sortOrder: Int,
    val isArchived: Boolean,
    val createdAt: Long
)
