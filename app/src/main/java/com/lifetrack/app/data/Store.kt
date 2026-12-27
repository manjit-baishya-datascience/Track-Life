package com.lifetrack.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Keeps a live, in-memory copy of every table.
 * Screens read from here, and they redraw by themselves whenever the database changes.
 */
class Store(db: AppDb, prefs: Prefs, private val scope: CoroutineScope) {
    private fun <T> Flow<List<T>>.live(): StateFlow<List<T>> =
        stateIn(scope, SharingStarted.Eagerly, emptyList())

    val accounts = db.finance().accounts().live()
    val categories = db.finance().categories().live()
    val txns = db.finance().txns().live()
    val splits = db.finance().splits().live()
    val budgets = db.finance().budgets().live()
    val goals = db.finance().goals().live()
    val deposits = db.finance().deposits().live()
    val people = db.finance().people().live()

    val areas = db.tasks().areas().live()
    val tasks = db.tasks().tasks().live()
    val subtasks = db.tasks().subtasks().live()
    val completions = db.tasks().completions().live()

    val exercises = db.fitness().exercises().live()
    val routines = db.fitness().routines().live()
    val routineExercises = db.fitness().routineExercises().live()
    val workouts = db.fitness().workouts().live()
    val workoutSets = db.fitness().workoutSets().live()
    val walks = db.fitness().walks().live()

    val investments = db.invest().investments().live()
    val investEntries = db.invest().entries().live()
    val sips = db.invest().sips().live()

    val projects = db.projects().projects().live()

    val trackers = db.extras().trackers().live()
    val trackerEntries = db.extras().trackerEntries().live()
    val links = db.extras().links().live()
    val steps = db.extras().steps().live()

    val homeCards = db.home().cards().live()

    /** null until the settings have been read from disk. */
    val settings: StateFlow<Settings?> = prefs.flow.stateIn(scope, SharingStarted.Eagerly, null)
}
