package com.anisync.android.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "link_previews")
data class LinkPreviewEntity(
    @PrimaryKey val cacheKey: String,
    val type: String,
    val mediaId: Int,
    val slug: String?,
    val title: String,
    val imageUrl: String?,
    val coverColor: String?,
    val subtitle: String?,
    val score: Int?,
    val genres: List<String>,
    val cachedAt: Long = System.currentTimeMillis()
)
