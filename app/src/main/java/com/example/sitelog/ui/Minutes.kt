package com.example.sitelog.ui

import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sitelog.data.*
import com.example.sitelog.pdf.PrintHelper

@Composable
fun MinutesTab(vm: SiteViewModel, pid: Long, meetings: List<Meeting>, open: (Long) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        if (meetings.isEmpty()) Text("No minutes yet. Tap New minutes to start with a ready-made construction meeting agenda. The next one copies the attendees and unfinished action items.", Modifier.padding(24.dp))
        LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(meetings, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth().clickable { open(m.id) }) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${m.title} No. ${m.number}", fontWeight = FontWeight.Bold)
                        Text(listOf(m.date, m.venue).filter { it.isNotBlank() }.joinToString("  |  "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        ExtendedFloatingActionButton(onClick = { vm.newMeeting(pid, open) }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("New minutes") }
    }
}

@Composable
private fun Field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, label = { Text(label) }, minLines = lines, singleLine = lines == 1, modifier = Modifier.fillMaxWidth())

@Composable
fun ColumnScope.MinutesScreen(vm: SiteViewModel, pid: Long, id: Long, openItem: (Long) -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val loaded by produceState<Meeting?>(null, id) { value = vm.dao.meeting(id) }
    val m = loaded
    Bar("Minutes of meeting", close)
    if (m == null) return
    var committee by rememberSaveable { mutableStateOf(m.committee) }
    var title by rememberSaveable { mutableStateOf(m.title) }
    var number by rememberSaveable { mutableStateOf(m.number) }
    var subject by rememberSaveable { mutableStateOf(m.subject) }
    var date by rememberSaveable { mutableStateOf(m.date) }
    var start by rememberSaveable { mutableStateOf(m.startTime) }
    var end by rememberSaveable { mutableStateOf(m.endTime) }
    var venue by rememberSaveable { mutableStateOf(m.venue) }
    var materials by rememberSaveable { mutableStateOf(m.materials) }
    var attendees by rememberSaveable { mutableStateOf(m.attendees) }
    var prepared by rememberSaveable { mutableStateOf(m.preparedBy) }
    var reviewed by rememberSaveable { mutableStateOf(m.reviewedBy) }
    var approved by rememberSaveable { mutableStateOf(m.approvedBy) }
    fun now() = m.copy(committee = committee.trim(), title = title.trim(), number = number.trim(), subject = subject.trim(), date = date, startTime = start.trim(),
        endTime = end.trim(), venue = venue.trim(), materials = materials.trim(), attendees = attendees.trim(), preparedBy = prepared.trim(), reviewedBy = reviewed.trim(), approvedBy = approved.trim())
    var deleted by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (!deleted) vm.saveMeeting(now()) } }
    val saveState by rememberAutoSave(committee, title, number, subject, date, start, end, venue, materials, attendees, prepared, reviewed, approved) { vm.saveMeeting(now()) }
    val items by vm.dao.meetingItems(id).collectAsStateWithLifecycle(emptyList())
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun export(print: Boolean) {
        busy = true
        // Save first, so the PDF has what is on the screen.
        vm.saveMeeting(now()).invokeOnCompletion {
            vm.buildMinutes(id) { r ->
                busy = false
                r.onSuccess { f ->
                    if (print) PrintHelper.print(ctx, f) else {
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                        val i = Intent(Intent.ACTION_SEND).apply { type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        ctx.startActivity(Intent.createChooser(i, "Share"))
                    }
                }.onFailure { android.widget.Toast.makeText(ctx, "Failed: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
            }
        }
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = { export(false) }) { Text(if (busy) "Working..." else "Share PDF") }
            OutlinedButton(enabled = !busy, onClick = { export(true) }) { Text("Print") }
        }
        Text("Agenda", style = MaterialTheme.typography.titleMedium)
        val numbers = Minutes.numbers(items)
        items.forEachIndexed { n, item ->
            Card(Modifier.fillMaxWidth().padding(start = if (item.sub) 20.dp else 0.dp).clickable { openItem(item.id) }) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text("${numbers[n]} ${item.title.ifBlank { "(untitled)" }}".trim(), fontWeight = if (item.sub) FontWeight.Normal else FontWeight.Bold)
                        val meta = listOfNotNull(item.responsible.takeIf { it.isNotBlank() }, item.dueDate.takeIf { it.isNotBlank() }?.let { "due $it" }, "Done".takeIf { item.done })
                        if (meta.isNotEmpty()) Text(meta.joinToString("  |  "), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(enabled = n > 0, onClick = { vm.moveMeetingItem(id, item.id, -1) }) { Text("Up") }
                    TextButton(enabled = n < items.lastIndex, onClick = { vm.moveMeetingItem(id, item.id, 1) }) { Text("Down") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.addMeetingItem(id, false, openItem) }) { Text("Add heading") }
            OutlinedButton(onClick = { vm.addMeetingItem(id, true, openItem) }) { Text("Add sub-item") }
        }
        Text("Meeting details", style = MaterialTheme.typography.titleMedium)
        Field("Committee", committee) { committee = it }
        Field("Meeting title", title) { title = it }
        Field("Meeting number", number) { number = it }
        Field("Subject", subject, 2) { subject = it }
        DateField("Date", date, allowClear = false) { date = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(start, { start = it }, label = { Text("Start time") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(end, { end = it }, label = { Text("Adjourned") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Field("Venue", venue) { venue = it }
        Field("Reference materials (one per line)", materials, 2) { materials = it }
        Field("Attendees", attendees, 4) { attendees = it }
        Text("One company per line, for example  ABC Builders: Juan Cruz*, Ana Reyes   Put * after a name for someone present in the meeting room.", style = MaterialTheme.typography.bodySmall)
        Field("Prepared by (names, comma separated)", prepared) { prepared = it }
        Field("Reviewed by", reviewed) { reviewed = it }
        Field("Read and approved by", approved) { approved = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete minutes") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete these minutes?") },
        confirmButton = { TextButton(onClick = { confirm = false; deleted = true; vm.deleteMeeting(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
fun ColumnScope.MeetingItemScreen(vm: SiteViewModel, pid: Long, id: Long, close: () -> Unit) {
    val loaded by produceState<MeetingItem?>(null, id) { value = vm.dao.meetingItem(id) }
    val item = loaded
    Bar("Agenda item", close)
    if (item == null) return
    var title by rememberSaveable { mutableStateOf(item.title) }
    var text by rememberSaveable { mutableStateOf(item.particulars) }
    var who by rememberSaveable { mutableStateOf(item.responsible) }
    var due by rememberSaveable { mutableStateOf(item.dueDate) }
    var done by rememberSaveable { mutableStateOf(item.done) }
    var sub by rememberSaveable { mutableStateOf(item.sub) }
    // Sort order is changed on the minutes screen, so it is re-read rather than overwritten here.
    fun now() = item.copy(title = title.trim(), particulars = text.trimEnd(), responsible = who.trim(), dueDate = due, done = done, sub = sub)
    var deleted by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (!deleted) vm.saveMeetingItem(now()) } }
    val saveState by rememberAutoSave(title, text, who, due, done, sub) { vm.saveMeetingItem(now()) }
    var confirm by remember { mutableStateOf(false) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete this item and its photos?") },
        confirmButton = { TextButton(onClick = { confirm = false; deleted = true; vm.deleteMeetingItem(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
    val photos by vm.dao.photos("mom", id).collectAsStateWithLifecycle(emptyList())
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        Field("Heading", title) { title = it }
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(sub, { sub = it }); Spacer(Modifier.width(8.dp)); Text("Sub-item (no number)") }
        Field("Particulars (start a line with - for a bullet)", text, 6) { text = it }
        DictateButton { text = joinText(text, it) }
        Field("Responsible", who) { who = it }
        DateField("Due date", due) { due = it }
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(done, { done = it }); Text("Action done") }
        PhotoSection(vm, pid, "mom", id, photos)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete item") }
        }
    }
}

/** Every open item of the project in one list, with a bar per type. */
@Composable
fun TrackerTab(today: String, issues: List<Issue>, pm: List<PmItem>, milestones: List<Milestone>, meetingItems: List<MeetingItem>, open: (Tracker.Row) -> Unit) {
    val rows = Tracker.rows(today, issues, pm, milestones, meetingItems)
    var filter by rememberSaveable { mutableStateOf("") }
    var lateOnly by rememberSaveable { mutableStateOf(false) }
    val shown = rows.filter { (filter.isEmpty() || it.kind == filter) && (!lateOnly || it.overdue) }
    val most = Tracker.KINDS.maxOf { k -> rows.count { it.kind == k } }.coerceAtLeast(1)
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("${rows.size} open  |  ${rows.count { it.overdue }} overdue", style = MaterialTheme.typography.titleMedium)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tracker.KINDS.forEach { k ->
                    val n = rows.count { it.kind == k }
                    val late = rows.count { it.kind == k && it.overdue }
                    Column(Modifier.fillMaxWidth().clickable { filter = if (filter == k) "" else k }) {
                        Text("$k: $n" + (if (late > 0) " ($late overdue)" else "") + (if (filter == k) "  - showing" else ""), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { n.toFloat() / most }, modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = if (late > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = lateOnly, onClick = { lateOnly = !lateOnly }, label = { Text("Overdue only") })
                if (filter.isNotEmpty()) FilterChip(selected = true, onClick = { filter = "" }, label = { Text("Show all types") })
            }
        }
        if (shown.isEmpty()) item { Text("Nothing open here.") }
        items(shown, key = { it.kind + it.id }) { r ->
            Card(Modifier.fillMaxWidth().clickable { open(r) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(r.title, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(r.kind, r.who.takeIf { it.isNotBlank() }, r.due.takeIf { it.isNotBlank() }?.let { "due $it" }, "OVERDUE".takeIf { r.overdue }).joinToString("  |  "),
                        style = MaterialTheme.typography.bodySmall, color = if (r.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
