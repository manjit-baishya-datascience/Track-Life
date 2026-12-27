package com.lifetrack.app.ui.fitness

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import com.lifetrack.app.health.Health
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.Exercise
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.Walk
import com.lifetrack.app.data.Workout
import com.lifetrack.app.data.WorkoutSet
import com.lifetrack.app.data.muscleGroups
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Choices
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
import com.lifetrack.app.util.formatKm
import com.lifetrack.app.util.formatMinutes
import com.lifetrack.app.util.today

private val tabs = listOf("This week", "Routines", "Exercises", "History")

/** "1 set", "3 sets" */
internal fun count(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

/** What a walk row says: "30 min · 2.5 km · 4,000 steps", leaving out what was not filled in. */
internal fun walkDetails(w: Walk): String = listOfNotNull(
    if (w.minutes > 0) formatMinutes(w.minutes) else null,
    if (w.distanceM > 0) formatKm(w.distanceM) else null,
    if (w.steps > 0) "%,d steps".format(w.steps) else null,
).joinToString(" · ")

/** Fitness tab: this week at a glance, routines, the exercise list and the history. */
@Composable
fun FitnessScreen(nav: NavController) {
    val app = app()
    val st = app.store
    val exercises by st.exercises.collectAsStateWithLifecycle()
    val routines by st.routines.collectAsStateWithLifecycle()
    val routineLines by st.routineExercises.collectAsStateWithLifecycle()
    val workouts by st.workouts.collectAsStateWithLifecycle()
    val sets by st.workoutSets.collectAsStateWithLifecycle()
    val walks by st.walks.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(tabs[0]) }
    var editing by remember { mutableStateOf<Exercise?>(null) }
    var adding by remember { mutableStateOf(false) }

    val names = exercises.associate { it.id to it.name }
    val setsByWorkout = sets.groupBy { it.workoutId }

    fun openWorkout(w: Workout) = nav.navigate(Routes.workout(w.id))
    fun start(routineId: String?) {
        val routine = routines.firstOrNull { it.id == routineId }
        nav.navigate(Routes.workout(startWorkout(app, routine)))
    }

    /** Rows for sessions and walks mixed together, newest first. */
    fun LazyListScope.history(limit: Int) {
        val rows = (workouts.map { it.date to it as Any } + walks.map { it.date to it as Any })
            .sortedByDescending { it.first }.take(limit)
        items(rows.size, key = { (rows[it].second as? Workout)?.id ?: (rows[it].second as Walk).id }) { i ->
            when (val row = rows[i].second) {
                is Workout -> WorkoutRow(row, setsByWorkout[row.id].orEmpty()) { openWorkout(row) }
                is Walk -> RowCard(walkDetails(row), subtitle = formatDate(row.date), onClick = { nav.navigate(Routes.walk(row.id)) }) {
                    Pill("Walk", idle = Lt.Surface2)
                }
            }
        }
    }

    Screen("Fitness") {
        item { Choices(tabs, tab, { it }, color = Lt.Fitness) { tab = it } }

        when (tab) {
            "This week" -> {
                val from = FitnessOps.weekStart(today())
                val weekWorkouts = workouts.filter { it.date >= from }
                val weekWalks = walks.filter { it.date >= from }
                val km = weekWalks.sumOf { it.distanceM }
                val minutes = weekWalks.sumOf { it.minutes }
                item {
                    BigCard(Lt.Fitness) {
                        Text("This week", style = MaterialTheme.typography.bodyMedium)
                        Text(count(weekWorkouts.size, "gym session"), style = MaterialTheme.typography.headlineLarge)
                        Text(
                            when {
                                weekWalks.isEmpty() -> "No walks yet"
                                km > 0 -> count(weekWalks.size, "walk") + " · " + formatKm(km)
                                else -> count(weekWalks.size, "walk") + " · " + formatMinutes(minutes)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("+ Gym session", idle = Lt.Ink, idleInk = Color.White, onClick = { nav.navigate(Routes.START_WORKOUT) })
                            Pill("+ Walk", idle = Color.White, idleInk = Lt.Ink, onClick = { nav.navigate(Routes.walk()) })
                        }
                    }
                }
                item { StepsRow() }
                val open = workouts.filter { it.finishedAt == null }
                items(open.size, key = { "open" + open[it].id }) { i ->
                    val w = open[i]
                    BigCard(Lt.Cream, corner = 24.dp, padding = 16.dp, onClick = { openWorkout(w) }) {
                        Text("In progress · " + formatDate(w.date), style = MaterialTheme.typography.bodyMedium)
                        Text(w.name, style = MaterialTheme.typography.titleLarge)
                        Text("Tap to continue", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (routines.isNotEmpty()) {
                    item { Label("Start a routine") }
                    items(routines.size, key = { "r" + routines[it].id }) { i ->
                        val r = routines[i]
                        val lines = routineLines.filter { it.routineId == r.id }
                        RowCard(r.name, subtitle = count(lines.size, "exercise"), onClick = { start(r.id) }) {
                            Pill("Start", idle = Lt.Fitness, idleInk = Lt.Ink, onClick = { start(r.id) })
                        }
                    }
                }
                item { Label("Recent") }
                if (workouts.isEmpty() && walks.isEmpty()) {
                    item { EmptyNote("Nothing logged yet. Start a gym session or add a walk.") }
                }
                history(5)
            }

            "Routines" -> {
                item { Pill("+ Routine", idle = Lt.Surface, onClick = { nav.navigate(Routes.routine()) }) }
                if (routines.isEmpty()) {
                    item { EmptyNote("A routine is a saved list of exercises, for example \"Push day\". Start a session from it and the sets are ready to fill in.") }
                }
                items(routines.size, key = { routines[it].id }) { i ->
                    val r = routines[i]
                    val lines = routineLines.filter { it.routineId == r.id }
                    RowCard(
                        r.name,
                        subtitle = lines.joinToString(", ") { names[it.exerciseId] ?: "Deleted exercise" }.ifEmpty { "No exercises yet" },
                        onClick = { nav.navigate(Routes.routine(r.id)) },
                    ) {
                        Pill("Start", idle = Lt.Fitness, idleInk = Lt.Ink, onClick = { start(r.id) })
                    }
                }
            }

            "Exercises" -> {
                item { Pill("+ Exercise", idle = Lt.Surface, onClick = { adding = true }) }
                muscleGroups.forEach { group ->
                    val list = exercises.filter { it.muscle == group || (group == "Other" && it.muscle !in muscleGroups) }
                    if (list.isNotEmpty()) {
                        item(key = "g$group") { Label(group) }
                        items(list.size, key = { list[it].id }) { i ->
                            val e = list[i]
                            val last = FitnessOps.lastSets(e.id, null, workouts, sets)
                            RowCard(
                                e.name,
                                subtitle = if (last.isEmpty()) "Not done yet" else "Last: " + FitnessOps.summary(last),
                                onClick = { editing = e },
                            )
                        }
                    }
                }
            }

            else -> {
                if (workouts.isEmpty() && walks.isEmpty()) item { EmptyNote("Nothing logged yet.") }
                history(300)
            }
        }
    }

    if (adding || editing != null) {
        val e = editing
        ExerciseDialog(
            e,
            onDismiss = { adding = false; editing = null },
            onSave = { name, muscle ->
                val item = e?.copy(name = name, muscle = muscle, updatedAt = now()) ?: Exercise(name = name, muscle = muscle)
                app.io { app.db.fitness().save(item) }
            },
            onDelete = if (e == null) null else {
                { app.io { app.db.fitness().save(e.copy(deleted = true, updatedAt = now())) } }
            },
        )
    }
}

/** One gym session in a list. */
@Composable
internal fun WorkoutRow(w: Workout, sets: List<WorkoutSet>, onClick: () -> Unit) {
    val done = sets.filter { it.done }
    val details = if (w.finishedAt == null) "in progress"
    else count(done.map { it.exIndex }.distinct().size, "exercise") + " · " + count(done.size, "set")
    RowCard(w.name, subtitle = formatDate(w.date) + " · " + details, onClick = onClick) {
        Pill("Gym", idle = Lt.Fitness, idleInk = Lt.Ink)
    }
}

/** Pop-up to add or change an exercise. */
@Composable
private fun ExerciseDialog(e: Exercise?, onDismiss: () -> Unit, onSave: (String, String) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(e?.name ?: "") }
    var muscle by remember { mutableStateOf(e?.muscle?.takeIf { it in muscleGroups } ?: "Other") }
    FormDialog(
        if (e == null) "New exercise" else "Edit exercise",
        onDismiss = onDismiss,
        saveEnabled = name.isNotBlank(),
        onSave = { onSave(name.trim(), muscle) },
        onDelete = onDelete,
    ) {
        Field(name, { name = it }, "Name")
        Choices(muscleGroups, muscle, { it }, color = Lt.Fitness) { muscle = it }
    }
}

/**
 * Steps from Health Connect: a button to connect while it is off, today's and this week's
 * steps once it is on.
 */
@Composable
private fun StepsRow() {
    val app = app()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val steps by app.store.steps.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    val on = settings?.healthOn == true

    fun sync() = scope.launch {
        message = Health.sync(app).fold({ null }, { it.message ?: "Could not read steps" })
    }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(Health.permissions)) {
            app.io { app.prefs.update { it.copy(healthOn = true) } }
            sync()
        } else {
            message = "Permission to read steps was not given"
        }
    }
    // Fetch fresh numbers each time the Fitness tab is opened.
    LaunchedEffect(on) { if (on) sync() }

    when {
        !Health.available(context) -> RowCard("Steps", subtitle = "Needs the Health Connect app, which is not on this phone (or needs an update)")
        !on -> RowCard("Steps", subtitle = message ?: "Read your daily steps from Health Connect") {
            Pill("Connect", idle = Lt.Fitness, idleInk = Lt.Ink, onClick = { ask.launch(Health.permissions) })
        }
        else -> {
            val today = today()
            val from = FitnessOps.weekStart(today)
            val todaySteps = steps.firstOrNull { it.date == today }?.steps ?: 0
            val week = steps.filter { it.date >= from }.sumOf { it.steps }
            RowCard("%,d steps today".format(todaySteps), subtitle = message ?: "%,d this week · from Health Connect".format(week)) {
                Pill("Refresh", onClick = { sync() })
            }
        }
    }
}

/** Shown when Health Connect asks why the app wants to read steps. */
@Composable
fun HealthInfoScreen(back: () -> Unit) {
    Screen("Steps and your privacy", onBack = back, bottomSpace = 40.dp) {
        item {
            BigCard(Lt.Fitness) {
                Text("What Life Track does with Health Connect", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                Text("It reads your daily step count, and nothing else, to show it in the Fitness tab, on the Home card and in the weekly review.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Text("It never writes to Health Connect. The steps stay on this phone: Life Track has no internet access.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Text("You can stop it at any time under More, Settings, or in the Health Connect app.", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
