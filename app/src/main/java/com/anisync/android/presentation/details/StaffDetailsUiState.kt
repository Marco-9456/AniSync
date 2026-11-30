package com.anisync.android.presentation.details

import com.anisync.android.domain.StaffDetails

sealed interface StaffDetailsUiState {
    data object Loading : StaffDetailsUiState

    /** The name and picture the opening row knew, drawn while the rest loads. */
    data class Partial(val details: StaffDetails) : StaffDetailsUiState
    data class Success(val details: StaffDetails) : StaffDetailsUiState
    data class Error(val message: String) : StaffDetailsUiState
}
