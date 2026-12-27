package com.lifetrack.app.ui.projects

import com.lifetrack.app.data.LinkOps
import com.lifetrack.app.data.LinkType
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.links.LinksBlock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.Project
import com.lifetrack.app.data.Task
import com.lifetrack.app.data.TaskOps
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.Bar
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.FormDialog
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.SwitchRow
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.today

/** "Due in 5 days", "Due today", "3 days late" */
internal fun deadlineText(deadline: Long, today: Long): String {
    val days = deadline - today
    return when {
        days == 0L -> "Due today"
        days == 1L -> "Due tomorrow"
        days > 1 -> "Due in $days days"
        days == -1L -> "1 day late"
        else -> "${-days} days late"
    }
}

/** "3 of 7 tasks done" */
private fun progressText(tasks: List<Task>): String = when {
    tasks.isEmpty() -> "No tasks yet"
    else -> "${tasks.count { it.done }} of ${tasks.size} tasks done"
}

/** All projects: the ones you are working on first, finished ones below. */
@Composable
fun ProjectsScreen(nav: NavController) {
    val app = app()
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val tasks by app.store.tasks.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val today = today()
    val byProject = tasks.filter { it.projectId != null }.groupBy { it.projectId }

    @Composable
    fun row(p: Project) {
        val mine = byProject[p.id].orEmpty()
        val late = !p.done && p.deadline != null && p.deadline < today
        BigCard(Lt.Surface, corner = 24.dp, padding = 16.dp, onClick = { nav.navigate(Routes.project(p.id)) }) {
            Text(p.name, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(progressText(mine), p.deadline?.takeIf { !p.done }?.let { deadlineText(it, today) }).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = if (late) Lt.Danger else Lt.Muted,
            )
            if (mine.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Bar(mine.count { it.done } / mine.size.toFloat(), track = Lt.Surface2, fill = Lt.Projects)
            }
        }
    }

    Screen("Projects", onBack = { nav.popBackStack() }, bottomSpace = 40.dp) {
        item { Pill("+ Project", idle = Lt.Projects, idleInk = Lt.Ink, onClick = { adding = true }) }
        val active = projects.filter { !it.done }
        val finished = projects.filter { it.done }
        if (projects.isEmpty()) {
            item { EmptyNote("A project is a goal with its own tasks, notes and deadline, for example \"Renew passport\".") }
        }
        items(active.size, key = { active[it].id }) { i -> row(active[i]) }
        if (finished.isNotEmpty()) {
            item { Label("Finished") }
            items(finished.size, key = { finished[it].id }) { i -> row(finished[i]) }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        FormDialog("New project", onDismiss = { adding = false }, saveEnabled = name.isNotBlank(), onSave = {
            val p = Project(name = name.trim())
            app.io { app.db.projects().save(p) }
            nav.navigate(Routes.project(p.id))
        }) {
            Field(name, { name = it }, "Name")
        }
    }
}

/** One project: progress, deadline, its tasks and free notes. Changes are saved as you type. */
@Composable
fun ProjectScreen(id: String, nav: NavController) {
    val app = app()
    val dao = app.db.projects()
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val allTasks by app.store.tasks.collectAsStateWithLifecycle()
    val back: () -> Unit = { nav.popBackStack() }

    val p = projects.firstOrNull { it.id == id }
    if (p == null) {
        Screen("Project", onBack = back) {}
        return
    }
    val tasks = allTasks.filter { it.projectId == id }
    val open = tasks.filter { !it.done }.sortedBy { it.dueDate ?: Long.MAX_VALUE }
    val done = tasks.filter { it.done }
    val today = today()
    val links by app.store.links.collectAsStateWithLifecycle()
    val txns by app.store.txns.collectAsStateWithLifecycle()
    val linkedTxns = LinkOps.linkedIds(links, LinkType.PROJECT, id, LinkType.TXN)
    val spent = txns.filter { it.id in linkedTxns && it.type == TxnType.EXPENSE }.sumOf { it.amount }

    var name by remember(id) { mutableStateOf(p.name) }
    var notes by remember(id) { mutableStateOf(p.notes) }
    var askDelete by remember { mutableStateOf(false) }

    fun change(f: (Project) -> Project) = app.io { dao.save(f(p).copy(updatedAt = now())) }

    Screen(
        "Project",
        onBack = back,
        actions = { CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Field(name, { name = it; change { p -> p.copy(name = it.trim().ifEmpty { "Project" }) } }, "Name") }
        item {
            BigCard(Lt.Projects) {
                Text(
                    when {
                        p.done -> "Finished"
                        p.deadline != null -> deadlineText(p.deadline, today)
                        else -> "No deadline"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(progressText(tasks), style = MaterialTheme.typography.headlineMedium)
                if (tasks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Bar(done.size / tasks.size.toFloat())
                }
                // Expenses linked to this project add up to what it has cost so far.
                if (spent > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("Spent ${money(spent)} on this project", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        item { DateField("Deadline", p.deadline, allowClear = true) { day -> change { it.copy(deadline = day) } } }

        item { Label("Tasks") }
        items(open.size, key = { open[it].id }) { i ->
            val t = open[i]
            val late = t.dueDate != null && t.dueDate < today
            RowCard(
                t.title,
                subtitle = t.dueDate?.let { (if (late) "Was due " else "Due ") + formatDate(it).lowercase() },
                onClick = { nav.navigate(Routes.task(id = t.id)) },
            ) {
                CircleButton(Icons.Filled.Check, "Mark done", container = Lt.Surface2, tint = Lt.Muted) {
                    app.io { TaskOps.complete(app.db, t, today) }
                }
            }
        }
        item { Pill("+ Task", idle = Lt.Surface, onClick = { nav.navigate(Routes.task(kind = "TASK", project = id)) }) }
        if (done.isNotEmpty()) {
            item { Label("Done") }
            items(done.size, key = { done[it].id }) { i ->
                val t = done[i]
                RowCard(t.title, onClick = { nav.navigate(Routes.task(id = t.id)) }) {
                    CircleButton(Icons.Filled.Check, "Mark not done", container = Lt.Projects, tint = Lt.Ink) {
                        app.io { app.db.tasks().save(t.copy(done = false, updatedAt = now())) }
                    }
                }
            }
        }

        item { LinksBlock(LinkType.PROJECT, id, nav) }
        item { Label("Notes") }
        item { Field(notes, { notes = it; change { p -> p.copy(notes = it) } }, "Anything worth remembering", singleLine = false) }
        item { SwitchRow("Finished", p.done, subtitle = "Moves the project to the Finished list") { on -> change { it.copy(done = on) } } }
    }

    if (askDelete) {
        ConfirmDialog("Delete \"${p.name}\"?", "Its tasks are kept and stay under Chores.", onDismiss = { askDelete = false }) {
            app.io { dao.save(p.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}
