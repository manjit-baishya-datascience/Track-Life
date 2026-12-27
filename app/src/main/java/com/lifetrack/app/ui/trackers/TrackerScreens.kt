package com.lifetrack.app.ui.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.App
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.Tracker
import com.lifetrack.app.data.TrackerEntry
import com.lifetrack.app.data.TrackerKind
import com.lifetrack.app.data.TrackerOps
import com.lifetrack.app.data.formatNumber
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.FormDialog
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.today
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Ticks a yes / no tracker for today, or takes the tick away again. */
internal fun toggleToday(app: App, t: Tracker, entries: List<TrackerEntry>) {
    val today = today()
    val mine = entries.filter { it.trackerId == t.id && it.date == today }
    if (mine.isEmpty()) app.io { app.db.extras().save(TrackerEntry(trackerId = t.id, date = today, value = 1.0)) }
    else app.io { mine.forEach { app.db.extras().save(it.copy(deleted = true, updatedAt = now())) } }
}

/** The tick (yes / no) or "+ Log" button (number) shown next to a tracker. */
@Composable
internal fun TrackerAction(t: Tracker, entries: List<TrackerEntry>, onLog: () -> Unit) {
    val app = app()
    if (t.kind == TrackerKind.YES_NO) {
        val yes = TrackerOps.days(t.id, entries, today(), today()) > 0
        CircleButton(
            Icons.Filled.Check, if (yes) "Mark as no" else "Mark as yes",
            container = if (yes) Lt.Cream else Lt.Surface2, tint = if (yes) Lt.Ink else Lt.Muted,
        ) { toggleToday(app, t, entries) }
    } else {
        Pill("+ Log", idle = Lt.Cream, idleInk = Lt.Ink, onClick = onLog)
    }
}

/** Your own trackers, each with today's value and a quick way to log. */
@Composable
fun TrackersScreen(nav: NavController) {
    val app = app()
    val trackers by app.store.trackers.collectAsStateWithLifecycle()
    val entries by app.store.trackerEntries.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var logFor by remember { mutableStateOf<Tracker?>(null) }
    val today = today()
    val weekStart = FitnessOps.weekStart(today)

    Screen("Trackers", onBack = { nav.popBackStack() }, bottomSpace = 40.dp) {
        item { Pill("+ Tracker", idle = Lt.Cream, idleInk = Lt.Ink, onClick = { adding = true }) }
        if (trackers.isEmpty()) {
            item { EmptyNote("Track anything of your own: hours of sleep, pages read, glasses of water, or a simple yes / no such as \"Meditated\".") }
        }
        items(trackers.size, key = { trackers[it].id }) { i ->
            val t = trackers[i]
            RowCard(
                t.name,
                subtitle = "Today: " + TrackerOps.describe(t, entries, today, today) + " · this week: " + TrackerOps.describe(t, entries, weekStart, today),
                onClick = { nav.navigate(Routes.tracker(t.id)) },
            ) { TrackerAction(t, entries) { logFor = t } }
        }
    }

    if (adding) {
        TrackerDialog(null, onDismiss = { adding = false }, onDelete = null) { name, kind, unit ->
            app.io { app.db.extras().save(Tracker(name = name, kind = kind, unit = unit)) }
        }
    }
    logFor?.let { t ->
        LogDialog(t, null, onDismiss = { logFor = null }, onDelete = null) { value, date, note ->
            app.io { app.db.extras().save(TrackerEntry(trackerId = t.id, date = date, value = value, note = note)) }
        }
    }
}

/** One tracker: today, the last seven days, longer totals and every entry. */
@Composable
fun TrackerScreen(id: String, back: () -> Unit) {
    val app = app()
    val dao = app.db.extras()
    val trackers by app.store.trackers.collectAsStateWithLifecycle()
    val allEntries by app.store.trackerEntries.collectAsStateWithLifecycle()
    val t = trackers.firstOrNull { it.id == id }
    if (t == null) {
        Screen("Tracker", onBack = back) {}
        return
    }
    val entries = allEntries.filter { it.trackerId == id }
    val today = today()
    var editing by remember { mutableStateOf(false) }
    var logging by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<TrackerEntry?>(null) }

    Screen(
        t.name, onBack = back,
        actions = { CircleButton(Icons.Filled.Edit, "Edit", container = Lt.Surface) { editing = true } },
        bottomSpace = 40.dp,
    ) {
        item {
            BigCard(Lt.Cream) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Today", style = MaterialTheme.typography.bodyMedium)
                        Text(TrackerOps.describe(t, entries, today, today), style = MaterialTheme.typography.displaySmall)
                    }
                    if (t.kind == TrackerKind.YES_NO) {
                        val yes = TrackerOps.days(t.id, entries, today, today) > 0
                        CircleButton(Icons.Filled.Check, if (yes) "Mark as no" else "Mark as yes", container = if (yes) Lt.Ink else Color.White, tint = if (yes) Color.White else Lt.Muted, size = 56.dp) {
                            toggleToday(app, t, entries)
                        }
                    } else {
                        Pill("+ Log", idle = Lt.Ink, idleInk = Color.White, onClick = { logging = true })
                    }
                }
                Spacer(Modifier.height(16.dp))
                // The last seven days, oldest on the left.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (day in (today - 6)..today) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                if (t.kind == TrackerKind.YES_NO) (if (TrackerOps.days(t.id, entries, day, day) > 0) "●" else "○")
                                else formatNumber(TrackerOps.total(t.id, entries, day, day)),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        }
        item {
            val days30 = TrackerOps.days(t.id, entries, today - 29, today)
            val text = if (t.kind == TrackerKind.YES_NO) "$days30 of the last 30 days"
            else {
                val total = TrackerOps.total(t.id, entries, today - 29, today)
                val average = if (days30 == 0) 0.0 else total / days30
                "${formatNumber(total)} ${t.unit} in 30 days · ${formatNumber(average)} on the days you logged".replace("  ", " ")
            }
            RowCard("Last 30 days", subtitle = text)
        }
        item { Pill("+ Entry for another day", idle = Lt.Surface, onClick = { logging = true }) }

        item { Label("Entries") }
        if (entries.isEmpty()) item { EmptyNote("Nothing logged yet.") }
        val shown = entries.take(200)
        items(shown.size, key = { shown[it].id }) { i ->
            val e = shown[i]
            RowCard(
                if (t.kind == TrackerKind.YES_NO) "Yes" else (formatNumber(e.value) + " " + t.unit).trim(),
                subtitle = formatDate(e.date) + if (e.note.isNotEmpty()) " · " + e.note else "",
                onClick = { editEntry = e },
            )
        }
    }

    if (editing) {
        TrackerDialog(
            t, onDismiss = { editing = false },
            onDelete = { app.io { dao.save(t.copy(deleted = true, updatedAt = now())) }; back() },
        ) { name, kind, unit -> app.io { dao.save(t.copy(name = name, kind = kind, unit = unit, updatedAt = now())) } }
    }
    if (logging || editEntry != null) {
        val e = editEntry
        LogDialog(
            t, e, onDismiss = { logging = false; editEntry = null },
            onDelete = if (e == null) null else { { app.io { dao.save(e.copy(deleted = true, updatedAt = now())) } } },
        ) { value, date, note ->
            val entry = e?.copy(value = value, date = date, note = note, updatedAt = now())
                ?: TrackerEntry(trackerId = id, date = date, value = value, note = note)
            app.io { dao.save(entry) }
        }
    }
}

@Composable
private fun TrackerDialog(t: Tracker?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String, TrackerKind, String) -> Unit) {
    var name by remember { mutableStateOf(t?.name ?: "") }
    var kind by remember { mutableStateOf(t?.kind ?: TrackerKind.NUMBER) }
    var unit by remember { mutableStateOf(t?.unit ?: "") }
    FormDialog(
        if (t == null) "New tracker" else "Edit tracker",
        onDismiss = onDismiss, saveEnabled = name.isNotBlank(),
        onSave = { onSave(name.trim(), kind, if (kind == TrackerKind.NUMBER) unit.trim() else "") }, onDelete = onDelete,
    ) {
        Field(name, { name = it }, "Name, for example Sleep")
        Choices(TrackerKind.entries, kind, { it.label }, color = Lt.Cream) { kind = it }
        if (kind == TrackerKind.NUMBER) Field(unit, { unit = it }, "Unit, for example hours (optional)")
    }
}

/** Log a value, or change one. For a yes / no tracker only the day is asked. */
@Composable
internal fun LogDialog(
    t: Tracker, e: TrackerEntry?, onDismiss: () -> Unit, onDelete: (() -> Unit)?,
    onSave: (Double, Long, String) -> Unit,
) {
    var text by remember { mutableStateOf(e?.let { formatNumber(it.value).replace(",", "") } ?: "") }
    var date by remember { mutableStateOf(e?.date ?: today()) }
    var note by remember { mutableStateOf(e?.note ?: "") }
    val yesNo = t.kind == TrackerKind.YES_NO
    val value = if (yesNo) 1.0 else text.replace(",", "").trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    FormDialog(
        if (e == null) "Log ${t.name}" else "Edit entry",
        onDismiss = onDismiss, saveEnabled = value != null,
        onSave = { onSave(value!!, date, note.trim()) }, onDelete = onDelete,
    ) {
        if (!yesNo) Field(text, { text = it }, if (t.unit.isEmpty()) "Value" else "Value in ${t.unit}", number = true)
        DateField("Date", date) { if (it != null) date = it }
        Field(note, { note = it }, "Note (optional)")
    }
}
