package com.vishruth.linq.ui.theme

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberGlassHover(kind: GlassHoverKind): GlassHover = NoGlassHover

@Composable
internal actual fun rememberBackdropParallax(): BackdropParallax = NoBackdropParallax
