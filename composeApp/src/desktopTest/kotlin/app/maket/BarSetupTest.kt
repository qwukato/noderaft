// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.maket.data.AppSettings
import app.maket.editor.BarSetupSheet
import app.maket.editor.selectionButtons
import app.maket.editor.toolButtons
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.SheetHost
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bottom bar's setup: one tap takes a button off, one tap on Reset puts everything back. */
class BarSetupTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun minusAndResetWorkAtOnce() {
        I18n.language = AppLanguage.EN
        var s by mutableStateOf(AppSettings(barTools = listOf("cursor", "frame", "undo", "redo"), barActions = listOf("props", "delete")))
        rule.setContent {
            MaketTheme(mode = ThemeMode.LIGHT, expressive = true) {
                SheetHost { Box(Modifier.size(412.dp, 900.dp)) { BarSetupSheet(null, s, { s = it }) {} } }
            }
        }
        rule.waitForIdle()
        for ((name, left) in listOf("Undo" to listOf("cursor", "frame", "redo"), "Frame" to listOf("cursor", "redo"), "Redo" to listOf("cursor"))) {
            rule.onNodeWithContentDescription("Take off: $name").performTouchInput { click() }
            rule.waitForIdle()
            assertEquals(left, s.barTools, "after $name")
        }
        rule.onNodeWithText("Reset").performClick()
        rule.waitForIdle()
        assertTrue(s.barTools.isEmpty() && s.barActions.isEmpty(), "reset")
        assertTrue(s.toolButtons(false).size == 5 && s.selectionButtons().size == 9)
    }
}
