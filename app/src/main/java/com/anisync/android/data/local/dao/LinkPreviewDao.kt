package com.anisync.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.anisync.android.data.local.entity.LinkPreviewEntity

@Dao
interface LinkPreviewDao {
    @Query("SELECT * FROM link_previews WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): LinkPreviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<LinkPreviewEntity>)

    @Query("DELETE FROM link_previews WHERE cachedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM link_previews")
    suspend fun clear()
}
