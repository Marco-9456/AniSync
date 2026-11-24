package com.anisync.android.presentation.details

import com.anisync.android.domain.CharacterDetails

sealed interface CharacterDetailsUiState {
    data object Loading : CharacterDetailsUiState

    /** The name and picture the opening row knew, drawn while the rest loads. */
    data class Partial(val details: CharacterDetails) : CharacterDetailsUiState
    data class Success(
        val details: CharacterDetails,
        /** A further page of appearances is in flight, so the footer shows progress. */
        val isLoadingMore: Boolean = false
    ) : CharacterDetailsUiState
    data class Error(val message: String) : CharacterDetailsUiState
}