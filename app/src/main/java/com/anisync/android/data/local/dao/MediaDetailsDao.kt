package com.anisync.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.anisync.android.data.local.entity.MediaDetailsEntity
import com.anisync.android.data.local.withRating
import com.anisync.android.data.local.withoutVotes
import com.anisync.android.domain.LibraryStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO for media details operations.
 */
@Dao
interface MediaDetailsDao {
    
    /**
     * Observe media details by ID.
     * Emits null if not cached, new value when inserted/updated.
     */
    @Query("SELECT * FROM media_details WHERE id = :id")
    fun observeById(id: Int): Flow<MediaDetailsEntity?>

    /**
     * Get media details by ID (one-time read).
     */
    @Query("SELECT * FROM media_details WHERE id = :id")
    suspend fun getById(id: Int): MediaDetailsEntity?

    /**
     * Insert or replace media details.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(details: MediaDetailsEntity)

    /**
     * Delete media details by ID.
     */
    @Query("DELETE FROM media_details WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("UPDATE media_details SET isFavourite = :isFavourite WHERE id = :id")
    suspend fun updateFavouriteStatus(id: Int, isFavourite: Boolean)

    /** The viewer's entry as the page shows it when the library holds no row for the title. */
    @Query(
        "UPDATE media_details SET listEntryId = :entryId, listStatus = :status, " +
            "listProgress = :progress, listNotes = :notes, listEntryPrivate = :isPrivate, " +
            "listEntryHiddenFromStatusLists = :hiddenFromStatusLists WHERE id = :id"
    )
    suspend fun updateListEntry(
        id: Int,
        entryId: Int?,
        status: LibraryStatus?,
        progress: Int?,
        notes: String?,
        isPrivate: Boolean?,
        hiddenFromStatusLists: Boolean?
    )

    /**
     * Puts AniList's count for a review into the cached title. Read and written in one step, so a
     * fetch of the title that lands meanwhile is not overwritten with the copy read before it.
     */
    @Transaction
    suspend fun updateReviewRating(id: Int, reviewId: Int, rating: Int, ratingAmount: Int, userRating: String?) {
        val current = getById(id) ?: return
        insert(current.copy(reviews = current.reviews.withRating(reviewId, rating, ratingAmount, userRating)))
    }

    /** [updateReviewRating] for the title's recommendations. */
    @Transaction
    suspend fun updateRecommendationRating(id: Int, recommendedId: Int, rating: Int, userRating: String?) {
        val current = getById(id) ?: return
        insert(current.copy(recommendations = current.recommendations.withRating(recommendedId, rating, userRating)))
    }

    /**
     * Takes what is the viewer's own off every cached title, since it belongs to whoever fetched it:
     * the entry, the favourite heart and the votes on reviews and recommendations. The rows are
     * marked old as well, so the next open of a title asks for the account switched to.
     */
    @Transaction
    suspend fun clearViewerState() {
        clearViewerColumns()
        for (id in idsWithVotes()) {
            val row = getById(id) ?: continue
            insert(row.withoutVotes())
        }
    }

    @Query(
        "UPDATE media_details SET listEntryId = NULL, listStatus = NULL, listProgress = NULL, " +
            "listNotes = NULL, listEntryPrivate = NULL, listEntryHiddenFromStatusLists = NULL, " +
            "isFavourite = 0, lastUpdated = 0"
    )
    suspend fun clearViewerColumns()

    /** The titles whose reviews or recommendations carry a vote. Only those need rewriting. */
    @Query("SELECT id FROM media_details WHERE reviews LIKE '%userRating%' OR recommendations LIKE '%userRating%'")
    suspend fun idsWithVotes(): List<Int>

    /**
     * Clear all cached media details.
     */
    @Query("DELETE FROM media_details")
    suspend fun clear()
}
