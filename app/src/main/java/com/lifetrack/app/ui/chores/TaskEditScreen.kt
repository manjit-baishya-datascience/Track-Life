package com.lifetrack.app.ui.chores

import androidx.navigation.NavController
import com.lifetrack.app.data.LinkType
import com.lifetrack.app.ui.links.LinksBlock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifetrack.app.data.Area
import com.lifetrack.app.data.RepeatType
import com.lifetrack.app.data.RepeatUnit
import com.lifetrack.app.data.Subtask
import com.lifetrack.app.data.Task
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.SwitchRow
import com.lifetrack.app.ui.components.TimeField
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.today

private val priorities = listOf(0 to "Low", 1 to "Medium", 2 to "High")

/** Add or change a chore, a one-off task or a habit. */
@Composable
fun TaskEditScreen(id: String?, startKind: String?, back: () -> Unit, projectId: String? = null, nav: NavController? = null) {
    val app = app()
    val st = app.store
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val areas by st.areas.collectAsStateWithLifecycle()
    val allSubtasks by st.subtasks.collectAsStateWithLifecycle()
    val existing = tasks.firstOrNull { it.id == id }
    val existingSteps = allSubtasks.filter { it.taskId == id }
    val k = existing?.id

    var title by remember(k) { mutableStateOf(existing?.title ?: "") }
    var kind by remember(k) { mutableStateOf(existing?.kind ?: TaskKind.entries.firstOrNull { it.name == startKind } ?: TaskKind.CHORE) }
    var areaId by remember(k) { mutableStateOf(existing?.areaId) }
    var priority by remember(k) { mutableStateOf(existing?.priority ?: 1) }
    var notes by remember(k) { mutableStateOf(existing?.notes ?: "") }
    // A new chore starts as due today; a new project task starts without a date.
    var dueDate by remember(k) { mutableStateOf(if (existing != null) existing.dueDate else if (projectId != null) null else today()) }
    var dueTime by remember(k) { mutableStateOf(existing?.dueTime) }
    var repeatType by remember(k) { mutableStateOf(existing?.repeatType ?: if (startKind == "CHORE") RepeatType.FIXED else RepeatType.NONE) }
    var repeatEvery by remember(k) { mutableStateOf((existing?.repeatEvery ?: 1).toString()) }
    var repeatUnit by remember(k) { mutableStateOf(existing?.repeatUnit ?: RepeatUnit.WEEK) }
    var reminder by remember(k) { mutableStateOf(existing?.reminder ?: false) }
    // Checklist steps: id, title, done
    val steps = remember(k, existingSteps.size) {
        mutableStateListOf<Triple<String?, String, Boolean>>().apply { existingSteps.forEach { add(Triple(it.id, it.title, it.done)) } }
    }
    var newStep by remember { mutableStateOf("") }
    var newArea by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }

    val habit = kind == TaskKind.HABIT

    fun save() {
        val every = repeatEvery.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
        val base = existing ?: Task(title = title, kind = kind, projectId = projectId)
        val task = if (habit) {
            base.copy(
                title = title.trim(), kind = kind, areaId = null, notes = notes.trim(), dueDate = null, dueTime = dueTime,
                repeatType = RepeatType.NONE, reminder = reminder && dueTime != null, updatedAt = now(),
            )
        } else {
            // A repeating chore needs a start date; a reminder needs a date too.
            val date = dueDate ?: if (repeatType != RepeatType.NONE || reminder) today() else null
            base.copy(
                title = title.trim(), kind = kind, areaId = areaId, priority = priority, notes = notes.trim(),
                dueDate = date, dueTime = dueTime, repeatType = repeatType, repeatEvery = every, repeatUnit = repeatUnit,
                reminder = reminder, updatedAt = now(),
            )
        }
        val list = if (habit) emptyList() else steps.mapIndexed { i, s ->
            Subtask(id = s.first ?: com.lifetrack.app.data.newId(), taskId = task.id, title = s.second, done = s.third, position = i)
        }
        app.io { app.db.tasks().saveTask(task, list) }
        back()
    }

    Screen(
        if (existing == null) "New ${kind.label.lowercase()}" else "Edit ${kind.label.lowercase()}",
        onBack = back,
        actions = { if (existing != null) CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Field(title, { title = it }, if (habit) "Habit, for example Read 20 minutes" else "What needs doing?") }
        item { Choices(TaskKind.entries, kind, { it.label }, color = Lt.Chores) { kind = it } }

        if (habit) {
            item { Text("A habit is ticked off once a day and keeps a streak.", color = Lt.Muted) }
            item { TimeField("Reminder time", dueTime, allowClear = true) { dueTime = it; if (it == null) reminder = false } }
            item { SwitchRow("Remind me every day", reminder && dueTime != null, subtitle = if (dueTime == null) "Set a time first" else null) { reminder = it && dueTime != null } }
        } else {
            item { Label("Area") }
            item {
                val options: List<Area?> = listOf<Area?>(null) + areas
                Choices(options, options.firstOrNull { it?.id == areaId }, { it?.name ?: "None" }, color = Lt.Chores) { areaId = it?.id }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(newArea, { newArea = it }, "New area", Modifier.weight(1f))
                    Pill("Add", idle = Lt.Surface, onClick = {
                        val name = newArea.trim()
                        if (name.isNotEmpty()) {
                            val a = Area(name = name)
                            app.io { app.db.tasks().save(a) }
                            areaId = a.id
                            newArea = ""
                        }
                    })
                }
            }
            item { Label("Priority") }
            item { Choices(priorities, priorities.first { it.first == priority }, { it.second }, color = Lt.Chores) { priority = it.first } }

            item { Label("When") }
            item { DateField("Due date", dueDate, allowClear = true) { dueDate = it } }
            item { TimeField("Time", dueTime, allowClear = true) { dueTime = it } }

            item { Label("Repeat") }
            item { Choices(RepeatType.entries, repeatType, { it.label }, color = Lt.Chores) { repeatType = it } }
            if (repeatType != RepeatType.NONE) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(repeatEvery, { repeatEvery = it }, "Every", Modifier.weight(1f), number = true)
                        RepeatUnit.entries.forEach { u ->
                            Pill(u.label, selected = u == repeatUnit, color = Lt.Chores, idle = Lt.Surface, onClick = { repeatUnit = u })
                        }
                    }
                }
                item {
                    Text(
                        if (repeatType == RepeatType.FIXED) "Stays on its schedule, for example every Sunday, even if you do it late."
                        else "The next date is counted from the day you actually do it.",
                        color = Lt.Muted,
                    )
                }
            }
            item { SwitchRow("Remind me", reminder, subtitle = "At the time above, or 9:00 AM if no time is set") { reminder = it } }

            item { Label("Checklist") }
            items(steps.size) { i ->
                RowCard(steps[i].second) {
                    CircleButton(Icons.Filled.Close, "Remove step", container = Lt.Surface2, size = 32.dp) { steps.removeAt(i) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(newStep, { newStep = it }, "Add a step", Modifier.weight(1f))
                    Pill("Add", idle = Lt.Surface, onClick = {
                        if (newStep.isNotBlank()) { steps.add(Triple(null, newStep.trim(), false)); newStep = "" }
                    })
                }
            }
        }

        item { Field(notes, { notes = it }, "Notes (optional)", singleLine = false) }
        if (existing != null && !habit && nav != null) item { LinksBlock(LinkType.TASK, existing.id, nav) }
        item { BigButton("Save", color = Lt.Chores, enabled = title.isNotBlank(), onClick = ::save) }
    }

    if (askDelete && existing != null) {
        ConfirmDialog("Delete \"${existing.title}\"?", "It will be removed from your lists.", onDismiss = { askDelete = false }) {
            app.io { app.db.tasks().save(existing.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}
