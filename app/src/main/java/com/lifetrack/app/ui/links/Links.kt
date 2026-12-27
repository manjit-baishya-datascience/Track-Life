package com.lifetrack.app.ui.links

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.Link
import com.lifetrack.app.data.LinkOps
import com.lifetrack.app.data.LinkType
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate

/** One thing that can be linked: what to show for it and which screen opens it. */
class LinkItem(val type: LinkType, val id: String, val title: String, val subtitle: String, val route: String)

/** Everything that can be linked, by kind, newest first. */
@Composable
private fun linkItems(): Map<LinkType, List<LinkItem>> {
    val st = app().store
    val txns by st.txns.collectAsStateWithLifecycle()
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val projects by st.projects.collectAsStateWithLifecycle()
    val investments by st.investments.collectAsStateWithLifecycle()
    val workouts by st.workouts.collectAsStateWithLifecycle()
    return mapOf(
        LinkType.TXN to txns.map {
            LinkItem(LinkType.TXN, it.id, it.type.label + " " + money(it.amount) + if (it.note.isNotEmpty()) " · " + it.note else "", formatDate(it.date), Routes.txn(id = it.id))
        },
        LinkType.TASK to tasks.filter { it.kind != TaskKind.HABIT }.map {
            LinkItem(LinkType.TASK, it.id, it.title, if (it.done) "Done" else it.dueDate?.let { d -> "Due " + formatDate(d).lowercase() } ?: "No date", Routes.task(id = it.id))
        },
        LinkType.PROJECT to projects.map {
            LinkItem(LinkType.PROJECT, it.id, it.name, if (it.done) "Finished" else "In progress", Routes.project(it.id))
        },
        LinkType.INVESTMENT to investments.map {
            LinkItem(LinkType.INVESTMENT, it.id, it.name, it.kind.label, Routes.investment(it.id))
        },
        LinkType.WORKOUT to workouts.map {
            LinkItem(LinkType.WORKOUT, it.id, it.name, formatDate(it.date), Routes.workout(it.id))
        },
    )
}

/**
 * The "Linked" block shown on a transaction, task, project, investment or gym session.
 * A link works in both directions: it shows on both items.
 */
@Composable
fun LinksBlock(type: LinkType, id: String, nav: NavController) {
    val app = app()
    val links by app.store.links.collectAsStateWithLifecycle()
    val all = linkItems()
    var picking by remember { mutableStateOf(false) }

    val mine: List<Pair<Link, LinkItem>> = LinkOps.of(links, type, id).mapNotNull { (link, otherType, otherId) ->
        all[otherType]?.firstOrNull { it.id == otherId }?.let { link to it }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label("Linked")
        mine.forEach { (link, item) ->
            RowCard(item.title, subtitle = item.type.label + " · " + item.subtitle, onClick = { nav.navigate(item.route) }) {
                CircleButton(Icons.Filled.Close, "Remove link", container = Lt.Surface2, tint = Lt.Muted, size = 32.dp) {
                    app.io { app.db.extras().save(link.copy(deleted = true)) }
                }
            }
        }
        Pill("+ Link", idle = Lt.Surface, onClick = { picking = true })
    }

    if (picking) {
        val taken = mine.map { it.second.type to it.second.id }.toSet() + (type to id)
        LinkPicker(all, taken, start = LinkType.entries.first { it != type }, onDismiss = { picking = false }) { item ->
            app.io { app.db.extras().save(Link(aType = type, aId = id, bType = item.type, bId = item.id)) }
        }
    }
}

/** Pop-up to choose what to link to: pick a kind, then an item. */
@Composable
private fun LinkPicker(
    all: Map<LinkType, List<LinkItem>>, taken: Set<Pair<LinkType, String>>, start: LinkType,
    onDismiss: () -> Unit, onPick: (LinkItem) -> Unit,
) {
    var kind by remember { mutableStateOf(start) }
    var query by remember { mutableStateOf("") }
    val shown = all[kind].orEmpty()
        .filter { (it.type to it.id) !in taken && (query.isBlank() || it.title.contains(query.trim(), ignoreCase = true)) }
        .take(100)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link to") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choices(LinkType.entries, kind, { it.label }) { kind = it }
                Field(query, { query = it }, "Search")
                LazyColumn(Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (shown.isEmpty()) item { EmptyNote("Nothing to link here.") }
                    items(shown.size, key = { shown[it].id }) { i ->
                        val item = shown[i]
                        RowCard(item.title, subtitle = item.subtitle, onClick = { onPick(item); onDismiss() })
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
