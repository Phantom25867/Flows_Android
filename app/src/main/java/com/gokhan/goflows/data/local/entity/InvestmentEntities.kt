package com.gokhan.goflows.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Takip edilen yatırım varlığı (altın, gümüş, hisse, kripto).
 * [source] + [symbol] fiyatın nereden alınacağını söyler: altın için katalog ürün kimliği
 * ("tr_quarter", "xau_gram"), hisse için Yahoo sembolü ("THYAO.IS"), kripto için CoinGecko kimliği.
 * [currencyCode] maliyetin ve alım/satım fiyatlarının tutulduğu birimdir.
 */
@Entity(tableName = "assets", indices = [Index(value = ["source", "symbol", "currencyCode"], unique = true)])
data class AssetEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val source: String,
    val symbol: String,
    val name: String,
    val unit: String,
    val currencyCode: String,
    val sortOrder: Int,
    val createdAt: Long
)

/**
 * Alım veya satım. [unitPrice] varlığın biriminde ([AssetEntity.currencyCode]).
 * [accountId] verilmişse ödeme o hesaptan çıkar (alım) ya da o hesaba girer (satış);
 * [cashAmount] hesabın kendi birimindeki tutardır.
 */
@Entity(
    tableName = "asset_trades",
    foreignKeys = [
        ForeignKey(
            entity = AssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["assetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("assetId"), Index("accountId")]
)
data class AssetTradeEntity(
    @PrimaryKey val id: String,
    val assetId: String,
    val side: String,
    val quantity: Double,
    val unitPrice: Double,
    val timestamp: Long,
    val accountId: String?,
    val cashAmount: Double?,
    val note: String
)
