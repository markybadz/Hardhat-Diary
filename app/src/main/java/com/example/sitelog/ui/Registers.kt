package com.example.sitelog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sitelog.data.*
import java.text.SimpleDateFormat
import java.util.*


enum class SaveState(val label: String) { Saved("All changes saved"), Unsaved("Unsaved changes..."), Saving("Saving...") }

/** Debounced autosave: marks Unsaved on any change, saves after 600 ms of quiet, then reports Saved. */
@Composable
fun rememberAutoSave(vararg keys: Any?, save: () -> kotlinx.coroutines.Job): State<SaveState> {
    val state = remember { mutableStateOf(SaveState.Saved) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(*keys) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        state.value = SaveState.Unsaved
        kotlinx.coroutines.delay(600)
        state.value = SaveState.Saving
        save().join()
        state.value = SaveState.Saved
    }
    return state
}

@Composable
fun SaveStatus(state: SaveState) = Text(state.label, style = MaterialTheme.typography.bodySmall, color = if (state == SaveState.Saved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)

@Composable
fun UnitsChips(value: String, onChange: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Units")
        listOf("Metric", "Imperial").forEach { FilterChip(selected = value == it, onClick = { onChange(it) }, label = { Text(it) }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, allowClear: Boolean = true, onChange: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value, {}, readOnly = true, label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f).clickable { show = true },
            enabled = false, colors = OutlinedTextFieldDefaults.colors(disabledTextColor = MaterialTheme.colorScheme.onSurface, disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant, disabledBorderColor = MaterialTheme.colorScheme.outline))
        TextButton(onClick = { show = true }) { Text("Pick") }
        if (allowClear && value.isNotBlank()) TextButton(onClick = { onChange("") }) { Text("Clear") }
    }
    if (show) {
        val state = rememberDatePickerState(initialSelectedDateMillis = DateUtil.pickerMillis(value.ifBlank { DateUtil.localDate(System.currentTimeMillis()) }))
        DatePickerDialog(onDismissRequest = { show = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onChange(DateUtil.fromPickerMillis(it)) }; show = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancel") } }) { DatePicker(state) }
    }
}

@Composable
private fun Kpi(label: String, value: String, warn: Boolean = false, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Card(modifier, colors = CardDefaults.cardColors(containerColor = if (warn) cs.errorContainer else cs.secondaryContainer,
        contentColor = if (warn) cs.onErrorContainer else cs.onSecondaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun OverviewTab(vm: SiteViewModel, issues: List<Issue>, pm: List<PmItem>, ms: List<Milestone>, items: List<InspectionItem>, entries: List<DiaryEntry>, project: Project?) {
    val k = KpiCalc.compute(issues, pm, ms, items, entries, vm.today(), vm.daysAgo(6))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        project?.let { p ->
            Text(listOf(p.location, p.client.takeIf { c -> c.isNotBlank() }?.let { c -> "Client: $c" }, p.units).filterNotNull().filter { it.isNotBlank() }.joinToString("  |  "), style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi("Open issues", "${k.openIssues}", modifier = Modifier.weight(1f)); Kpi("Overdue issues", "${k.overdueIssues}", k.overdueIssues > 0, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi("Open RFIs", "${k.openRfis}", modifier = Modifier.weight(1f)); Kpi("Overdue RFIs", "${k.overdueRfis}", k.overdueRfis > 0, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi("High risks", "${k.highRisks}", k.highRisks > 0, Modifier.weight(1f)); Kpi("Changes awaiting decision", "${k.pendingChanges}", modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi("Avg milestone progress", k.progressPercent?.let { "$it%" } ?: "-", modifier = Modifier.weight(1f)); Kpi("Inspection compliance", k.inspectionCompliance?.let { "$it%" } ?: "-", modifier = Modifier.weight(1f))
        }
        Kpi("Diary entries, last 7 days", "${k.diaryEntriesLast7}", modifier = Modifier.fillMaxWidth())
        Text("All figures are calculated from the records on this phone.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun BoxScopeFab(text: String, onClick: () -> Unit, modifier: Modifier) = ExtendedFloatingActionButton(onClick = onClick, modifier) { Text(text) }

@Composable
fun androidx.compose.foundation.layout.BoxScope.PmList(vm: SiteViewModel, pid: Long, kind: String, all: List<PmItem>, open: (Long) -> Unit) {
    val list = all.filter { it.kind == kind }.sortedByDescending { it.number }
    val today = vm.today()
    if (list.isEmpty()) Text("Nothing logged yet.", Modifier.padding(24.dp))
    LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { p ->
            val score = KpiCalc.riskScore(p.probability, p.impact)
            val late = kind == "RFI" && p.status == "Open" && KpiCalc.overdue(p.dueDate, today)
            Card(Modifier.fillMaxWidth().clickable { open(p.id) }) {
                Column(Modifier.padding(14.dp)) {
                    Text("${PmKinds.ref(kind, p.number)}  ${p.title.ifBlank { "(untitled)" }}", fontWeight = FontWeight.Bold)
                    val meta = buildList {
                        add(if (late) "OVERDUE" else p.status)
                        if (kind == "RISK") add("Score $score ${KpiCalc.riskLevel(score)}")
                        if (p.dueDate.isNotBlank()) add("due ${p.dueDate}")
                        if (p.owner.isNotBlank()) add(p.owner)
                    }.joinToString("  |  ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = if (late || (kind == "RISK" && score >= 15 && p.status != "Closed")) MaterialTheme.colorScheme.error else Color.Unspecified)
                }
            }
        }
    }
    BoxScopeFab("New ${PmKinds.singular.getValue(kind)}", { vm.newPm(pid, kind, open) }, Modifier.align(Alignment.BottomEnd).padding(16.dp))
}

@Composable
fun ColumnScope.PmScreen(vm: SiteViewModel, pid: Long, id: Long, close: () -> Unit) {
    val loaded by produceState<PmItem?>(null, id) { value = vm.dao.pmItem(id) }
    val p = loaded
    Bar(p?.let { PmKinds.ref(it.kind, it.number) } ?: "")
    if (p == null) return
    val kind = p.kind
    var title by rememberSaveable { mutableStateOf(p.title) }; var desc by rememberSaveable { mutableStateOf(p.description) }
    var status by rememberSaveable { mutableStateOf(p.status) }; var owner by rememberSaveable { mutableStateOf(p.owner) }
    var due by rememberSaveable { mutableStateOf(p.dueDate) }; var prob by rememberSaveable { mutableIntStateOf(p.probability) }
    var imp by rememberSaveable { mutableIntStateOf(p.impact) }; var resp by rememberSaveable { mutableStateOf(p.response) }
    var days by rememberSaveable { mutableStateOf(if (p.timeDays == 0) "" else p.timeDays.toString()) }; var cost by rememberSaveable { mutableStateOf(p.costNote) }
    fun pmNow() = p.copy(title = title.trim(), description = desc.trim(), status = status, owner = owner.trim(), dueDate = due, probability = prob, impact = imp, response = resp.trim(), timeDays = days.toIntOrNull() ?: 0, costNote = cost.trim())
    DisposableEffect(Unit) { onDispose { vm.savePm(pmNow()) } }
    val saveState by rememberAutoSave(title, desc, status, owner, due, prob, imp, resp, days, cost) { vm.savePm(pmNow()) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(desc, { desc = it }, label = { Text(when (kind) { "RFI" -> "Question"; "RISK" -> "Risk description"; else -> "Description of change" }) }, minLines = 3, modifier = Modifier.fillMaxWidth())
        DictateButton { desc = joinText(desc, it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PmKinds.statuses(kind).forEach { FilterChip(selected = status == it, onClick = { status = it }, label = { Text(it) }) }
        }
        OutlinedTextField(owner, { owner = it }, label = { Text(if (kind == "RFI") "Directed to" else "Owner") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (kind == "RFI") DateField("Response needed by", due) { due = it }
        if (kind == "RISK") {
            Text("Probability (1 low to 5 high)")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (1..5).forEach { FilterChip(selected = prob == it, onClick = { prob = it }, label = { Text("$it") }) } }
            Text("Impact (1 low to 5 high)")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (1..5).forEach { FilterChip(selected = imp == it, onClick = { imp = it }, label = { Text("$it") }) } }
            val sc = KpiCalc.riskScore(prob, imp)
            Text("Score $sc: ${KpiCalc.riskLevel(sc)}", fontWeight = FontWeight.Bold, color = if (sc >= 15) MaterialTheme.colorScheme.error else Color.Unspecified)
        }
        if (kind == "CHANGE") {
            OutlinedTextField(days, { days = it.filter { c -> c.isDigit() || c == '-' }.take(5) }, label = { Text("Time impact (days)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cost, { cost = it }, label = { Text("Cost impact (free text, e.g. +USD 4,500)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(resp, { resp = it }, label = { Text(when (kind) { "RFI" -> "Response"; "RISK" -> "Mitigation plan"; else -> "Decision note" }) }, minLines = 2, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete this item?") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.deletePm(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
fun androidx.compose.foundation.layout.BoxScope.MilestonesTab(vm: SiteViewModel, pid: Long, ms: List<Milestone>) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Milestone?>(null) }
    if (ms.isEmpty()) Text("Add milestones (for example Foundations, Structure, MEP rough-in) and update their percent complete as work advances.", Modifier.padding(24.dp))
    LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ms, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth().clickable { editing = m }) {
                Column(Modifier.padding(14.dp)) {
                    Text(m.name, fontWeight = FontWeight.Bold)
                    Text("${m.percent}% complete" + if (m.plannedDate.isNotBlank()) "  |  planned ${m.plannedDate}" else "", style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { m.percent / 100f }, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
    }
    BoxScopeFab("New milestone", { adding = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    if (adding) {
        var name by remember { mutableStateOf("") }; var date by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text("New milestone") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true); DateField("Planned date", date) { date = it } } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { adding = false; vm.addMilestone(pid, name, date) }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } })
    }
    editing?.let { m ->
        var name by remember(m.id) { mutableStateOf(m.name) }; var date by remember(m.id) { mutableStateOf(m.plannedDate) }; var pct by remember(m.id) { mutableFloatStateOf(m.percent.toFloat()) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Milestone") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                DateField("Planned date", date) { date = it }
                Text("${pct.toInt()}% complete"); Slider(pct, { pct = (it / 5).toInt() * 5f }, valueRange = 0f..100f)
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.saveMilestone(m.copy(name = name.trim(), plannedDate = date, percent = pct.toInt())); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { vm.deleteMilestone(m.id); editing = null }) { Text("Delete") } })
    }
}

@Composable
fun ColumnScope.InspectionScreen(vm: SiteViewModel, pid: Long, id: Long, close: () -> Unit) {
    val loaded by produceState<Inspection?>(null, id) { value = vm.dao.inspection(id) }
    val insp = loaded
    Bar("Inspection")
    if (insp == null) return
    val items by vm.dao.items(id).collectAsStateWithLifecycle(emptyList())
    val photos by vm.dao.photos("inspection", id).collectAsStateWithLifecycle(emptyList())
    var date by rememberSaveable { mutableStateOf(insp.date) }; var who by rememberSaveable { mutableStateOf(insp.inspector) }; var notes by rememberSaveable { mutableStateOf(insp.notes) }
    DisposableEffect(Unit) { onDispose { vm.saveInspection(insp.copy(date = date, inspector = who.trim(), notes = notes.trim())) } }
    val saveState by rememberAutoSave(date, who, notes) { vm.saveInspection(insp.copy(date = date, inspector = who.trim(), notes = notes.trim())) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        Text(insp.pack, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        DateField("Date", date, allowClear = false) { date = it }
        OutlinedTextField(who, { who = it }, label = { Text("Inspector") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Compliance: ${KpiCalc.compliance(items)?.let { "$it%" } ?: "not scored yet"}", fontWeight = FontWeight.Bold)
        items.forEach { item ->
            key(item.id) {
                var note by remember { mutableStateOf(item.note) }
                var raised by remember { mutableStateOf(false) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.text)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Compliant" to "OK", "Non-compliant" to "Fail", "N/A" to "N/A", "Not inspected" to "?").forEach { (r, short) ->
                                FilterChip(selected = item.result == r, onClick = { vm.saveItem(item.copy(result = r, note = note)) }, label = { Text(short) })
                            }
                        }
                        if (item.result == "Non-compliant") {
                            OutlinedTextField(note, { note = it; vm.saveItem(item.copy(note = it)) }, label = { Text("Observation") }, modifier = Modifier.fillMaxWidth())
                            TextButton(enabled = !raised, onClick = { raised = true; vm.raiseIssue(pid, item.copy(note = note), insp.pack) }) { Text(if (raised) "On the issue list" else "Raise issue from this item") }
                        }
                    }
                }
            }
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("General notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        DictateButton { notes = joinText(notes, it) }
        PhotoSection(vm, pid, "inspection", id, photos)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete this inspection?") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.deleteInspection(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}
