package com.example.camp_serve

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction

/*
 * NavigationTestHelpers.kt
 * Shared helper for navigation intent tests. Bottom-bar tabs are tapped through their
 * click action instead of an injected touch, because touches near the bottom edge are
 * rejected on some emulator images ("Failed to inject touch input"). The tab's own
 * click handler still runs, so the navigation itself is tested the same way.
 */

/** Taps a bottom-bar tab by running its click action. */
internal fun SemanticsNodeInteraction.tapTab(): SemanticsNodeInteraction =
    performSemanticsAction(SemanticsActions.OnClick)
