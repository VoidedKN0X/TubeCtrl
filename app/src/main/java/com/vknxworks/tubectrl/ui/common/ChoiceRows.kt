package com.vknxworks.tubectrl.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vknxworks.tubectrl.ui.theme.CtrlColors

/** A title and a list of choices with a check on the current one (inside a sheet). */
@Composable
fun <T> ChoiceRows(title: String, options: List<T>, selected: T?, label: (T) -> String, onPick: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    for (o in options) {
        val sel = o == selected
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPick(o) }.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label(o), style = MaterialTheme.typography.bodyLarge, color = if (sel) CtrlColors.AccentText else CtrlColors.Text, modifier = Modifier.weight(1f))
            if (sel) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = CtrlColors.AccentText)
        }
    }
}
