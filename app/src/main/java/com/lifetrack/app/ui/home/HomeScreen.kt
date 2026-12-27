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
import com.lifetrack.app.data.Sections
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
                    Sections.INVESTMENTS -> SoonCard("Investments", "Mutual funds and SIPs", "Stage 3", Lt.Investments) { nav.navigate(Routes.soon("Investments")) }
                    Sections.PROJECTS -> SoonCard("Projects", "Tasks, notes and deadlines", "Stage 3", Lt.Projects) { nav.navigate(Routes.soon("Projects")) }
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
            if (workouts.any { it.finishedAt == null }) Pill("Session in progress", idle = Lt.Ink, idleInk = Color.White)
        }
    }
}

/** Card for a section that is not built yet. */
@Composable
private fun SoonCard(title: String, text: String, stage: String, color: Color, onOpen: () -> Unit) {
    BigCard(color, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            Pill(stage, idle = Lt.Ink, idleInk = Color.White)
        }
    }
}
