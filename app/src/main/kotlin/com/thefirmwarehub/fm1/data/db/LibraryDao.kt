package com.thefirmwarehub.fm1.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    @Query("SELECT * FROM library ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<LibraryEntryEntity>>

    @Query("SELECT * FROM library WHERE id = :id")
    fun observeById(id: String): Flow<LibraryEntryEntity?>

    @Query("SELECT * FROM library WHERE id = :id")
    suspend fun byId(id: String): LibraryEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LibraryEntryEntity)

    @Update
    suspend fun update(entry: LibraryEntryEntity)

    @Delete
    suspend fun delete(entry: LibraryEntryEntity)

    @Query("UPDATE library SET installed = :installed WHERE id = :id")
    suspend fun setInstalled(id: String, installed: Boolean)

    @Query("UPDATE library SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE library SET packageProduct = :product WHERE id = :id")
    suspend fun setPackageProduct(id: String, product: String)

    @Query("DELETE FROM library WHERE firmwareId = :firmwareId AND kind = 'MARKET'")
    suspend fun deleteMarketCopy(firmwareId: String)

    @Query("DELETE FROM library WHERE id = :id")
    suspend fun deleteById(id: String)
}