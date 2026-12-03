package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object EyeShield : AppRoute

    @Serializable
    data object Reports : AppRoute

    @Serializable
    data object AppControls : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object PrivacyPolicy : AppRoute
}
