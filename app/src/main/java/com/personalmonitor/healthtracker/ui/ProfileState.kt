package com.personalmonitor.healthtracker.ui

import com.personalmonitor.healthtracker.data.ProfileEntity

internal sealed interface ProfileState {
    data object Loading : ProfileState

    data object Absent : ProfileState

    data class Present(
        val entity: ProfileEntity,
    ) : ProfileState
}
