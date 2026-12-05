package com.vishruth.linq.ui

sealed interface Screen {
    /** The phone has not read its pairing state yet. Shows an empty surface for a moment. */
    data object Starting : Screen

    /** Phone only: not paired with a laptop. */
    data object Pairing : Screen

    data object Today : Screen

    data object History : Screen

    data object Settings : Screen
}
