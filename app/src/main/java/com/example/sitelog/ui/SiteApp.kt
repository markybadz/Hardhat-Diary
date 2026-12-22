package com.example.sitelog.ui

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sitelog.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

sealed interface Screen {
    data object Projects : Screen
    data object Guide : Screen
    data class Home(val projectId: Long) : Screen
    data class Entry(val projectId: Long, val id: Long) : Screen
    data class IssueEdit(val projectId: Long, val id: Long) : Screen
    data class PmEdit(val projectId: Long, val id: Long) : Screen
    data class InspEdit(val projectId: Long, val id: Long) : Screen
    data class MinutesEdit(val projectId: Long, val id: Long) : Screen
    data class ItemEdit(val projectId: Long, val meetingId: Long, val id: Long) : Screen
}

@Composable
fun SiteApp(vm: SiteViewModel = viewModel()) {
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Projects) }
    BackHandler(enabled = screen !is Screen.Projects) {
        screen = when (val s = screen) {
            is Screen.Entry -> Screen.Home(s.projectId)
            is Screen.IssueEdit -> Screen.Home(s.projectId)
            is Screen.PmEdit -> Screen.Home(s.projectId)
            is Screen.InspEdit -> Screen.Home(s.projectId)
            is Screen.MinutesEdit -> Screen.Home(s.projectId)
            is Screen.ItemEdit -> Screen.MinutesEdit(s.projectId, s.meetingId)
            else -> Screen.Projects
        }
    }
    // Kept here so that coming back from a detail screen returns to the same tab.
    var homeTab by rememberSaveable { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            when (val s = screen) {
                Screen.Projects -> ProjectsScreen(vm, openGuide = { screen = Screen.Guide }) { homeTab = 0; screen = Screen.Home(it) }
                Screen.Guide -> GuideScreen(onBack = { screen = Screen.Projects })
                is Screen.Home -> HomeScreen(vm, s.projectId, onBack = { screen = Screen.Projects },
                    openEntry = { screen = Screen.Entry(s.projectId, it) }, openIssue = { screen = Screen.IssueEdit(s.projectId, it) },
                    openPm = { screen = Screen.PmEdit(s.projectId, it) }, openInspection = { screen = Screen.InspEdit(s.projectId, it) },
                    openMeeting = { screen = Screen.MinutesEdit(s.projectId, it) }, openAction = { m, i -> screen = Screen.ItemEdit(s.projectId, m, i) },
                    tab = homeTab, onTab = { homeTab = it })
                is Screen.MinutesEdit -> MinutesScreen(vm, s.projectId, s.id, openItem = { screen = Screen.ItemEdit(s.projectId, s.id, it) }) { screen = Screen.Home(s.projectId) }
                is Screen.ItemEdit -> MeetingItemScreen(vm, s.projectId, s.id) { screen = Screen.MinutesEdit(s.projectId, s.meetingId) }
                is Screen.PmEdit -> PmScreen(vm, s.projectId, s.id) { screen = Screen.Home(s.projectId) }
                is Screen.InspEdit -> InspectionScreen(vm, s.projectId, s.id) { screen = Screen.Home(s.projectId) }
                is Screen.Entry -> EntryScreen(vm, s.projectId, s.id) { screen = Screen.Home(s.projectId) }
                is Screen.IssueEdit -> IssueScreen(vm, s.projectId, s.id) { screen = Screen.Home(s.projectId) }
            }
        }
    }
}

private val ScreenSaver = androidx.compose.runtime.saveable.Saver<Screen, String>(
    save = { s ->
        when (s) {
            Screen.Projects -> "p"
            Screen.Guide -> "g"
            is Screen.MinutesEdit -> "o:${s.projectId}:${s.id}"
            is Screen.ItemEdit -> "a:${s.projectId}:${s.meetingId}:${s.id}"
            is Screen.Home -> "h:${s.projectId}"
            is Screen.Entry -> "e:${s.projectId}:${s.id}"
            is Screen.IssueEdit -> "i:${s.projectId}:${s.id}"
            is Screen.PmEdit -> "m:${s.projectId}:${s.id}"
            is Screen.InspEdit -> "n:${s.projectId}:${s.id}"
        }
    },
    restore = { str ->
        runCatching {
        val p = str.split(":")
        when (p[0]) {
            "g" -> Screen.Guide
            "o" -> Screen.MinutesEdit(p[1].toLong(), p[2].toLong())
            "a" -> Screen.ItemEdit(p[1].toLong(), p[2].toLong(), p[3].toLong())
            "h" -> Screen.Home(p[1].toLong())
            "e" -> Screen.Entry(p[1].toLong(), p[2].toLong())
            "i" -> Screen.IssueEdit(p[1].toLong(), p[2].toLong())
            "m" -> Screen.PmEdit(p[1].toLong(), p[2].toLong())
            "n" -> Screen.InspEdit(p[1].toLong(), p[2].toLong())
            else -> Screen.Projects
        }
        }.getOrDefault(Screen.Projects) // a corrupt saved state must never crash the app
    },
)

/** Text button for the coloured top bar: always drawn in the bar's own "on" colour so it stays readable in both themes. */
@Composable
fun BarButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    TextButton(onClick = onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary,
        disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f))) { Text(text) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { if (onBack != null) BarButton("Back", onClick = onBack) },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primary, titleContentColor = MaterialTheme.colorScheme.onPrimary,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary, actionIconContentColor = MaterialTheme.colorScheme.onPrimary),
    )
}

@Composable
fun ColumnScope.ProjectsScreen(vm: SiteViewModel, openGuide: () -> Unit, open: (Long) -> Unit) {
    val ctx = LocalContext.current
    val projects by vm.projects.collectAsStateWithLifecycle(emptyList())
    var adding by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<File, BackupFormat.Validated>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { working = true; vm.inspectBackup(uri) { r -> working = false; r.onSuccess { pending = it }.onFailure { message = it.message ?: "Could not read this file." } } }
    }
    var themeDialog by remember { mutableStateOf(false) }
    if (themeDialog) ThemeDialog { themeDialog = false }
    Bar("Projects", actions = {
        BarButton("Guide") { openGuide() }
        BarButton("Theme") { themeDialog = true }
        BarButton(if (working) "Checking..." else "Restore", enabled = !working) { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    })
    pending?.let { (zip, v) ->
        val m = v.manifest
        AlertDialog(
            onDismissRequest = { zip.delete(); pending = null },
            title = { Text("Restore this backup?") },
            text = { Text("Project: ${m.projectName}\nMade: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(m.createdAt))}\n" +
                m.counts.entries.joinToString("\n") { "${it.key}: ${it.value}" } + "\n\nThe backup passed its checksum checks. It will be added as a NEW project called \"${m.projectName} (restored)\". Your existing projects are not changed.") },
            confirmButton = { TextButton(onClick = { pending = null; working = true; vm.restoreBackup(zip, v) { r -> working = false; r.onSuccess { open(it) }.onFailure { message = "Restore failed and nothing was changed: ${it.message}" } } }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { zip.delete(); pending = null }) { Text("Cancel") } },
        )
    }
    message?.let { AlertDialog(onDismissRequest = { message = null }, title = { Text("Backup problem") }, text = { Text(it) }, confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }) }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        if (projects.isEmpty()) Text("No projects yet. Tap + to create your first site.", Modifier.padding(24.dp))
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(projects, key = { it.id }) { p ->
                Card(Modifier.fillMaxWidth().clickable { open(p.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (p.location.isNotBlank()) Text(p.location, style = MaterialTheme.typography.bodyMedium)
                        if (p.client.isNotBlank()) Text("Client: ${p.client}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        FloatingActionButton(onClick = { adding = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("+", style = MaterialTheme.typography.headlineMedium) }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }; var loc by remember { mutableStateOf("") }; var client by remember { mutableStateOf("") }; var units by remember { mutableStateOf("Metric") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Project name") }, singleLine = true)
                    OutlinedTextField(loc, { loc = it }, label = { Text("Location") }, singleLine = true)
                    OutlinedTextField(client, { client = it }, label = { Text("Client / owner") }, singleLine = true)
                    UnitsChips(units) { units = it }
                }
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { adding = false; vm.addProject(name, loc, client, units) { open(it) } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ColumnScope.HomeScreen(vm: SiteViewModel, pid: Long, onBack: () -> Unit, openEntry: (Long) -> Unit, openIssue: (Long) -> Unit, openPm: (Long) -> Unit, openInspection: (Long) -> Unit,
    openMeeting: (Long) -> Unit, openAction: (Long, Long) -> Unit, tab: Int, onTab: (Int) -> Unit) {
    val ctx = LocalContext.current
    val project by vm.dao.projectFlow(pid).collectAsStateWithLifecycle(null)
    val entries by vm.dao.diary(pid).collectAsStateWithLifecycle(emptyList())
    val counts by vm.dao.entryPhotoCounts(pid).collectAsStateWithLifecycle(emptyList())
    val issues by vm.dao.issues(pid).collectAsStateWithLifecycle(emptyList())
    val pm by vm.dao.pmFlow(pid).collectAsStateWithLifecycle(emptyList())
    val milestones by vm.dao.milestones(pid).collectAsStateWithLifecycle(emptyList())
    val inspections by vm.dao.inspections(pid).collectAsStateWithLifecycle(emptyList())
    val allItems by vm.dao.allItems(pid).collectAsStateWithLifecycle(emptyList())
    val raci by vm.dao.raciRows(pid).collectAsStateWithLifecycle(emptyList())
    val meetings by vm.dao.meetings(pid).collectAsStateWithLifecycle(emptyList())
    val meetingItems by vm.dao.projectMeetingItems(pid).collectAsStateWithLifecycle(emptyList())
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editProject by remember { mutableStateOf(false) }
    var printAfter by rememberSaveable { mutableStateOf(false) }
    var photosTick by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Diary", "Inspect", "Issues", "RFIs", "Risks", "Changes", "Progress", "RACI", "Minutes", "Tracker", "Report", "Audio")

    Bar(project?.name ?: "", onBack, actions = {
        BarButton("Edit") { editProject = true }
        BarButton("Delete") { confirmDelete = true }
    })
    ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
        tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { onTab(i) }, text = { Text(t) }) }
    }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        when (tab) {
            0 -> OverviewTab(vm, issues, pm, milestones, allItems, entries, project)
            1 -> {
                if (entries.isEmpty()) Text("No diary entries yet. Tap New diary entry to record today's work, weather, workers and photos.", Modifier.padding(24.dp))
                LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = { it.id }) { e ->
                        val n = counts.firstOrNull { it.ownerId == e.id }?.n ?: 0
                        Card(Modifier.fillMaxWidth().clickable { openEntry(e.id) }) {
                            Column(Modifier.padding(14.dp)) {
                                Text(e.date, fontWeight = FontWeight.Bold)
                                Text(e.workDone.ifBlank { "(no summary)" }, maxLines = 2)
                                Text("${e.manpower} workers  |  $n photos" + if (e.weather.isNotBlank()) "  |  ${e.weather}" else "", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(onClick = { vm.newEntry(pid, openEntry) }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("New diary entry") }
            }
            2 -> {
                var picking by remember { mutableStateOf(false) }
                if (inspections.isEmpty()) Text("No inspections yet. Choose a checklist (safety, quality, air quality, waste, handover) and tick each item on site.", Modifier.padding(24.dp))
                LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(inspections, key = { it.id }) { i ->
                        val its = allItems.filter { it.inspectionId == i.id }
                        val comp = KpiCalc.compliance(its)
                        Card(Modifier.fillMaxWidth().clickable { openInspection(i.id) }) {
                            Column(Modifier.padding(14.dp)) {
                                Text(i.pack, fontWeight = FontWeight.Bold)
                                Text("${i.date}  |  ${comp?.let { "$it% compliant" } ?: "not scored yet"}  |  ${its.count { it.result == "Non-compliant" }} non-compliant", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(onClick = { picking = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("New inspection") }
                if (picking) AlertDialog(onDismissRequest = { picking = false }, title = { Text("Choose a checklist") },
                    text = { Column { Packs.names.forEach { n -> TextButton(onClick = { picking = false; vm.newInspection(pid, n, openInspection) }) { Text(n) } } } },
                    confirmButton = {}, dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } })
            }
            3 -> {
                val today = vm.today()
                if (issues.isEmpty()) Text("No issues. Raise one here, or from a failed inspection item.", Modifier.padding(24.dp))
                LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(issues, key = { it.id }) { i ->
                        val late = i.open && KpiCalc.overdue(i.dueDate, today)
                        Card(Modifier.fillMaxWidth().clickable { openIssue(i.id) }) {
                            Column(Modifier.padding(14.dp)) {
                                Text(i.title.ifBlank { "(untitled)" }, fontWeight = FontWeight.Bold)
                                Text((if (late) "OVERDUE" else if (i.open) "OPEN" else "CLOSED") + "  |  ${i.priority}" + (if (i.location.isNotBlank()) "  |  ${i.location}" else "") + (if (i.dueDate.isNotBlank()) "  |  due ${i.dueDate}" else ""),
                                    style = MaterialTheme.typography.bodySmall, color = if (late) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(onClick = { vm.newIssue(pid, openIssue) }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("New issue") }
            }
            4, 5, 6 -> PmList(vm, pid, listOf("RFI", "RISK", "CHANGE")[tab - 4], pm, openPm)
            7 -> MilestonesTab(vm, pid, milestones)
            8 -> project?.let { RaciTab(vm, it, raci) }
            9 -> MinutesTab(vm, pid, meetings, openMeeting)
            10 -> TrackerTab(vm.today(), issues, pm, milestones, meetingItems) { row ->
                when (row.kind) {
                    "Action" -> openAction(row.parentId, row.id)
                    "Issue" -> openIssue(row.id)
                    "Milestone" -> onTab(7)
                    else -> openPm(row.id)
                }
            }
            12 -> AudioTab(vm, pid)
            else -> Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("PDF site report", style = MaterialTheme.typography.titleMedium)
                Text("Cover with key figures, progress bars, diary and inspection photos with their dates, issues with any 5 Whys and fishbone analysis, the RFI, risk and change registers, and the RACI matrix. ${entries.size} diary entries, ${issues.size} issues.")
                fun share(r: Result<File>, mime: String) {
                    busy = false
                    r.onSuccess { f ->
                        if (printAfter && mime == "application/pdf") { com.example.sitelog.pdf.PrintHelper.print(ctx, f); return@onSuccess }
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                        val i = Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        ctx.startActivity(Intent.createChooser(i, "Share"))
                    }.onFailure { android.widget.Toast.makeText(ctx, "Failed: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("When ready")
                    FilterChip(selected = !printAfter, onClick = { printAfter = false }, label = { Text("Share PDF") })
                    FilterChip(selected = printAfter, onClick = { printAfter = true }, label = { Text("Print") })
                }
                Text("Print opens the Android print dialog: choose a printer, or \"Save as PDF\". Reports use A4 for metric projects and US Letter for imperial, with safe margins and black-and-white-friendly styling.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy, onClick = { busy = true; vm.buildReport(pid, true) { share(it, "application/pdf") } }) { Text(if (busy) "Working..." else "Weekly report (last 7 days)") }
                Button(enabled = !busy, onClick = { busy = true; vm.buildReport(pid, false) { share(it, "application/pdf") } }) { Text("Full report (all entries)") }
                HorizontalDivider()
                Text("Backup (restorable)", style = MaterialTheme.typography.titleMedium)
                Text("One ZIP with this project's records and photos, protected by checksums. Restore it from the Projects screen. Save it somewhere outside the app (Drive, USB, another phone): uninstalling the app deletes its own storage.")
                val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                    if (uri != null) { busy = true; vm.createBackup(pid, uri) { r -> busy = false; android.widget.Toast.makeText(ctx, r.fold({ "Backup saved." }, { "Backup failed: ${it.message}" }), android.widget.Toast.LENGTH_LONG).show() } }
                }
                Button(enabled = !busy, onClick = { save.launch("${project?.name?.replace(Regex("[^\\p{L}\\p{N}_-]"), "_") ?: "project"}_backup_${vm.today()}.zip") }) { Text("Save backup to a file") }
                OutlinedButton(enabled = !busy, onClick = { busy = true; vm.createBackup(pid, null) { share(it, "application/zip") } }) { Text("Share backup") }
                HorizontalDivider()
                Text("Storage", style = MaterialTheme.typography.titleMedium)
                var storage by remember { mutableStateOf<SiteViewModel.StorageInfo?>(null) }
                var retention by remember { mutableIntStateOf(vm.retentionDays()) }
                LaunchedEffect(photosTick) { vm.storageInfo(pid) { storage = it } }
                fun mb(b: Long) = String.format(Locale.US, "%.1f MB", b / 1048576.0)
                storage?.let { Text("Photos (report copies): ${mb(it.photos)}\nOriginal camera files: ${mb(it.originals)}\nGenerated reports and exports: ${mb(it.reports)}" + if (it.duplicatePhotos > 0) "\nPossible duplicate photos in this project: ${it.duplicatePhotos}" else "", style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Delete old reports after", style = MaterialTheme.typography.bodySmall)
                    listOf(3, 7, 30).forEach { d -> FilterChip(selected = retention == d, onClick = { retention = d; vm.setRetentionDays(d) }, label = { Text("$d d") }) }
                }
                OutlinedButton(onClick = { vm.clearGeneratedReports { n -> photosTick++; android.widget.Toast.makeText(ctx, "Deleted $n generated files. Backups, photos and records were not touched.", android.widget.Toast.LENGTH_LONG).show() } }) { Text("Delete generated reports now") }
                HorizontalDivider()
                Text("Spreadsheet export", style = MaterialTheme.typography.titleMedium)
                Text("CSV files for every register plus the photos, for Excel or Sheets. This is not a restorable backup.")
                OutlinedButton(enabled = !busy, onClick = { busy = true; vm.exportData(pid) { share(it, "application/zip") } }) { Text("Export CSV ZIP") }
            }
        }
    }
    if (editProject) project?.let { p ->
        var name by remember { mutableStateOf(p.name) }; var loc by remember { mutableStateOf(p.location) }; var client by remember { mutableStateOf(p.client) }; var units by remember { mutableStateOf(p.units) }
        AlertDialog(onDismissRequest = { editProject = false }, title = { Text("Edit project") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Project name") }, singleLine = true)
                OutlinedTextField(loc, { loc = it }, label = { Text("Location") }, singleLine = true)
                OutlinedTextField(client, { client = it }, label = { Text("Client / owner") }, singleLine = true)
                UnitsChips(units) { units = it }
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { editProject = false; vm.updateProject(p.copy(name = name.trim(), location = loc.trim(), client = client.trim(), units = units)) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editProject = false }) { Text("Cancel") } })
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete project?") }, text = { Text("This removes the project, its entries, issues and photos from this phone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteProject(pid); onBack() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
fun ColumnScope.EntryScreen(vm: SiteViewModel, pid: Long, id: Long, close: () -> Unit) {
    val loaded by produceState<DiaryEntry?>(null, id) { value = vm.dao.entry(id) }
    val e = loaded
    Bar("Diary entry", onBack = null, actions = {})
    if (e == null) return
    var date by rememberSaveable { mutableStateOf(e.date) }
    var weather by rememberSaveable { mutableStateOf(e.weather) }
    var manpower by rememberSaveable { mutableStateOf(if (e.manpower == 0) "" else e.manpower.toString()) }
    var work by rememberSaveable { mutableStateOf(e.workDone) }
    var equipment by rememberSaveable { mutableStateOf(e.equipment) }
    var notes by rememberSaveable { mutableStateOf(e.notes) }
    val photos by vm.dao.photos("entry", id).collectAsStateWithLifecycle(emptyList())
    fun current() = e.copy(date = date.trim(), weather = weather.trim(), manpower = manpower.toIntOrNull() ?: 0, workDone = work.trim(), notes = notes.trim(), equipment = equipment.trim())
    // Autosave when leaving.
    DisposableEffect(Unit) { onDispose { vm.saveEntry(current()) } }
    val saveState by rememberAutoSave(date, weather, manpower, work, notes, equipment) { vm.saveEntry(current()) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        DateField("Date", date, allowClear = false) { date = it }
        OutlinedTextField(weather, { weather = it }, label = { Text("Weather") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        WeatherFromGps { weather = it }
        OutlinedTextField(manpower, { manpower = it.filter(Char::isDigit) }, label = { Text("Workers on site") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(work, { work = it }, label = { Text("Work done today") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        DictateButton { work = joinText(work, it) }
        OutlinedTextField(equipment, { equipment = it }, label = { Text("Equipment on site (e.g. 2 excavators, 1 crane)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes, delays, instructions") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        DictateButton { notes = joinText(notes, it) }
        PhotoSection(vm, pid, "entry", id, photos)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete entry") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete this entry?") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.deleteEntry(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
fun ColumnScope.IssueScreen(vm: SiteViewModel, pid: Long, id: Long, close: () -> Unit) {
    val loaded by produceState<Issue?>(null, id) { value = vm.dao.issue(id) }
    val i = loaded
    Bar("Issue")
    if (i == null) return
    var title by rememberSaveable { mutableStateOf(i.title) }
    var desc by rememberSaveable { mutableStateOf(i.description) }
    var loc by rememberSaveable { mutableStateOf(i.location) }
    var prio by rememberSaveable { mutableStateOf(i.priority) }
    var open by rememberSaveable { mutableStateOf(i.open) }
    var due by rememberSaveable { mutableStateOf(i.dueDate) }
    var resp by rememberSaveable { mutableStateOf(i.responsible) }
    var rootCause by rememberSaveable { mutableStateOf(i.rootCause) }
    var action by rememberSaveable { mutableStateOf(i.correctiveAction) }
    var whys by rememberSaveable { mutableStateOf(ArrayList(RootCause.decodeWhys(i.whys))) }
    var causes by rememberSaveable { mutableStateOf(ArrayList(RootCause.CATEGORIES.map { c -> RootCause.decodeFishbone(i.fishbone)[c].orEmpty().joinToString("\n") })) }
    val photos by vm.dao.photos("issue", id).collectAsStateWithLifecycle(emptyList())
    fun issueNow() = i.copy(title = title.trim(), description = desc.trim(), location = loc.trim(), priority = prio, open = open, dueDate = due, responsible = resp,
        rootCause = rootCause.trim(), correctiveAction = action.trim(), whys = RootCause.encodeWhys(whys),
        fishbone = RootCause.encodeFishbone(RootCause.CATEGORIES.mapIndexed { n, c -> c to RootCause.causesFromText(causes[n]) }.toMap()))
    DisposableEffect(Unit) { onDispose { vm.saveIssue(issueNow()) } }
    val saveState by rememberAutoSave(title, desc, loc, prio, open, due, resp, rootCause, action, whys, causes) { vm.saveIssue(issueNow()) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveStatus(saveState)
        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(loc, { loc = it }, label = { Text("Location on site (e.g. Level 3, Grid C-4)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        DictateButton { desc = joinText(desc, it) }
        OutlinedTextField(resp, { resp = it }, label = { Text("Responsible (person or contractor)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        DateField("Due date", due) { due = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Priority")
            listOf("Low", "Medium", "High").forEach { p -> FilterChip(selected = prio == p, onClick = { prio = p }, label = { Text(p) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Open"); Spacer(Modifier.width(8.dp)); Switch(open, { open = it }); Spacer(Modifier.width(8.dp)); Text(if (open) "Open" else "Closed") }
        RootCauseSection(title,
            whys, { n, v -> whys = ArrayList(whys).also { it[n] = v } },
            rootCause, { rootCause = it },
            action, { action = it },
            causes, { n, v -> causes = ArrayList(causes).also { it[n] = v } })
        PhotoSection(vm, pid, "issue", id, photos)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = close) { Text("Save and close") }
            OutlinedButton(onClick = { confirm = true }) { Text("Delete issue") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete this issue?") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.deleteIssue(id); close() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
fun PhotoSection(vm: SiteViewModel, pid: Long, type: String, ownerId: Long, photos: List<Photo>) {
    val ctx = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Photo?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = pending; pending = null
        if (path != null) { if (ok) vm.addPhoto(pid, type, ownerId, File(path)) else File(path).delete() }
    }
    fun launchCamera() {
        val f = PhotoTools.newOriginalFile(ctx); pending = f.path
        camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
    }
    val prefs = remember { ctx.getSharedPreferences("location", android.content.Context.MODE_PRIVATE) }
    // A refusal is remembered, so photos are not held up by the same question every time.
    val photoLocation = rememberLocationAsk(
        why = "Hardhat Diary stamps your GPS position on each photo and saves it with the photo on this phone. The position is not sent anywhere. Without it, photos are stamped with date and time only.",
        onRefused = { prefs.edit().putBoolean("photoDeclined", true).apply(); launchCamera() },
        onReady = { launchCamera() },
    )
    Text("Photos (${photos.size})", fontWeight = FontWeight.Bold)
    Button(onClick = { if (prefs.getBoolean("photoDeclined", false)) launchCamera() else photoLocation() }) { Text("Take photo (date and GPS stamped)") }
    var importing by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        importing = uris.isNotEmpty()
        if (uris.isNotEmpty()) vm.importPhotos(pid, type, ownerId, uris) { failed ->
            importing = false
            if (failed > 0) android.widget.Toast.makeText(ctx, "$failed picture(s) could not be read.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    OutlinedButton(onClick = { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add from gallery") }
    if (importing) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Adding pictures...", style = MaterialTheme.typography.bodySmall) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(photos, key = { it.id }) { p ->
            val bmp by produceState<Bitmap?>(null, p.path) {
                value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(p.path, BitmapFactory.Options().apply { inSampleSize = 8 }) }
            }
            Column(Modifier.width(120.dp).clickable { editing = p }) {
                bmp?.let { Image(it.asImageBitmap(), "Photo, ${photoWhen(p)}", Modifier.size(120.dp), contentScale = ContentScale.Crop) }
                Text(p.caption.ifBlank { "Add caption" }, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
    editing?.let { p ->
        var cap by remember(p.id) { mutableStateOf(p.caption) }
        var typed by remember(p.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Photo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(photoWhen(p), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(cap, { cap = it }, label = { Text("Caption (e.g. which checklist item)") }, singleLine = true)
                    if (p.source != "camera" && p.origPath.isNotBlank() && (p.takenAt <= 0L || p.source == "gallery_manual"))
                        DateField("Date taken (typed by you, marked as such)", typed) { typed = it }
                }
            },
            confirmButton = { TextButton(onClick = { vm.savePhotoDetails(p, cap.trim(), typed); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { vm.deletePhoto(p); editing = null }) { Text("Delete photo") } },
        )
    }
}

private fun photoWhen(p: Photo): String =
    if (p.source == "camera") DateUtil.stamp(p.takenAt, p.tzId) + (if (p.lat != null) String.format(Locale.US, "  %.5f, %.5f", p.lat, p.lng) else "  (no GPS)")
    else PhotoStamp.imported(p.takenAt, p.lat, p.lng, p.source == "gallery_manual", p.tzId)



private fun hasLocation(ctx: android.content.Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == 0 ||
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == 0

/** Says why location is wanted before Android's own question appears. Runs [onReady] straight away if already allowed. */
@Composable
private fun rememberLocationAsk(why: String, onRefused: () -> Unit, onReady: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) onReady() else onRefused()
    }
    if (explaining) AlertDialog(
        onDismissRequest = { explaining = false },
        title = { Text("Use your location?") },
        text = { Text(why) },
        confirmButton = { TextButton(onClick = { explaining = false; perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { explaining = false; onRefused() }) { Text("Not now") } },
    )
    return { if (hasLocation(ctx)) onReady() else explaining = true }
}

/** Fills the weather field from the phone's GPS position. Only runs when tapped; a failure never changes the field. */
@Composable
fun WeatherFromGps(onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    fun run() {
        busy = true; note = "Getting your position..."
        scope.launch {
            try {
                val loc = PhotoTools.currentLocation(ctx)
                if (loc == null) { note = "No GPS position. Turn on location, or type the weather yourself."; return@launch }
                note = "Getting the weather..."
                onResult(Weather.forPosition(loc.latitude, loc.longitude))
                note = Weather.ATTRIBUTION
            } catch (e: Exception) {
                note = "Could not get the weather (no connection?). Nothing was changed. Type it yourself if you like."
            } finally { busy = false }
        }
    }
    val weatherLocation = rememberLocationAsk(
        why = "To fill in the weather, Hardhat Diary sends your position (to about 11 metres) to the MET Norway weather service when you tap this button. You can also type the weather yourself.",
        onRefused = { note = "Weather was not looked up. Type it yourself, or allow location for Hardhat Diary in your phone's settings." },
        onReady = { run() },
    )
    OutlinedButton(enabled = !busy, onClick = { weatherLocation() }) { Text("Fill weather from my GPS location") }
    if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
