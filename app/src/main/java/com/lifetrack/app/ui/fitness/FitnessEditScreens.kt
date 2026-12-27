package com.lifetrack.app.ui.fitness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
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
import com.lifetrack.app.data.Routine
import com.lifetrack.app.data.RoutineExercise
import com.lifetrack.app.data.Walk
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.kmInput
import com.lifetrack.app.util.parseKm
import com.lifetrack.app.util.today

/** One line of the routine form while it is being edited. */
private data class Line(val exerciseId: String, val sets: String, val reps: String)

/** Add or change a routine: a name and a list of exercises with sets and reps to aim for. */
@Composable
fun RoutineEditScreen(id: String?, back: () -> Unit) {
    val app = app()
    val st = app.store
    val routines by st.routines.collectAsStateWithLifecycle()
    val allLines by st.routineExercises.collectAsStateWithLifecycle()
    val exercises by st.exercises.collectAsStateWithLifecycle()
    val existing = routines.firstOrNull { it.id == id }
    val existingLines = allLines.filter { it.routineId == id }
    val names = exercises.associate { it.id to it.name }
    val k = existing?.id

    var name by remember(k) { mutableStateOf(existing?.name ?: "") }
    val lines = remember(k, existingLines.size) {
        mutableStateListOf<Line>().apply { existingLines.forEach { add(Line(it.exerciseId, it.sets.toString(), it.reps.toString())) } }
    }
    var picking by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    fun save() {
        val routine = (existing ?: Routine(name = name)).copy(name = name.trim(), updatedAt = now())
        val rows = lines.mapIndexed { i, l ->
            RoutineExercise(
                routineId = routine.id, exerciseId = l.exerciseId, position = i,
                sets = l.sets.toIntOrNull()?.coerceIn(1, 20) ?: 3,
                reps = l.reps.toIntOrNull()?.coerceIn(1, 999) ?: 10,
            )
        }
        app.io { app.db.fitness().saveRoutine(routine, rows) }
        back()
    }

    Screen(
        if (existing == null) "New routine" else "Edit routine",
        onBack = back,
        actions = { if (existing != null) CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Field(name, { name = it }, "Name, for example Push day") }
        item { Label("Exercises") }
        if (lines.isEmpty()) item { EmptyNote("Add the exercises in the order you do them.") }
        items(lines.size) { i ->
            val l = lines[i]
            BigCard(Lt.Surface, corner = 24.dp, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(names[l.exerciseId] ?: "Deleted exercise", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (i > 0) {
                        CircleButton(Icons.Filled.KeyboardArrowUp, "Move up", container = Lt.Surface2, size = 32.dp) {
                            lines.add(i - 1, lines.removeAt(i))
                        }
                    }
                    CircleButton(Icons.Filled.Close, "Remove", container = Lt.Surface2, size = 32.dp) { lines.removeAt(i) }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(l.sets, { lines[i] = l.copy(sets = it.filter(Char::isDigit)) }, "Sets", Modifier.weight(1f), number = true)
                    Field(l.reps, { lines[i] = l.copy(reps = it.filter(Char::isDigit)) }, "Reps", Modifier.weight(1f), number = true)
                }
            }
        }
        item { Pill("+ Exercise", idle = Lt.Surface, onClick = { picking = true }) }
        item { BigButton("Save", color = Lt.Fitness, enabled = name.isNotBlank(), onClick = ::save) }
    }

    if (picking) ExercisePicker(exercises, onDismiss = { picking = false }) { lines.add(Line(it.id, "3", "10")) }
    if (askDelete && existing != null) {
        ConfirmDialog("Delete \"${existing.name}\"?", "Sessions you already logged with it are kept.", onDismiss = { askDelete = false }) {
            app.io { app.db.fitness().save(existing.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}

/** Add or change a walk. Fill in whichever of time, distance and steps you know. */
@Composable
fun WalkEditScreen(id: String?, back: () -> Unit) {
    val app = app()
    val walks by app.store.walks.collectAsStateWithLifecycle()
    val existing = walks.firstOrNull { it.id == id }
    val k = existing?.id

    var date by remember(k) { mutableStateOf(existing?.date ?: today()) }
    var minutes by remember(k) { mutableStateOf(existing?.minutes?.takeIf { it > 0 }?.toString() ?: "") }
    var km by remember(k) { mutableStateOf(kmInput(existing?.distanceM ?: 0)) }
    var steps by remember(k) { mutableStateOf(existing?.steps?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember(k) { mutableStateOf(existing?.note ?: "") }
    var askDelete by remember { mutableStateOf(false) }

    val m = minutes.toIntOrNull()?.coerceIn(0, 100_000) ?: 0
    val d = parseKm(km) ?: 0
    val s = steps.toIntOrNull()?.coerceIn(0, 10_000_000) ?: 0

    fun save() {
        val walk = (existing ?: Walk(date = date)).copy(date = date, minutes = m, distanceM = d, steps = s, note = note.trim(), updatedAt = now())
        app.io { app.db.fitness().save(walk) }
        back()
    }

    Screen(
        if (existing == null) "New walk" else "Edit walk",
        onBack = back,
        actions = { if (existing != null) CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { DateField("Date", date) { if (it != null) date = it } }
        item { Field(minutes, { minutes = it.filter(Char::isDigit) }, "Minutes", number = true) }
        item { Field(km, { km = it }, "Distance in km", number = true) }
        item { Field(steps, { steps = it.filter(Char::isDigit) }, "Steps", number = true) }
        item { Text("Fill in what you know; the rest can stay empty.", color = Lt.Muted) }
        item { Field(note, { note = it }, "Notes (optional)", singleLine = false) }
        item { BigButton("Save", color = Lt.Fitness, enabled = m > 0 || d > 0 || s > 0, onClick = ::save) }
    }

    if (askDelete && existing != null) {
        ConfirmDialog("Delete this walk?", "It will be removed from your history.", onDismiss = { askDelete = false }) {
            app.io { app.db.fitness().save(existing.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}
