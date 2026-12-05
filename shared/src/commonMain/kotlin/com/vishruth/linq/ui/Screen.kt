package com.vishruth.linq.ui

sealed interface Screen {
    data object Today : Screen

    data object History : Screen

    data object Settings : Screen
}
