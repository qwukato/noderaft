// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.maket.ui.theme.isExpressive

/**
 * What every sheet begins with, right under its handle: the title in one size and place (Expressive: the emphasized headline,
 * Material 3: title large), a line about it if there is something to say, and what belongs to the whole sheet at its end.
 */
@Composable
fun SheetTitle(title: String, modifier: Modifier = Modifier, line: String? = null, lineColor: Color = Color.Unspecified, end: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 24.dp, end = if (end != null) 16.dp else 24.dp, bottom = 12.dp).heightIn(min = if (end != null) 48.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            FitText(title, if (isExpressive) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, MaterialTheme.colorScheme.onSurface)
            if (line != null) Text(
                line, style = MaterialTheme.typography.bodyMedium, color = if (lineColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else lineColor,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (end != null) { Spacer(Modifier.width(12.dp)); end() }
    }
}
