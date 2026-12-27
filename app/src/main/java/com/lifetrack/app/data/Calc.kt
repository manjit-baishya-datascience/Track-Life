package com.lifetrack.app.data

import com.lifetrack.app.util.formatKg
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/* Calculations on top of the stored data. Nothing here touches the database directly. */

/** Current balance of every account: opening balance plus everything that happened since. */
fun balances(accounts: List<Account>, txns: List<Txn>): Map<String, Long> {
    val m = accounts.associate { it.id to it.openingBalance }.toMutableMap()
    for (t in txns) {
        val sign = if (t.type.isOutflow) -1 else 1
        m[t.accountId]?.let { m[t.accountId] = it + sign * t.amount }
        if (t.type == TxnType.TRANSFER) {
            t.toAccountId?.let { to -> m[to]?.let { v -> m[to] = v + t.amount } }
        }
    }
    return m
}

/** Expense total per category between two dates (both included). */
fun spentByCategory(txns: List<Txn>, splits: List<TxnSplit>, from: Long, to: Long): Map<String, Long> {
    val ids = txns.filter { it.type == TxnType.EXPENSE && it.date in from..to }.map { it.id }.toSet()
    val m = mutableMapOf<String, Long>()
    for (s in splits) if (s.txnId in ids) m[s.categoryId] = (m[s.categoryId] ?: 0L) + s.amount
    return m
}

fun totalOf(txns: List<Txn>, type: TxnType, from: Long, to: Long): Long =
    txns.filter { it.type == type && it.date in from..to }.sumOf { it.amount }

/** Per person: positive = they owe you, negative = you owe them. */
fun personBalances(txns: List<Txn>): Map<String, Long> {
    val m = mutableMapOf<String, Long>()
    for (t in txns) {
        val p = t.personId ?: continue
        val delta = when (t.type) {
            TxnType.LENT, TxnType.PAID_BACK -> t.amount
            TxnType.BORROWED, TxnType.RECEIVED_BACK -> -t.amount
            else -> 0
        }
        m[p] = (m[p] ?: 0L) + delta
    }
    return m
}

/** "Food › Eating out" style name. */
fun categoryLabel(c: Category, all: List<Category>): String {
    val parent = c.parentId?.let { pid -> all.firstOrNull { it.id == pid } }
    return if (parent != null) "${parent.name} › ${c.name}" else c.name
}

object TaskOps {
    fun addInterval(day: Long, every: Int, unit: RepeatUnit): Long {
        val d = LocalDate.ofEpochDay(day)
        val n = every.coerceAtLeast(1).toLong()
        return when (unit) {
            RepeatUnit.DAY -> d.plusDays(n)
            RepeatUnit.WEEK -> d.plusWeeks(n)
            RepeatUnit.MONTH -> d.plusMonths(n)
        }.toEpochDay()
    }

    /** Ticks a task off, records it in history and moves a repeating task to its next date. */
    suspend fun complete(db: AppDb, task: Task, today: Long) {
        val dao = db.tasks()
        dao.save(TaskCompletion(taskId = task.id, doneDate = today))
        if (task.kind == TaskKind.HABIT) return
        when (task.repeatType) {
            RepeatType.NONE -> dao.save(task.copy(done = true, updatedAt = now()))
            RepeatType.FIXED -> {
                var next = task.dueDate ?: today
                do next = addInterval(next, task.repeatEvery, task.repeatUnit) while (next <= today)
                dao.save(task.copy(dueDate = next, updatedAt = now()))
                dao.resetSubtasks(task.id)
            }
            RepeatType.AFTER_DONE -> {
                dao.save(task.copy(dueDate = addInterval(today, task.repeatEvery, task.repeatUnit), updatedAt = now()))
                dao.resetSubtasks(task.id)
            }
        }
    }

    /** Number of days in a row a habit was done, counting back from today (or yesterday). */
    fun streak(taskId: String, completions: List<TaskCompletion>, today: Long): Int {
        val days = completions.filter { it.taskId == taskId }.map { it.doneDate }.toSet()
        var day = if (today in days) today else today - 1
        var n = 0
        while (day in days) { n++; day-- }
        return n
    }
}

object FitnessOps {
    /** The Sunday on or before [day]: weeks run Sunday to Saturday. */
    fun weekStart(day: Long): Long =
        LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toEpochDay()

    /** The ticked sets of [exerciseId] from the most recent session that has any, leaving out one session. */
    fun lastSets(exerciseId: String, excludeWorkoutId: String?, workouts: List<Workout>, sets: List<WorkoutSet>): List<WorkoutSet> {
        val byWorkout = sets.filter { it.exerciseId == exerciseId && it.done }.groupBy { it.workoutId }
        val last = workouts
            .filter { it.id != excludeWorkoutId && it.id in byWorkout }
            .maxWithOrNull(compareBy<Workout> { it.date }.thenBy { it.startedAt })
            ?: return emptyList()
        return byWorkout.getValue(last.id).sortedWith(compareBy<WorkoutSet> { it.exIndex }.thenBy { it.setNo })
    }

    /** "40 kg × 10, 10, 8 · 45 kg × 6", or "12, 10 reps" for body-weight sets. */
    fun summary(sets: List<WorkoutSet>): String {
        val groups = mutableListOf<Pair<Int, MutableList<Int>>>()
        for (s in sets) {
            if (groups.lastOrNull()?.first == s.weightG) groups.last().second.add(s.reps)
            else groups.add(s.weightG to mutableListOf(s.reps))
        }
        return groups.joinToString(" · ") { (weight, reps) ->
            if (weight == 0) reps.joinToString(", ") + " reps" else formatKg(weight) + " × " + reps.joinToString(", ")
        }
    }

    /**
     * Prepares the sets of one exercise for a session. Weights are copied from last time,
     * so you only change what is different today.
     * With count = null the sets are the same as last time (or one empty set the first time).
     */
    fun prepareSets(
        workoutId: String, exerciseId: String, exIndex: Int, count: Int?, reps: Int,
        workouts: List<Workout>, sets: List<WorkoutSet>,
    ): List<WorkoutSet> {
        val last = lastSets(exerciseId, workoutId, workouts, sets)
        val n = (count ?: last.size).coerceAtLeast(1)
        return List(n) { i ->
            val before = last.getOrNull(i) ?: last.lastOrNull()
            WorkoutSet(
                workoutId = workoutId, exerciseId = exerciseId, exIndex = exIndex, setNo = i,
                weightG = before?.weightG ?: 0,
                reps = if (count == null) before?.reps ?: reps else reps,
            )
        }
    }
}
