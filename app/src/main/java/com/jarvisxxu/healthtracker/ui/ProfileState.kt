package com.jarvisxxu.healthtracker.ui

import com.jarvisxxu.healthtracker.data.ProfileEntity

internal sealed interface ProfileState {
    data object Loading : ProfileState

    data object Absent : ProfileState

    data class Present(
        val entity: ProfileEntity,
    ) : ProfileState
}
