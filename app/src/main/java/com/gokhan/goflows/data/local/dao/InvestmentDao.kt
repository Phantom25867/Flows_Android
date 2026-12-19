package com.gokhan.goflows.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.Transaction
import com.gokhan.goflows.data.local.entity.AssetEntity
import com.gokhan.goflows.data.local.entity.AssetTradeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InvestmentDao {
    @Query("SELECT * FROM assets ORDER BY sortOrder, createdAt")
    fun observeAssets(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM asset_trades ORDER BY timestamp")
    fun observeTrades(): Flow<List<AssetTradeEntity>>

    @Query("SELECT * FROM assets")
    suspend fun getAssets(): List<AssetEntity>

    @Query("SELECT * FROM asset_trades")
    suspend fun getTrades(): List<AssetTradeEntity>

    @Query("SELECT * FROM assets WHERE source = :source AND symbol = :symbol AND currencyCode = :currencyCode LIMIT 1")
    suspend fun findAsset(source: String, symbol: String, currencyCode: String): AssetEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM assets")
    suspend fun nextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAsset(asset: AssetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrade(trade: AssetTradeEntity)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteAsset(id: String)

    @Query("DELETE FROM asset_trades WHERE id = :id")
    suspend fun deleteTrade(id: String)

    @Query("DELETE FROM assets")
    suspend fun deleteAllAssets()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssets(assets: List<AssetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrades(trades: List<AssetTradeEntity>)

    /** Alımı ve gerekirse yeni varlığı tek seferde yazar. */
    @Transaction
    suspend fun saveTrade(asset: AssetEntity?, trade: AssetTradeEntity) {
        asset?.let { upsertAsset(it) }
        upsertTrade(trade)
    }

    /** Yedekten geri yükleme: tüm yatırımları değiştirir (işlemler CASCADE ile silinir). */
    @Transaction
    suspend fun replaceAll(assets: List<AssetEntity>, trades: List<AssetTradeEntity>) {
        deleteAllAssets()
        if (assets.isNotEmpty()) upsertAssets(assets)
        val known = assets.map { it.id }.toSet()
        val valid = trades.filter { it.assetId in known }
        if (valid.isNotEmpty()) upsertTrades(valid)
    }

    /**
     * Buluttan gelen varlıklar için gerçek upsert (satır yerinde güncellenir). REPLACE satırı silip
     * yeniden eklediği için CASCADE ile varlığın bütün alım/satımlarını da silerdi.
     */
    @Upsert
    suspend fun upsertAssetsInPlace(assets: List<AssetEntity>)

    @Query("SELECT * FROM asset_trades WHERE assetId = :assetId")
    suspend fun tradesOf(assetId: String): List<AssetTradeEntity>

    /**
     * Aynı varlığın iki kopyası: [duplicateId]'nin alım/satımları [targetId]'ye taşınır, kopya silinir.
     * İşlemler önce okunur, kopya silinince (CASCADE) yeni varlık kimliğiyle geri yazılır; hepsi tek
     * işlemde olduğu için akışlar ara durumu görmez.
     */
    @Transaction
    suspend fun mergeAssetInto(duplicateId: String, targetId: String) {
        val moved = tradesOf(duplicateId).map { it.copy(assetId = targetId) }
        deleteAsset(duplicateId)
        if (moved.isNotEmpty()) upsertTrades(moved)
    }

    /**
     * Buluttan gelen asıl varlık, bu cihazdaki kopyanın ([duplicateId]) yerine geçer: kopyanın
     * alım/satımları asıla taşınır. Tekil kısıt (kaynak + sembol + birim) yüzünden önce kopya silinir.
     */
    @Transaction
    suspend fun replaceAsset(duplicateId: String, canonical: AssetEntity) {
        val moved = tradesOf(duplicateId).map { it.copy(assetId = canonical.id) }
        deleteAsset(duplicateId)
        upsertAssetsInPlace(listOf(canonical))
        if (moved.isNotEmpty()) upsertTrades(moved)
    }
}
