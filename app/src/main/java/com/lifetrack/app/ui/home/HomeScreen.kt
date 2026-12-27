package com.lifetrack.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.InvestOps
import com.lifetrack.app.data.Sections
import com.lifetrack.app.data.TrackerOps
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.balances
import com.lifetrack.app.data.totalOf
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.LocalHideAmounts
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.projects.deadlineText
import com.lifetrack.app.ui.tab
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.budgetPeriod
import com.lifetrack.app.util.formatKm
import com.lifetrack.app.util.formatLongDate
import com.lifetrack.app.util.formatMinutes
import com.lifetrack.app.util.formatShortDate
import com.lifetrack.app.util.today
import java.time.LocalTime

/** First screen: one big card per section. Order and visibility are set in More > Home cards. */
@Composable
fun HomeScreen(nav: NavController) {
    val app = app()
    val st = app.store
    val cards by st.homeCards.collectAsStateWithLifecycle()
    val settings by st.settings.collectAsStateWithLifecycle()
    val hidden = LocalHideAmounts.current

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }

    Screen(
        title = greeting,
        actions = {
            if (settings?.hideAmounts == true) {
                CircleButton(Icons.Filled.Lock, if (hidden) "Show amounts" else "Hide amounts", container = if (hidden) Lt.Surface else Color.White, tint = if (hidden) Lt.Text else Lt.Ink) {
                    app.revealed = !app.revealed
                }
            }
        },
    ) {
        item { Text(formatLongDate(today()), color = Lt.Muted, style = MaterialTheme.typography.bodyLarge) }
        cards.filter { it.visible }.forEach { card ->
            item(key = card.id) {
                when (card.id) {
                    Sections.FINANCE -> FinanceCard { nav.tab(Routes.FINANCE) }
                    Sections.CHORES -> ChoresCard { nav.tab(Routes.CHORES) }
                    Sections.FITNESS -> FitnessCard { nav.tab(Routes.FITNESS) }
                    Sections.INVESTMENTS -> InvestmentsCard { nav.navigate(Routes.INVESTMENTS) }
                    Sections.PROJECTS -> ProjectsCard { nav.navigate(Routes.PROJECTS) }
                    Sections.TRACKERS -> TrackersCard { nav.navigate(Routes.TRACKERS) }
                }
            }
        }
    }
}

@Composable
private fun CardHeader(title: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        CircleButton(Icons.AutoMirrored.Filled.ArrowForward, "Open $title", onClick = onOpen)
    }
}

@Composable
private fun FinanceCard(onOpen: () -> Unit) {
    val st = app().store
    val txns by st.txns.collectAsStateWithLifecycle()
    val accounts by st.accounts.collectAsStateWithLifecycle()
    val budgets by st.budgets.collectAsStateWithLifecycle()
    val settings by st.settings.collectAsStateWithLifecycle()
    val (from, to) = budgetPeriod(settings?.monthStartDay ?: 4)
    val spent = totalOf(txns, TxnType.EXPENSE, from, to)
    val overall = budgets.firstOrNull { it.categoryId == null }?.monthlyLimit
    val netWorth = balances(accounts, txns).values.sum()

    BigCard(Lt.Finance, onClick = onOpen) {
        CardHeader("Finance", onOpen)
        Spacer(Modifier.height(28.dp))
        Text("Spent since ${formatShortDate(from)}", style = MaterialTheme.typography.bodyMedium)
        Text(money(spent), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (overall != null) {
                val left = overall - spent
                Pill(if (left >= 0) "${money(left)} left" else "${money(-left)} over", idle = Color.White, idleInk = Lt.Ink)
            }
            Pill("Net worth ${money(netWorth)}", idle = Color.White, idleInk = Lt.Ink)
        }
    }
}

@Composable
private fun ChoresCard(onOpen: () -> Unit) {
    val st = app().store
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val completions by st.completions.collectAsStateWithLifecycle()
    val today = today()
    val open = tasks.filter { it.kind != TaskKind.HABIT && !it.done && it.dueDate != null }
    val dueToday = open.count { it.dueDate == today }
    val overdue = open.count { it.dueDate!! < today }
    val habits = tasks.filter { it.kind == TaskKind.HABIT }
    val habitsDone = habits.count { h -> completions.any { it.taskId == h.id && it.doneDate == today } }

    BigCard(Lt.Chores, onClick = onOpen) {
        CardHeader("Chores", onOpen)
        Spacer(Modifier.height(28.dp))
        Text("Today", style = MaterialTheme.typography.bodyMedium)
        Text(
            when (dueToday) {
                0 -> "Nothing due today"
                1 -> "You have 1 task for today"
                else -> "You have $dueToday tasks for today"
            },
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (overdue > 0) Pill("$overdue overdue", idle = Lt.Ink, idleInk = Color.White)
            if (habits.isNotEmpty()) Pill("$habitsDone/${habits.size} habits", idle = Color.White, idleInk = Lt.Ink)
        }
    }
}

@Composable
private fun FitnessCard(onOpen: () -> Unit) {
    val st = app().store
    val workouts by st.workouts.collectAsStateWithLifecycle()
    val walks by st.walks.collectAsStateWithLifecycle()
    val steps by st.steps.collectAsStateWithLifecycle()
    val settings by st.settings.collectAsStateWithLifecycle()
    val stepsToday = steps.firstOrNull { it.date == today() }?.steps ?: 0
    val from = FitnessOps.weekStart(today())
    val sessions = workouts.count { it.date >= from }
    val weekWalks = walks.filter { it.date >= from }
    val km = weekWalks.sumOf { it.distanceM }
    val minutes = weekWalks.sumOf { it.minutes }

    BigCard(Lt.Fitness, onClick = onOpen) {
        CardHeader("Fitness", onOpen)
        Spacer(Modifier.height(28.dp))
        Text("This week", style = MaterialTheme.typography.bodyMedium)
        Text(if (sessions == 1) "1 gym session" else "$sessions gym sessions", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                when {
                    weekWalks.isEmpty() -> "No walks yet"
                    km > 0 -> "Walked ${formatKm(km)}"
                    else -> "Walked ${formatMinutes(minutes)}"
                },
                idle = Color.White, idleInk = Lt.Ink,
            )
            if (settings?.healthOn == true) Pill("%,d steps today".format(stepsToday), idle = Color.White, idleInk = Lt.Ink)
            if (workouts.any { it.finishedAt == null }) Pill("Session in progress", idle = Lt.Ink, idleInk = Color.White)
        }
    }
}

@Composable
private fun InvestmentsCard(onOpen: () -> Unit) {
    val st = app().store
    val investments by st.investments.collectAsStateWithLifecycle()
    val entries by st.investEntries.collectAsStateWithLifecycle()
    val sips by st.sips.collectAsStateWithLifecycle()
    val (total, hasValues) = InvestOps.portfolio(investments, entries)
    val today = today()
    val due = sips.count { it.active && it.nextDate <= today }
    val next = sips.filter { it.active && it.nextDate > today }.minOfOrNull { it.nextDate }

    BigCard(Lt.Investments, onClick = onOpen) {
        CardHeader("Investments", onOpen)
        Spacer(Modifier.height(28.dp))
        Text("Invested", style = MaterialTheme.typography.bodyMedium)
        Text(money(total.invested), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val gain = total.gain
            if (hasValues && gain != null) {
                Pill(if (gain >= 0) "Gain ${money(gain)}" else "Loss ${money(-gain)}", idle = Color.White, idleInk = Lt.Ink)
            }
            when {
                due > 0 -> Pill(if (due == 1) "1 SIP due" else "$due SIPs due", idle = Lt.Ink, idleInk = Color.White)
                next != null -> Pill("Next SIP ${formatShortDate(next)}", idle = Color.White, idleInk = Lt.Ink)
            }
        }
    }
}

@Composable
private fun ProjectsCard(onOpen: () -> Unit) {
    val st = app().store
    val projects by st.projects.collectAsStateWithLifecycle()
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val today = today()
    val active = projects.filter { !it.done }
    val ids = active.map { it.id }.toSet()
    val openTasks = tasks.count { it.projectId in ids && !it.done }
    val nearest = active.filter { it.deadline != null }.minByOrNull { it.deadline!! }

    BigCard(Lt.Projects, onClick = onOpen) {
        CardHeader("Projects", onOpen)
        Spacer(Modifier.height(28.dp))
        Text("In progress", style = MaterialTheme.typography.bodyMedium)
        Text(
            when (active.size) {
                0 -> "No projects yet"
                1 -> "1 project"
                else -> "${active.size} projects"
            },
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (active.isNotEmpty()) Pill(if (openTasks == 1) "1 open task" else "$openTasks open tasks", idle = Color.White, idleInk = Lt.Ink)
            if (nearest != null) {
                val late = nearest.deadline!! < today
                Pill(
                    "${nearest.name}: ${deadlineText(nearest.deadline, today).lowercase()}",
                    idle = if (late) Lt.Ink else Color.White, idleInk = if (late) Color.White else Lt.Ink,
                )
            }
        }
    }
}

@Composable
private fun TrackersCard(onOpen: () -> Unit) {
    val st = app().store
    val trackers by st.trackers.collectAsStateWithLifecycle()
    val entries by st.trackerEntries.collectAsStateWithLifecycle()
    val today = today()

    BigCard(Lt.Cream, onClick = onOpen) {
        CardHeader("Trackers", onOpen)
        Spacer(Modifier.height(20.dp))
        if (trackers.isEmpty()) {
            Text("Track anything of your own", style = MaterialTheme.typography.headlineMedium)
        } else {
            Text("Today", style = MaterialTheme.typography.bodyMedium)
            trackers.take(4).forEach { t ->
                Row(Modifier.fillMaxWidth()) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(TrackerOps.describe(t, entries, today, today), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (trackers.size > 4) Text("and ${trackers.size - 4} more", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
