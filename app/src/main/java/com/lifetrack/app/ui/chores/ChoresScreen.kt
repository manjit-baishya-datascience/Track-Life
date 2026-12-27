package com.lifetrack.app.ui.chores

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.Area
import com.lifetrack.app.data.RepeatType
import com.lifetrack.app.data.Subtask
import com.lifetrack.app.data.Task
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.data.TaskOps
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.formatDateTime
import com.lifetrack.app.util.formatTime
import com.lifetrack.app.util.today

private val tabs = listOf("Today", "All", "Habits", "History")

/** Chores tab: what is due, everything by area, daily habits and the history of what was done. */
@Composable
fun ChoresScreen(nav: NavController) {
    val app = app()
    val st = app.store
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val areas by st.areas.collectAsStateWithLifecycle()
    val subtasks by st.subtasks.collectAsStateWithLifecycle()
    val completions by st.completions.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("Today") }
    val today = today()

    val todo = tasks.filter { it.kind != TaskKind.HABIT && !it.done }
    val habits = tasks.filter { it.kind == TaskKind.HABIT }

    fun complete(t: Task) = app.io { TaskOps.complete(app.db, t, today) }
    fun open(t: Task) = nav.navigate(Routes.task(id = t.id))

    Screen("Chores") {
        item { Choices(tabs, tab, { it }, color = Lt.Chores) { tab = it } }

        when (tab) {
            "Today" -> {
                val overdue = todo.filter { it.dueDate != null && it.dueDate < today }.sortedBy { it.dueDate }
                val dueToday = todo.filter { it.dueDate == today }
                item {
                    BigCard(Lt.Chores) {
                        Text("Today", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            when {
                                dueToday.isEmpty() && overdue.isEmpty() -> "All clear"
                                else -> "${dueToday.size} due, ${overdue.size} overdue"
                            },
                            style = MaterialTheme.typography.headlineLarge,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("+ Chore", idle = Lt.Ink, idleInk = Color.White, onClick = { nav.navigate(Routes.task(kind = "CHORE")) })
                            Pill("+ Task", idle = Color.White, idleInk = Lt.Ink, onClick = { nav.navigate(Routes.task(kind = "TASK")) })
                        }
                    }
                }
                if (overdue.isNotEmpty()) {
                    item { Label("Overdue") }
                    items(overdue.size, key = { overdue[it].id }) { i -> TaskCard(overdue[i], areas, subtasks, true, ::complete, ::open) }
                }
                if (dueToday.isNotEmpty()) {
                    item { Label("Due today") }
                    items(dueToday.size, key = { dueToday[it].id }) { i -> TaskCard(dueToday[i], areas, subtasks, false, ::complete, ::open) }
                }
                if (overdue.isEmpty() && dueToday.isEmpty()) {
                    item { EmptyNote("Nothing is due. Chores without a date are under \"All\".") }
                }
            }

            "All" -> {
                if (todo.isEmpty()) item { EmptyNote("No chores or tasks yet. Tap + to add one.") }
                val groups = todo.groupBy { it.areaId }
                (areas.map { it.id } + listOf(null)).forEach { areaId ->
                    val list = groups[areaId].orEmpty().sortedBy { it.dueDate ?: Long.MAX_VALUE }
                    if (list.isNotEmpty()) {
                        item(key = "a$areaId") { Label(areas.firstOrNull { it.id == areaId }?.name ?: "No area") }
                        items(list.size, key = { list[it].id }) { i ->
                            val t = list[i]
                            TaskCard(t, areas, subtasks, t.dueDate != null && t.dueDate < today, ::complete, ::open)
                        }
                    }
                }
            }

            "Habits" -> {
                item { Pill("+ Habit", idle = Lt.Surface, onClick = { nav.navigate(Routes.task(kind = "HABIT")) }) }
                if (habits.isEmpty()) item { EmptyNote("No habits yet. A habit is something you tick off every day.") }
                items(habits.size, key = { habits[it].id }) { i ->
                    val h = habits[i]
                    val doneToday = completions.firstOrNull { it.taskId == h.id && it.doneDate == today }
                    val streak = TaskOps.streak(h.id, completions, today)
                    RowCard(
                        h.title,
                        subtitle = when (streak) {
                            0 -> "No streak yet"
                            1 -> "1 day streak"
                            else -> "$streak day streak"
                        },
                        onClick = { open(h) },
                    ) {
                        CircleButton(
                            Icons.Filled.Check, if (doneToday != null) "Undo" else "Mark done",
                            container = if (doneToday != null) Lt.Chores else Lt.Surface2,
                            tint = if (doneToday != null) Lt.Ink else Lt.Muted,
                        ) {
                            if (doneToday != null) app.io { app.db.tasks().save(doneToday.copy(deleted = true)) }
                            else complete(h)
                        }
                    }
                }
            }

            else -> {
                val byId = tasks.associateBy { it.id }
                val recent = completions.take(150)
                if (recent.isEmpty()) item { EmptyNote("Nothing has been ticked off yet.") }
                items(recent.size, key = { recent[it].id }) { i ->
                    val c = recent[i]
                    RowCard(byId[c.taskId]?.title ?: "Deleted item", subtitle = formatDateTime(c.doneAt))
                }
            }
        }
    }
}

/** One chore or task with a round tick button, its details and its checklist. */
@Composable
private fun TaskCard(
    t: Task,
    areas: List<Area>,
    subtasks: List<Subtask>,
    overdue: Boolean,
    onDone: (Task) -> Unit,
    onOpen: (Task) -> Unit,
) {
    val app = app()
    val steps = subtasks.filter { it.taskId == t.id }
    val details = listOfNotNull(
        t.dueDate?.let { formatDate(it) + (t.dueTime?.let { m -> ", " + formatTime(m) } ?: "") },
        areas.firstOrNull { it.id == t.areaId }?.name,
        when (t.repeatType) {
            RepeatType.NONE -> null
            RepeatType.FIXED -> "every ${t.repeatUnit.count(t.repeatEvery)}"
            RepeatType.AFTER_DONE -> "${t.repeatUnit.count(t.repeatEvery)} after it's done"
        },
        if (t.priority == 2) "high priority" else null,
    ).joinToString(" · ")

    BigCard(Lt.Surface, corner = 24.dp, padding = 14.dp, onClick = { onOpen(t) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.Filled.Check, "Mark done", container = Lt.Surface2, tint = Lt.Muted) { onDone(t) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodyMedium, color = if (overdue) Lt.Danger else Lt.Muted)
                }
            }
        }
        steps.forEach { s ->
            Text(
                (if (s.done) "●  " else "○  ") + s.title,
                color = if (s.done) Lt.Muted else Lt.Text,
                textDecoration = if (s.done) TextDecoration.LineThrough else null,
                modifier = Modifier.fillMaxWidth()
                    .clickable { app.io { app.db.tasks().setSubtaskDone(s.id, !s.done) } }
                    .padding(start = 56.dp, top = 8.dp, bottom = 2.dp),
            )
        }
    }
}
