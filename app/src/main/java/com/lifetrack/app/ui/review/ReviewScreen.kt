package com.lifetrack.app.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.ReviewOps
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatKm
import com.lifetrack.app.util.formatMinutes
import com.lifetrack.app.util.formatShortDate
import com.lifetrack.app.util.today

/** A summary of one week, Sunday to Saturday, across every section. Opens on last week. */
@Composable
fun ReviewScreen(back: () -> Unit) {
    val st = app().store
    val txns by st.txns.collectAsStateWithLifecycle()
    val splits by st.splits.collectAsStateWithLifecycle()
    val categories by st.categories.collectAsStateWithLifecycle()
    val tasks by st.tasks.collectAsStateWithLifecycle()
    val completions by st.completions.collectAsStateWithLifecycle()
    val workouts by st.workouts.collectAsStateWithLifecycle()
    val walks by st.walks.collectAsStateWithLifecycle()
    val steps by st.steps.collectAsStateWithLifecycle()
    val investEntries by st.investEntries.collectAsStateWithLifecycle()
    val trackers by st.trackers.collectAsStateWithLifecycle()
    val trackerEntries by st.trackerEntries.collectAsStateWithLifecycle()

    /** How many weeks back: 0 is the week that is still running, 1 is last week. */
    var weeksBack by rememberSaveable { mutableIntStateOf(1) }
    val thisWeek = FitnessOps.weekStart(today())
    fun week(start: Long) = ReviewOps.build(start, txns, splits, categories, tasks, completions, workouts, walks, steps, investEntries, trackers, trackerEntries)
    val r = week(thisWeek - 7L * weeksBack)
    val before = week(thisWeek - 7L * (weeksBack + 1))

    Screen("Weekly review", onBack = back, bottomSpace = 40.dp) {
        item {
            BigCard(Lt.Cream) {
                Text(
                    when (weeksBack) {
                        0 -> "This week so far"
                        1 -> "Last week"
                        else -> "$weeksBack weeks ago"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(formatShortDate(r.from) + " – " + formatShortDate(r.to), style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Earlier", idle = Lt.Ink, idleInk = androidx.compose.ui.graphics.Color.White, onClick = { weeksBack++ })
                    if (weeksBack > 0) Pill("Later", idle = androidx.compose.ui.graphics.Color.White, idleInk = Lt.Ink, onClick = { weeksBack-- })
                }
            }
        }
        item {
            BigCard(Lt.Finance) {
                Text("Money", style = MaterialTheme.typography.titleMedium)
                Text("Spent " + money(r.spent), style = MaterialTheme.typography.headlineMedium)
                val diff = r.spent - before.spent
                if (before.spent > 0 && diff != 0L) {
                    Text(if (diff < 0) "${money(-diff)} less than the week before" else "${money(diff)} more than the week before", style = MaterialTheme.typography.bodyLarge)
                }
                if (r.income > 0) Text("Income " + money(r.income), style = MaterialTheme.typography.bodyLarge)
                r.topCategories.forEach { (name, amount) -> Text("$name  ${money(amount)}", style = MaterialTheme.typography.bodyLarge) }
                if (r.invested > 0) Text("Invested " + money(r.invested), style = MaterialTheme.typography.bodyLarge)
            }
        }
        item {
            BigCard(Lt.Chores) {
                Text("Chores and habits", style = MaterialTheme.typography.titleMedium)
                Text(if (r.choresDone == 1) "1 thing done" else "${r.choresDone} things done", style = MaterialTheme.typography.headlineMedium)
                if (r.habitDaysPossible > 0) {
                    Text("Habits ticked ${r.habitDays} of ${r.habitDaysPossible} times", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        item {
            BigCard(Lt.Fitness) {
                Text("Fitness", style = MaterialTheme.typography.titleMedium)
                Text(if (r.gymSessions == 1) "1 gym session" else "${r.gymSessions} gym sessions", style = MaterialTheme.typography.headlineMedium)
                Text(
                    when {
                        r.walks == 0 -> "No walks"
                        r.walkMetres > 0 -> "${r.walks} walks · ${formatKm(r.walkMetres)}"
                        else -> "${r.walks} walks · ${formatMinutes(r.walkMinutes)}"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (r.steps > 0) Text("%,d steps".format(r.steps), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (r.trackers.isNotEmpty()) {
            item {
                BigCard(Lt.Surface) {
                    Text("Trackers", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    r.trackers.forEach { (name, text) -> Text("$name  $text", style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
}
