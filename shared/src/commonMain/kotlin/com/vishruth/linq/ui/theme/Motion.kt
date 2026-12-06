package com.vishruth.linq.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable

/** [enter] unless Reduce motion is on, then an instant appearance. */
@Composable
fun glassEnter(enter: EnterTransition): EnterTransition = if (LocalReduceMotion.current) EnterTransition.None else enter

/** [exit] unless Reduce motion is on, then an instant disappearance. */
@Composable
fun glassExit(exit: ExitTransition): ExitTransition = if (LocalReduceMotion.current) ExitTransition.None else exit
