package com.desarrollodroide.adventurelog.feature.ui.components

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** How much of the bottom of a screen the shell's floating toolbar covers. 0 where there is none. */
val LocalShellBottomOverlay = compositionLocalOf { 0.dp }

/**
 * Where a screen's SnackbarHost stands: clear of the system's navigation bar, the keyboard and the
 * shell's floating toolbar. With three-button navigation that bar is all but opaque, and a refused
 * sign-in was said behind it: pressing Sign in looked like it did nothing.
 */
@Composable
fun Modifier.snackbarPlace(): Modifier =
    navigationBarsPadding().imePadding().padding(bottom = LocalShellBottomOverlay.current)
