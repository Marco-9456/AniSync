package com.anisync.android.presentation.review

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.ReviewDetailsQuery
import com.anisync.android.data.util.AppLocale
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.Result
import com.anisync.android.domain.TitleSet
import com.anisync.android.type.ReviewRating
import com.anisync.android.ui.theme.MediaArtworkSchemes
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewDetailUiState(
    val isLoading: Boolean = true,
    val review: MediaReview? = null,
    val mediaId: Int? = null,
    val mediaCoverColor: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ReviewDetailViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val detailsRepository: DetailsRepository,
    private val artworkSchemes: MediaArtworkSchemes,
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    /** The review the card that opened the page showed, drawn while the page asks for it again. */
    private val handoff: MediaReview? = savedStateHandle.get<Int>("reviewId")?.let(ReviewHandoffs::take)

    private val _uiState = MutableStateFlow(
        handoff?.let {
            ReviewDetailUiState(
                review = it,
                mediaId = it.mediaId,
                // Its palette joins once built, so the first frame never builds one.
                mediaCoverColor = it.mediaCoverColor?.takeIf(artworkSchemes::isReady)
            )
        } ?: ReviewDetailUiState()
    )
    val uiState: StateFlow<ReviewDetailUiState> = _uiState.asStateFlow()

    init {
        val color = handoff?.mediaCoverColor
        if (color != null && _uiState.value.mediaCoverColor == null) {
            viewModelScope.launch {
                artworkSchemes.prepare(color)
                _uiState.update { it.copy(mediaCoverColor = it.mediaCoverColor ?: color) }
            }
        }
    }

    // Through AppLocale, since the application context keeps the system language.
    private fun string(@StringRes id: Int): String = AppLocale.wrap(context).getString(id)

    fun load(reviewId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val response = apolloClient
                    .query(ReviewDetailsQuery(id = Optional.present(reviewId)))
                    .fetchPolicy(FetchPolicy.CacheFirst)
                    .execute()

                if (response.hasErrors()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = response.errors?.first()?.message ?: string(R.string.failed_to_load_review)
                        )
                    }
                    return@launch
                }

                val data = response.data?.Review
                if (data == null) {
                    _uiState.update { it.copy(isLoading = false, errorMessage = string(R.string.review_not_found)) }
                    return@launch
                }

                // Pictures already drawn stay, or a larger copy would load into an empty slot.
                val shown = _uiState.value.review
                val review = MediaReview(
                    id = data.id,
                    summary = data.summary.orEmpty(),
                    body = data.body,
                    score = data.score ?: 0,
                    rating = data.rating ?: 0,
                    ratingAmount = data.ratingAmount ?: 0,
                    userRating = data.userRating?.name,
                    userName = data.user?.name.orEmpty(),
                    userAvatarUrl = shown?.userAvatarUrl ?: data.user?.avatar?.large ?: data.user?.avatar?.medium,
                    createdAt = data.createdAt.toLong(),
                    mediaId = data.media?.id,
                    mediaTitle = data.media?.title?.userPreferred,
                    mediaTitles = data.media?.title?.let { TitleSet(it.romaji, it.english, it.native, it.userPreferred) },
                    mediaCoverUrl = shown?.mediaCoverUrl ?: data.media?.coverImage?.large,
                    mediaCover = shown?.mediaCover,
                    mediaBannerUrl = shown?.mediaBannerUrl ?: data.media?.bannerImage
                )
                val coverColor = data.media?.coverImage?.color
                // Ready before the review shows, so its first themed frame doesn't stall on it.
                artworkSchemes.prepare(coverColor)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        review = review,
                        mediaId = data.media?.id,
                        mediaCoverColor = coverColor
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: string(R.string.failed_to_load_review))
                }
            }
        }
    }

    /**
     * Up/down-vote the review. Applies an optimistic count update immediately, then reconciles
     * the authoritative counts returned by the mutation.
     */
    fun rateReview(reviewId: Int, rating: ReviewRating) {
        val current = _uiState.value.review ?: return

        // Optimistic update mirroring the helpful-count maths used on the media-details sheet.
        val oldRating = current.userRating
        val newRatingStr = if (rating == ReviewRating.NO_VOTE) null else rating.name

        var updatedRating = current.rating
        var updatedAmount = current.ratingAmount
        when (oldRating) {
            "UP_VOTE" -> updatedRating -= 1
            "DOWN_VOTE" -> updatedRating += 1
        }
        if (oldRating != null && newRatingStr == null) updatedAmount -= 1
        if (oldRating == null && newRatingStr != null) updatedAmount += 1
        when (newRatingStr) {
            "UP_VOTE" -> updatedRating += 1
            "DOWN_VOTE" -> updatedRating -= 1
        }

        _uiState.update {
            it.copy(
                review = current.copy(
                    userRating = newRatingStr,
                    rating = updatedRating,
                    ratingAmount = updatedAmount
                )
            )
        }

        viewModelScope.launch {
            when (val result = detailsRepository.rateReview(reviewId, rating)) {
                is Result.Success -> {
                    val server = result.data
                    _uiState.update { state ->
                        val r = state.review ?: return@update state
                        state.copy(
                            review = r.copy(
                                rating = server.rating,
                                ratingAmount = server.ratingAmount,
                                userRating = server.userRating
                            )
                        )
                    }
                }
                is Result.Error -> {
                    // Roll back to the pre-vote state on failure.
                    _uiState.update { it.copy(review = current) }
                }
            }
        }
    }
}
