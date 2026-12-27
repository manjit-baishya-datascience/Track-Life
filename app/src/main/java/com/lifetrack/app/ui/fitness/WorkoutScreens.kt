package com.lifetrack.app.ui.fitness

import com.lifetrack.app.data.LinkType
import com.lifetrack.app.ui.links.LinksBlock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.App
import com.lifetrack.app.data.Exercise
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.Routine
import com.lifetrack.app.data.Workout
import com.lifetrack.app.data.WorkoutSet
import com.lifetrack.app.data.muscleGroups
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.kgInput
import com.lifetrack.app.util.parseKg
import com.lifetrack.app.util.today

/**
 * Creates a new session and returns its id. With a routine, the sets are prepared from it
 * and the weights are copied from the last time each exercise was done.
 */
internal fun startWorkout(app: App, routine: Routine?): String {
    val st = app.store
    val workout = Workout(date = today(), name = routine?.name ?: "Gym session", routineId = routine?.id)
    val known = st.exercises.value.map { it.id }.toSet()
    val lines = st.routineExercises.value.filter { it.routineId == routine?.id && it.exerciseId in known }
    val sets = lines.flatMapIndexed { i, line ->
        FitnessOps.prepareSets(workout.id, line.exerciseId, i, line.sets, line.reps, st.workouts.value, st.workoutSets.value)
    }
    app.io { app.db.fitness().startWorkout(workout, sets) }
    return workout.id
}

/** Choose how to start: an empty session or one of the routines. */
@Composable
fun StartWorkoutScreen(nav: NavController) {
    val app = app()
    val routines by app.store.routines.collectAsStateWithLifecycle()
    val lines by app.store.routineExercises.collectAsStateWithLifecycle()

    fun start(routine: Routine?) {
        val id = startWorkout(app, routine)
        nav.navigate(Routes.workout(id)) { popUpTo(Routes.START_WORKOUT) { inclusive = true } }
    }

    Screen("Start a session", onBack = { nav.popBackStack() }, bottomSpace = 40.dp) {
        item { RowCard("Empty session", subtitle = "Add exercises as you go", onClick = { start(null) }) }
        item { Label("Routines") }
        if (routines.isEmpty()) item { EmptyNote("No routines yet. Make one under Fitness, Routines.") }
        items(routines.size, key = { routines[it].id }) { i ->
            val r = routines[i]
            RowCard(r.name, subtitle = count(lines.count { it.routineId == r.id }, "exercise"), onClick = { start(r) })
        }
    }
}

/** The screen you use in the gym: every exercise with its sets, a tick for each set you finish. */
@Composable
fun WorkoutScreen(id: String, nav: NavController) {
    val app = app()
    val st = app.store
    val dao = app.db.fitness()
    val workouts by st.workouts.collectAsStateWithLifecycle()
    val allSets by st.workoutSets.collectAsStateWithLifecycle()
    val exercises by st.exercises.collectAsStateWithLifecycle()
    val back: () -> Unit = { nav.popBackStack() }

    val w = workouts.firstOrNull { it.id == id }
    if (w == null) {
        Screen("Gym session", onBack = back) {}
        return
    }
    val mine = allSets.filter { it.workoutId == id }
    val groups = mine.groupBy { it.exIndex }.toSortedMap().values.toList()
    val names = exercises.associate { it.id to it.name }

    var name by remember(id) { mutableStateOf(w.name) }
    var note by remember(id) { mutableStateOf(w.note) }
    var picking by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var askFinish by remember { mutableStateOf(false) }

    fun change(f: (Workout) -> Workout) = app.io { dao.save(f(w).copy(updatedAt = now())) }
    fun finish() {
        if (mine.none { it.done }) app.io { dao.save(w.copy(deleted = true, updatedAt = now())) }
        else app.io { dao.finishWorkout(w.copy(finishedAt = w.finishedAt ?: now(), updatedAt = now())) }
        back()
    }

    Screen(
        if (w.finishedAt == null) "Gym session" else "Session",
        onBack = back,
        actions = { CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Field(name, { name = it; change { w -> w.copy(name = it.trim().ifEmpty { "Gym session" }) } }, "Name") }
        item { DateField("Date", w.date) { day -> if (day != null) change { it.copy(date = day) } } }

        if (groups.isEmpty()) item { EmptyNote("No exercises yet. Add the first one below.") }
        items(groups.size, key = { groups[it].first().exIndex }) { i ->
            val list = groups[i]
            val first = list.first()
            val last = FitnessOps.lastSets(first.exerciseId, id, workouts, allSets)
            BigCard(Lt.Surface, corner = 24.dp, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(names[first.exerciseId] ?: "Deleted exercise", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (last.isEmpty()) "First time" else "Last time: " + FitnessOps.summary(last),
                            style = MaterialTheme.typography.bodyMedium, color = Lt.Muted,
                        )
                    }
                    CircleButton(Icons.Filled.Close, "Remove exercise", container = Lt.Surface2, size = 32.dp) {
                        app.io { dao.deleteExerciseSets(id, first.exIndex) }
                    }
                }
                list.forEachIndexed { n, set ->
                    Spacer(Modifier.height(8.dp))
                    SetRow(
                        n + 1, set,
                        onSave = { new ->
                            // A new weight also fills the sets below that still had the old one, so it is typed once.
                            val follow = if (new.weightG == set.weightG) emptyList() else list.drop(n + 1)
                                .filter { !it.done && it.weightG == set.weightG }
                                .map { it.copy(weightG = new.weightG) }
                            app.io { dao.saveSets(listOf(new) + follow) }
                        },
                        onRemove = { app.io { dao.deleteSet(set.id) } },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Pill("+ Set", onClick = {
                    val prev = list.last()
                    app.io { dao.save(WorkoutSet(workoutId = id, exerciseId = prev.exerciseId, exIndex = prev.exIndex, setNo = prev.setNo + 1, weightG = prev.weightG, reps = prev.reps)) }
                })
            }
        }
        item { Pill("+ Exercise", idle = Lt.Surface, onClick = { picking = true }) }
        item { Field(note, { note = it; change { w -> w.copy(note = it.trim()) } }, "Notes (optional)", singleLine = false) }
        item { LinksBlock(LinkType.WORKOUT, id, nav) }
        item {
            BigButton(if (w.finishedAt == null) "Finish session" else "Done", color = Lt.Fitness) {
                if (mine.any { !it.done }) askFinish = true else finish()
            }
        }
    }

    if (picking) {
        ExercisePicker(exercises, onDismiss = { picking = false }) { e ->
            val exIndex = (mine.maxOfOrNull { it.exIndex } ?: -1) + 1
            app.io { dao.saveSets(FitnessOps.prepareSets(id, e.id, exIndex, null, 10, workouts, allSets)) }
        }
    }
    if (askFinish) {
        val unticked = mine.count { !it.done }
        val nothing = mine.none { it.done }
        ConfirmDialog(
            if (nothing) "Discard this session?" else "Finish session?",
            if (nothing) "No set is ticked, so there is nothing to keep."
            else "${count(unticked, "set")} not ticked will be left out. Tick the round button next to each set you did.",
            confirm = if (nothing) "Discard" else "Finish",
            onDismiss = { askFinish = false },
        ) { finish() }
    }
    if (askDelete) {
        ConfirmDialog("Delete this session?", "It will be removed from your history.", onDismiss = { askDelete = false }) {
            app.io { dao.save(w.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}

/** One set: weight, reps, a tick when it is done and a small button to remove it. */
@Composable
private fun SetRow(number: Int, set: WorkoutSet, onSave: (WorkoutSet) -> Unit, onRemove: () -> Unit) {
    var kg by remember(set.id) { mutableStateOf(kgInput(set.weightG)) }
    var reps by remember(set.id) { mutableStateOf(if (set.reps == 0) "" else set.reps.toString()) }
    var typing by remember { mutableStateOf(false) }
    // Shows a weight that was filled in from the set above, without disturbing a box you are typing in.
    LaunchedEffect(set.weightG, typing) {
        if (!typing && (parseKg(kg) ?: 0) != set.weightG) kg = kgInput(set.weightG)
    }
    fun current() = set.copy(weightG = parseKg(kg) ?: 0, reps = reps.trim().toIntOrNull()?.coerceIn(0, 9999) ?: 0)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$number", color = Lt.Muted, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(20.dp))
        Field(kg, { kg = it; onSave(current()) }, "kg", Modifier.weight(1f).onFocusChanged { typing = it.isFocused }, number = true)
        Field(reps, { reps = it.filter(Char::isDigit); onSave(current()) }, "reps", Modifier.weight(1f), number = true)
        CircleButton(
            Icons.Filled.Check, if (set.done) "Mark not done" else "Mark done",
            container = if (set.done) Lt.Fitness else Lt.Surface2,
            tint = if (set.done) Lt.Ink else Lt.Muted,
        ) { onSave(current().copy(done = !set.done)) }
        CircleButton(Icons.Filled.Close, "Remove set", container = Lt.Surface2, tint = Lt.Muted, size = 32.dp, onClick = onRemove)
    }
}

/** Pop-up list of exercises with a search box. A name that is not in the list can be added on the spot. */
@Composable
internal fun ExercisePicker(exercises: List<Exercise>, onDismiss: () -> Unit, onPick: (Exercise) -> Unit) {
    val app = app()
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val shown = exercises
        .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
        .sortedWith(compareBy<Exercise> { muscleGroups.indexOf(it.muscle).let { i -> if (i < 0) 99 else i } }.thenBy { it.name })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(query, { query = it }, "Search or type a new name")
                LazyColumn(Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (q.isNotEmpty() && exercises.none { it.name.equals(q, ignoreCase = true) }) {
                        item {
                            Pill("+ Add \"$q\"", idle = Lt.Fitness, idleInk = Lt.Ink, onClick = {
                                val e = Exercise(name = q)
                                app.io { app.db.fitness().save(e) }
                                onPick(e); onDismiss()
                            })
                        }
                    }
                    items(shown.size, key = { shown[it].id }) { i ->
                        val e = shown[i]
                        RowCard(e.name, subtitle = e.muscle, onClick = { onPick(e); onDismiss() })
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
