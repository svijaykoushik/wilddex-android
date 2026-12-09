package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Screen {
    @Serializable
    data object MainTabs : Screen

    @Serializable
    data object Scanner : Screen

    @Serializable
    data object WildDex : Screen

    @Serializable
    data object Guide : Screen

    @Serializable
    data class Details(val creatureId: String) : Screen
}
