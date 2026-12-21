// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AppLanguage { EN, RU }

/** App language. English by default (like Figma), Russian can be chosen in Settings. */
object I18n {
    var language by mutableStateOf(AppLanguage.EN)
    val ru: Boolean get() = language == AppLanguage.RU
}

/** Picks the string for the current language. Reading it in composition subscribes to language changes. */
fun tr(en: String, ru: String): String = if (I18n.ru) {
    if (desktopWords && ru.contains("Тап")) ru.replace("Тап", "Клик") else ru
} else {
    if (desktopWords && (en.contains("tap", ignoreCase = true))) en
        .replace("Double-tap", "Double-click").replace("double-tap", "double-click")
        .replace("Tap", "Click").replace("tap", "click")
    else en
}

/** On a computer there are clicks, not taps. */
private val desktopWords = app.maket.platform.isDesktopPlatform
