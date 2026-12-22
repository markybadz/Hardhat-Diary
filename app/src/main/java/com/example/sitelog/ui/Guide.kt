package com.example.sitelog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sitelog.data.PmGuide

/** Offline project management guidelines. Colours come from the theme, so it reads well in light and dark. */
@Composable
fun ColumnScope.GuideScreen(onBack: () -> Unit) {
    Bar("Project management basics", onBack = onBack)
    var open by rememberSaveable { mutableStateOf(listOf<Int>()) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(PmGuide.INTRO, style = MaterialTheme.typography.bodyMedium) }
        itemsIndexed(PmGuide.topics) { i, t ->
            val expanded = i in open
            Card(Modifier.fillMaxWidth().clickable { open = if (expanded) open - i else open + i }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text((if (expanded) "v  " else ">  ") + t.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (expanded) {
                        Text(t.idea)
                        Text("In Hardhat Diary", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(t.inApp)
                        Text("Try this", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(t.tip)
                    }
                }
            }
        }
    }
}
