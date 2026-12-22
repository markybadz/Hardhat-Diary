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
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

sealed interface Screen {
    data object Projects : Screen
    data class Home(val projectId: Long) : Screen
    data class Entry(val projectId: Long, val id: Long) : Screen
    data class IssueEdit(val projectId: Long, val id: Long) : Screen
}

@Composable
fun SiteApp(vm: SiteViewModel = viewModel()) {
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Projects) }
    BackHandler(enabled = screen !is Screen.Projects) {
        screen = when (val s = screen) {
            is Screen.Entry -> Screen.Home(s.projectId)
            is Screen.IssueEdit -> Screen.Home(s.projectId)
            else -> Screen.Projects
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            when (val s = screen) {
                Screen.Projects -> ProjectsScreen(vm) { screen = Screen.Home(it) }
                is Screen.Home -> HomeScreen(vm, s.projectId, onBack = { screen = Screen.Projects },
                    openEntry = { screen = Screen.Entry(s.projectId, it) }, openIssue = { screen = Screen.IssueEdit(s.projectId, it) })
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
            is Screen.Home -> "h:${s.projectId}"
            is Screen.Entry -> "e:${s.projectId}:${s.id}"
            is Screen.IssueEdit -> "i:${s.projectId}:${s.id}"
        }
    },
    restore = { str ->
        val p = str.split(":")
        when (p[0]) {
            "h" -> Screen.Home(p[1].toLong())
            "e" -> Screen.Entry(p[1].toLong(), p[2].toLong())
            "i" -> Screen.IssueEdit(p[1].toLong(), p[2].toLong())
            else -> Screen.Projects
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { if (onBack != null) TextButton(onClick = onBack) { Text("Back") } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primary, titleContentColor = androidx.compose.ui.graphics.Color.White,
            navigationIconContentColor = androidx.compose.ui.graphics.Color.White, actionIconContentColor = androidx.compose.ui.graphics.Color.White),
    )
}

@Composable
fun ColumnScope.ProjectsScreen(vm: SiteViewModel, open: (Long) -> Unit) {
    val projects by vm.projects.collectAsStateWithLifecycle(emptyList())
    var adding by remember { mutableStateOf(false) }
    Bar("Projects")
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
        var name by remember { mutableStateOf("") }; var loc by remember { mutableStateOf("") }; var client by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Project name") }, singleLine = true)
                    OutlinedTextField(loc, { loc = it }, label = { Text("Location") }, singleLine = true)
                    OutlinedTextField(client, { client = it }, label = { Text("Client / owner") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { adding = false; vm.addProject(name, loc, client) { open(it) } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ColumnScope.HomeScreen(vm: SiteViewModel, pid: Long, onBack: () -> Unit, openEntry: (Long) -> Unit, openIssue: (Long) -> Unit) {
    val ctx = LocalContext.current
    val project by produceState<Project?>(null, pid) { value = vm.dao.project(pid) }
    val entries by vm.dao.diary(pid).collectAsStateWithLifecycle(emptyList())
    val counts by vm.dao.entryPhotoCounts(pid).collectAsStateWithLifecycle(emptyList())
    val issues by vm.dao.issues(pid).collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Bar(project?.name ?: "", onBack, actions = { TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = androidx.compose.ui.graphics.Color.White) } })
    TabRow(selectedTabIndex = tab) {
        listOf("Diary", "Issues", "Report").forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
    }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        when (tab) {
            0 -> {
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
            1 -> {
                LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(issues, key = { it.id }) { i ->
                        Card(Modifier.fillMaxWidth().clickable { openIssue(i.id) }) {
                            Column(Modifier.padding(14.dp)) {
                                Text(i.title.ifBlank { "(untitled)" }, fontWeight = FontWeight.Bold)
                                Text((if (i.open) "OPEN" else "CLOSED") + "  |  ${i.priority}" + if (i.location.isNotBlank()) "  |  ${i.location}" else "", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(onClick = { vm.newIssue(pid, openIssue) }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Text("New issue") }
            }
            else -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("PDF site report", style = MaterialTheme.typography.titleMedium)
                Text("Includes every diary entry with its dated, GPS-stamped photos, plus the full issue list. ${entries.size} entries, ${issues.size} issues.")
                Button(enabled = !busy, onClick = {
                    busy = true
                    vm.buildReport(pid) { r ->
                        busy = false
                        r.onSuccess { f ->
                            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                            val i = Intent(Intent.ACTION_SEND).apply { type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            ctx.startActivity(Intent.createChooser(i, "Share report"))
                        }.onFailure { android.widget.Toast.makeText(ctx, "Report failed: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
                    }
                }) { Text(if (busy) "Building..." else "Generate and share PDF") }
            }
        }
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
    var date by remember { mutableStateOf(e.date) }
    var weather by remember { mutableStateOf(e.weather) }
    var manpower by remember { mutableStateOf(if (e.manpower == 0) "" else e.manpower.toString()) }
    var work by remember { mutableStateOf(e.workDone) }
    var notes by remember { mutableStateOf(e.notes) }
    val photos by vm.dao.photos("entry", id).collectAsStateWithLifecycle(emptyList())
    fun current() = e.copy(date = date.trim(), weather = weather.trim(), manpower = manpower.toIntOrNull() ?: 0, workDone = work.trim(), notes = notes.trim())
    // Autosave when leaving.
    DisposableEffect(Unit) { onDispose { vm.saveEntry(current()) } }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(date, { date = it }, label = { Text("Date (yyyy-MM-dd)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(weather, { weather = it }, label = { Text("Weather") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(manpower, { manpower = it.filter(Char::isDigit) }, label = { Text("Workers on site") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(work, { work = it }, label = { Text("Work done today") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes, delays, instructions") }, minLines = 3, modifier = Modifier.fillMaxWidth())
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
    var title by remember { mutableStateOf(i.title) }
    var desc by remember { mutableStateOf(i.description) }
    var loc by remember { mutableStateOf(i.location) }
    var prio by remember { mutableStateOf(i.priority) }
    var open by remember { mutableStateOf(i.open) }
    val photos by vm.dao.photos("issue", id).collectAsStateWithLifecycle(emptyList())
    DisposableEffect(Unit) { onDispose { vm.saveIssue(i.copy(title = title.trim(), description = desc.trim(), location = loc.trim(), priority = prio, open = open)) } }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(loc, { loc = it }, label = { Text("Location on site (e.g. Level 3, Grid C-4)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Priority")
            listOf("Low", "Medium", "High").forEach { p -> FilterChip(selected = prio == p, onClick = { prio = p }, label = { Text(p) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Open"); Spacer(Modifier.width(8.dp)); Switch(open, { open = it }); Spacer(Modifier.width(8.dp)); Text(if (open) "Open" else "Closed") }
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
        val f = PhotoTools.newPhotoFile(ctx); pending = f.path
        camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { launchCamera() }
    Text("Photos (${photos.size})", fontWeight = FontWeight.Bold)
    Button(onClick = {
        val has = androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == 0 ||
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == 0
        if (has) launchCamera() else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }) { Text("Take photo (date and GPS stamped)") }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(photos, key = { it.id }) { p ->
            val bmp by produceState<Bitmap?>(null, p.path) {
                value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(p.path, BitmapFactory.Options().apply { inSampleSize = 8 }) }
            }
            Column(Modifier.width(120.dp).clickable { editing = p }) {
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(120.dp), contentScale = ContentScale.Crop) }
                Text(p.caption.ifBlank { "Add caption" }, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
    editing?.let { p ->
        var cap by remember(p.id) { mutableStateOf(p.caption) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Photo") },
            text = {
                Column {
                    Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(p.takenAt)) +
                        (if (p.lat != null) String.format(Locale.US, "  %.5f, %.5f", p.lat, p.lng) else "  (no GPS)"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(cap, { cap = it }, label = { Text("Caption") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { vm.saveCaption(p, cap.trim()); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { vm.deletePhoto(p); editing = null }) { Text("Delete photo") } },
        )
    }
}
