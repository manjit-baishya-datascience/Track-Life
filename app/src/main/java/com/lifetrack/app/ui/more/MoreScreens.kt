package com.lifetrack.app.ui.more

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.backup.Backup
import com.lifetrack.app.data.HomeCard
import com.lifetrack.app.data.Settings
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.FormDialog
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.SwitchRow
import com.lifetrack.app.ui.components.TimeField
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDateTime
import kotlinx.coroutines.launch

@Composable
fun MoreScreen(nav: NavController) {
    Screen("More") {
        item { Label("Sections") }
        item { RowCard("Investments", subtitle = "Funds, SIP plans, dividends, maturity dates", onClick = { nav.navigate(Routes.INVESTMENTS) }) }
        item { RowCard("Projects", subtitle = "Goals with their own tasks, notes and deadline", onClick = { nav.navigate(Routes.PROJECTS) }) }
        item { RowCard("Trackers", subtitle = "Your own things to track: numbers or yes / no", onClick = { nav.navigate(Routes.TRACKERS) }) }
        item { RowCard("Weekly review", subtitle = "How the week went, across every section", onClick = { nav.navigate(Routes.REVIEW) }) }
        item { Label("App") }
        item { RowCard("Settings", subtitle = "App lock, hidden amounts, reminders, budget month", onClick = { nav.navigate(Routes.SETTINGS) }) }
        item { RowCard("Backup and export", subtitle = "Weekly backup, restore, CSV for Excel", onClick = { nav.navigate(Routes.BACKUP) }) }
        item { RowCard("Home cards", subtitle = "Reorder or hide the cards on the home screen", onClick = { nav.navigate(Routes.HOME_CARDS) }) }
        item { Text("Life Track 0.4 · works fully offline", color = Lt.Muted, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Placeholder for a section that is planned but not built yet. */
@Composable
fun ComingSoonScreen(title: String, text: String, color: Color, back: (() -> Unit)?) {
    Screen(title, onBack = back) {
        item {
            BigCard(color) {
                Text("Not built yet", style = MaterialTheme.typography.headlineLarge)
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun SettingsScreen(nav: NavController) {
    val app = app()
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    fun change(f: (Settings) -> Settings) = app.io { app.prefs.update(f) }
    var editDay by remember { mutableStateOf(false) }

    Screen("Settings", onBack = { nav.popBackStack() }, bottomSpace = 40.dp) {
        item { Label("Privacy") }
        item { SwitchRow("App lock", s.appLock, subtitle = "Fingerprint, or your phone's PIN or pattern") { on -> change { it.copy(appLock = on) } } }
        item { SwitchRow("Hide amounts", s.hideAmounts, subtitle = "Shows dots until you tap the lock icon on Home") { on -> change { it.copy(hideAmounts = on) } } }

        item { Label("Finance") }
        item { RowCard("Budget month starts on day", subtitle = "Currently day ${s.monthStartDay} of each month", onClick = { editDay = true }) }

        item { Label("Reminders") }
        item { SwitchRow("Morning summary", s.morningOn, subtitle = "What is due today") { on -> change { it.copy(morningOn = on) } } }
        if (s.morningOn) item { TimeField("Morning summary time", s.morningTime) { t -> if (t != null) change { it.copy(morningTime = t) } } }
        item { SwitchRow("Evening reminder", s.eveningOn, subtitle = "A nudge to log your day") { on -> change { it.copy(eveningOn = on) } } }
        if (s.eveningOn) item { TimeField("Evening reminder time", s.eveningTime) { t -> if (t != null) change { it.copy(eveningTime = t) } } }

        item { SwitchRow("Weekly review", s.reviewOn, subtitle = "Sunday at 10:00 AM, about the week that ended") { on -> change { it.copy(reviewOn = on) } } }

        item { Label("Fitness") }
        item { SwitchRow("Steps from Health Connect", s.healthOn, subtitle = if (s.healthOn) "Turn off to stop reading steps" else "Turn this on from the Fitness tab", ) { on -> if (!on) change { it.copy(healthOn = false) } } }

        item { Label("Quiet hours") }
        item { Text("Chore and habit reminders that fall in quiet hours wait until quiet hours end.", color = Lt.Muted) }
        item { TimeField("Quiet from", s.quietStart) { t -> if (t != null) change { it.copy(quietStart = t) } } }
        item { TimeField("Quiet until", s.quietEnd) { t -> if (t != null) change { it.copy(quietEnd = t) } } }
    }

    if (editDay) {
        var text by remember { mutableStateOf(s.monthStartDay.toString()) }
        val day = text.trim().toIntOrNull()?.takeIf { it in 1..28 }
        FormDialog("Budget month starts on", onDismiss = { editDay = false }, saveEnabled = day != null, onSave = { change { it.copy(monthStartDay = day!!) } }) {
            Field(text, { text = it }, "Day of month (1-28)", number = true)
        }
    }
}

private val cardNames = mapOf(
    "finance" to "Finance", "chores" to "Chores", "fitness" to "Fitness",
    "investments" to "Investments", "projects" to "Projects", "trackers" to "Trackers",
)

/** Reorder the home cards with the arrows, hide one with its switch. */
@Composable
fun HomeCardsScreen(back: () -> Unit) {
    val app = app()
    val cards by app.store.homeCards.collectAsStateWithLifecycle()

    fun save(list: List<HomeCard>) = app.io { app.db.home().save(list.mapIndexed { i, c -> c.copy(position = i) }) }
    fun move(index: Int, by: Int) {
        val target = index + by
        if (target !in cards.indices) return
        val list = cards.toMutableList()
        val item = list.removeAt(index)
        list.add(target, item)
        save(list)
    }

    Screen("Home cards", onBack = back, bottomSpace = 40.dp) {
        items(cards.size, key = { cards[it].id }) { i ->
            val c = cards[i]
            RowCard(cardNames[c.id] ?: c.id) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CircleButton(Icons.Filled.KeyboardArrowUp, "Move up", container = Lt.Surface2, size = 36.dp) { move(i, -1) }
                    CircleButton(Icons.Filled.KeyboardArrowDown, "Move down", container = Lt.Surface2, size = 36.dp) { move(i, 1) }
                    Switch(checked = c.visible, onCheckedChange = { on -> save(cards.map { if (it.id == c.id) it.copy(visible = on) else it }) })
                }
            }
        }
    }
}

/** Closes the app completely and opens it again (needed after a restore). */
private fun restart(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    Runtime.getRuntime().exit(0)
}

@Composable
fun BackupScreen(back: () -> Unit) {
    val app = app()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    var status by remember { mutableStateOf("") }
    var restoreFile by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf(s.backupPassword) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            app.io {
                app.prefs.update { it.copy(backupFolder = uri.toString()) }
                Backup.ensureWeekly(app)
            }
            status = "Folder chosen. A backup will be made about once a week."
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreFile = uri }

    val hasFolder = s.backupFolder.isNotEmpty()

    Screen("Backup and export", onBack = back, bottomSpace = 40.dp) {
        item {
            BigCard(Lt.Cream) {
                Text(if (hasFolder) "Weekly backup is on" else "Backup is off", style = MaterialTheme.typography.headlineMedium)
                Text(
                    when {
                        !hasFolder -> "Choose a folder on your phone to turn it on."
                        s.lastBackup == 0L -> "No backup made yet."
                        else -> "Last backup: ${formatDateTime(s.lastBackup)}"
                    }
                )
            }
        }
        item { RowCard(if (hasFolder) "Change backup folder" else "Choose backup folder", subtitle = if (hasFolder) Uri.parse(s.backupFolder).lastPathSegment else "Tip: make a folder called LifeTrack in Documents", onClick = { pickFolder.launch(null) }) }
        item {
            Field(password, {
                password = it
                app.io { app.prefs.update { p -> p.copy(backupPassword = it) } }
            }, "Backup password (optional)")
        }
        item { Text("With a password the backup file is encrypted. If you forget the password, that backup cannot be opened by anyone. Leave it empty for a plain file.", color = Lt.Muted) }

        item { BigButton("Back up now", enabled = hasFolder) { scope.launch { status = Backup.backupNow(app).fold({ "Saved $it" }, { "Backup failed: ${it.message}" }) } } }
        item { BigButton("Export CSV for Excel", color = Lt.Surface, ink = Lt.Text, enabled = hasFolder) { scope.launch { status = Backup.exportCsv(app).fold({ "Saved $it to the backup folder" }, { "Export failed: ${it.message}" }) } } }
        item { BigButton("Restore from a backup file", color = Lt.Surface, ink = Lt.Text) { pickFile.launch(arrayOf("*/*")) } }
        if (status.isNotEmpty()) item { Text(status, color = Lt.Text) }
    }

    restoreFile?.let { file ->
        ConfirmDialog(
            "Replace all data?",
            "Everything now in the app is replaced by the contents of this backup. The app then restarts.",
            confirm = "Restore",
            onDismiss = { restoreFile = null },
        ) {
            scope.launch {
                val result = Backup.restore(app, file, password)
                if (result.isSuccess) restart(context) else status = "Restore failed: ${result.exceptionOrNull()?.message}"
            }
        }
    }
}
