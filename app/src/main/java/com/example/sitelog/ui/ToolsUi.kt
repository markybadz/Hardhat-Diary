package com.example.sitelog.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sitelog.data.*
import com.example.sitelog.pdf.FishboneDrawer

/** Editable RACI matrix: tap a box to cycle blank, R, A, C, I. */
@Composable
fun RaciTab(vm: SiteViewModel, project: Project, rows: List<RaciRow>) {
    val roles = Raci.roles(project.raciRoles)
    var editRoles by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RaciRow?>(null) }
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(Raci.LEGEND.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
        if (rows.isEmpty() && roles.isEmpty()) {
            Text("A RACI matrix shows who does what. Start from a typical building-project example and change it, or set your own roles.")
            Button(onClick = { vm.loadRaciExample(project.id) }) { Text("Load typical construction example") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { editRoles = true }) { Text("Roles") }
            if (roles.isNotEmpty()) Button(onClick = { adding = true }) { Text("Add activity") }
        }
        if (roles.isNotEmpty()) Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Activity", Modifier.width(150.dp).padding(6.dp), fontWeight = FontWeight.Bold)
                roles.forEach { Text(it, Modifier.width(72.dp).padding(2.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
            }
            rows.forEach { r ->
                val cells = Raci.cells(r.cells, roles.size)
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.activity.ifBlank { "(unnamed)" }, Modifier.width(150.dp).border(0.5.dp, line).clickable { editing = r }.padding(6.dp).heightIn(min = 40.dp), style = MaterialTheme.typography.bodySmall)
                    cells.forEachIndexed { c, v ->
                        Box(
                            Modifier.width(72.dp).fillMaxHeight().heightIn(min = 48.dp).border(0.5.dp, line)
                                .clickable { vm.saveRaci(r.copy(cells = Raci.encode(cells.mapIndexed { i, x -> if (i == c) Raci.next(x) else x }))) }
                                .semantics { contentDescription = "${r.activity}, ${roles[c]}: ${v.ifBlank { "blank" }}" },
                            contentAlignment = Alignment.Center,
                        ) { Text(v, fontWeight = FontWeight.Bold, color = if (v == "A") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        }
        val problems = Raci.problems(roles, rows)
        if (problems.isNotEmpty()) {
            Text("Check these rows", fontWeight = FontWeight.Bold)
            problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }
    if (editRoles) {
        var names by rememberSaveable { mutableStateOf(roles.joinToString("\n")) }
        AlertDialog(
            onDismissRequest = { editRoles = false }, title = { Text("Roles (one per line, up to ${Raci.MAX_ROLES})") },
            text = { OutlinedTextField(names, { names = it }, minLines = 4, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { vm.setRaciRoles(project, Raci.roles(Raci.rolesCsv(names.lines()))); editRoles = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editRoles = false }) { Text("Cancel") } },
        )
    }
    if (adding) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false }, title = { Text("New activity") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Activity") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.addRaci(project.id, name); adding = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    editing?.let { r ->
        var name by remember(r.id) { mutableStateOf(r.activity) }
        AlertDialog(
            onDismissRequest = { editing = null }, title = { Text("Activity") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.saveRaci(r.copy(activity = name.trim())); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { vm.deleteRaci(r.id); editing = null }) { Text("Delete activity") } },
        )
    }
}

/** 5 Whys and fishbone inputs for one issue. The values are owned (and autosaved) by the issue editor. */
@Composable
fun RootCauseSection(
    problem: String,
    whys: List<String>, onWhy: (Int, String) -> Unit,
    rootCause: String, onRootCause: (String) -> Unit,
    action: String, onAction: (String) -> Unit,
    causeText: List<String>, onCause: (Int, String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(whys.any { it.isNotBlank() } || rootCause.isNotBlank() || action.isNotBlank() || causeText.any { it.isNotBlank() }) }
    OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) { Text(if (expanded) "Hide root cause analysis" else "Root cause analysis (5 Whys, fishbone)") }
    if (!expanded) return
    Text("5 Whys", style = MaterialTheme.typography.titleMedium)
    Text("Ask why the problem happened, then why that happened, until you reach something you can fix.", style = MaterialTheme.typography.bodySmall)
    for (n in 0 until RootCause.WHY_COUNT) {
        if (n == 0 || whys[n - 1].isNotBlank() || whys[n].isNotBlank())
            OutlinedTextField(whys[n], { onWhy(n, it) }, label = { Text("Why ${n + 1}?") }, modifier = Modifier.fillMaxWidth())
    }
    OutlinedTextField(rootCause, onRootCause, label = { Text("Root cause") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(action, onAction, label = { Text("Corrective action") }, minLines = 2, modifier = Modifier.fillMaxWidth())
    Text("Fishbone diagram", style = MaterialTheme.typography.titleMedium)
    Text("List possible causes under each heading, one per line. The diagram draws itself.", style = MaterialTheme.typography.bodySmall)
    RootCause.CATEGORIES.forEachIndexed { n, cat ->
        OutlinedTextField(causeText[n], { onCause(n, it) }, label = { Text(cat) }, minLines = 1, modifier = Modifier.fillMaxWidth())
    }
    val causes = RootCause.CATEGORIES.mapIndexed { n, c -> c to RootCause.causesFromText(causeText[n]) }.toMap()
    if (causes.values.any { it.isNotEmpty() }) {
        val bmp = remember(problem, causes) { FishboneDrawer.bitmap(problem.ifBlank { "Problem" }, causes) }
        Image(bmp.asImageBitmap(), "Fishbone diagram of possible causes", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        if (causes.values.any { it.size > RootCause.MAX_CAUSES_SHOWN })
            Text("The diagram shows the first ${RootCause.MAX_CAUSES_SHOWN} causes under each heading. All are kept and listed in the report.", style = MaterialTheme.typography.bodySmall)
    }
}
