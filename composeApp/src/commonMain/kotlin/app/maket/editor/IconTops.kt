// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.tr

/** The starred icons of a pack and the last ones placed from it, as the components have them. [pack]: "m" Material, "i" iOS, "b" basic, "my". */
internal class IconTops(private val state: EditorState, private val pack: String, shownRecent: List<String>, private val setRecent: (List<String>) -> Unit) {
    private fun mine(l: List<String>) = l.mapNotNull { k -> k.removePrefix("$pack/").takeIf { it != k } }
    val stars = mine(state.settings.iconFavorites)
    private val starred = stars.toHashSet()
    /** As it was when the list opened: it doesn't move under the finger. */
    private val last = shownRecent
    fun recent(most: Int, here: (String) -> Boolean) = mine(last).filter { it !in starred && here(it) }.take(most)

    operator fun contains(name: String) = name in starred
    fun star(name: String) {
        val k = "$pack/$name"
        Haptics.play(Haptic.TICK)
        state.changeSettings { s -> s.copy(iconFavorites = if (k in s.iconFavorites) s.iconFavorites - k else s.iconFavorites + k) }
    }

    /** [name] has just been placed. */
    fun used(name: String) {
        val k = "$pack/$name"
        state.changeSettings { s -> s.copy(iconRecents = (listOf(k) + s.iconRecents.filter { it != k }).let { all -> all.filter { k2 -> all.take(all.indexOf(k2)).count { it.substringBefore('/') == k2.substringBefore('/') } < KEEP } }) }
    }

    /** Out of the recent ones: [name], or all of this pack. */
    fun forget(name: String? = null) {
        fun gone(k: String) = if (name == null) k.startsWith("$pack/") else k == "$pack/$name"
        setRecent(last.filterNot(::gone))
        state.changeSettings { s -> s.copy(iconRecents = s.iconRecents.filterNot(::gone)) }
    }

    companion object { const val KEEP = 20 }
}

@Composable
internal fun rememberIconTops(state: EditorState, pack: String): IconTops {
    var recent by remember(pack) { mutableStateOf(state.settings.iconRecents) }
    val fav = state.settings.iconFavorites
    return remember(fav, recent, pack) { IconTops(state, pack, recent) { recent = it } }
}

/** The two rows on top of a pack. [tile] draws one icon: its name, and what holding it does. */
internal fun LazyGridScope.iconTops(tops: IconTops, here: (String) -> Boolean, tile: @Composable (String, () -> Unit) -> Unit) {
    for ((title, names) in listOf("fav" to tops.stars.filter(here), "recent" to tops.recent(10, here))) if (names.isNotEmpty()) {
        item(key = "h-$title", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (title == "fav") tr("Favourites", "Избранное") else tr("Recent", "Недавние"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).padding(start = 4.dp).animateItem())
                if (title == "recent") TextButton(onClick = { Haptics.play(Haptic.CONFIRM); tops.forget() }) { Text(tr("Clear", "Очистить")) }
            }
        }
        items(names.size, key = { title + names[it] }) { i ->
            val name = names[i]
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.animateItem()) {
                tile(name) { menu = true; Haptics.play(Haptic.LONG_PRESS) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                    StarItem(tops, name) { menu = false }
                    if (title == "recent") DropdownMenuItem(text = { Text(tr("Remove from recent", "Убрать из недавних")) }, leadingIcon = { Icon(Icons.Outlined.Close, null) }, onClick = { menu = false; Haptics.play(Haptic.TICK); tops.forget(name) })
                }
            }
        }
    }
}

/** "To favourites" in an icon's menu. */
@Composable
internal fun StarItem(tops: IconTops, name: String, onDone: () -> Unit) {
    val on = name in tops
    DropdownMenuItem(
        text = { Text(if (on) tr("Remove from favourites", "Убрать из избранного") else tr("Add to favourites", "В избранное")) },
        leadingIcon = { Icon(if (on) Icons.Filled.Star else Icons.Outlined.StarBorder, null) }, onClick = { onDone(); tops.star(name) },
    )
}
