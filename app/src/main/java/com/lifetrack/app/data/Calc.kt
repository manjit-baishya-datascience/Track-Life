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

/** The numbers shown for one investment, or for all of them added up. */
data class InvestTotals(
    /** Money put in. */
    val bought: Long = 0,
    /** Money taken out. */
    val sold: Long = 0,
    val dividends: Long = 0,
    /** What it is worth now; null when no value has been entered. */
    val value: Long? = null,
) {
    /** Money still inside: put in minus taken out, never below zero. */
    val invested: Long get() = (bought - sold).coerceAtLeast(0)

    /** Profit or loss so far, counting withdrawals and dividends. null without a current value. */
    val gain: Long? get() = value?.let { it + sold + dividends - bought }

    /** Gain as a percentage of the money put in, for example 12.5. A simple return, not yearly. */
    val returnPercent: Double? get() = gain?.takeIf { bought > 0 }?.let { it * 100.0 / bought }
}

object InvestOps {
    fun totals(investment: Investment, entries: List<InvestEntry>): InvestTotals {
        val mine = entries.filter { it.investmentId == investment.id }
        fun sum(type: InvestEntryType) = mine.filter { it.type == type }.sumOf { it.amount }
        return InvestTotals(sum(InvestEntryType.BUY), sum(InvestEntryType.SELL), sum(InvestEntryType.DIVIDEND), investment.currentValue)
    }

    /**
     * Everything added up. An investment without a typed value counts at the money still inside it,
     * so the total is not understated. hasValues says whether any real value went into it.
     */
    fun portfolio(investments: List<Investment>, entries: List<InvestEntry>): Pair<InvestTotals, Boolean> {
        val all = investments.map { totals(it, entries) }
        val total = InvestTotals(
            bought = all.sumOf { it.bought }, sold = all.sumOf { it.sold }, dividends = all.sumOf { it.dividends },
            value = all.sumOf { it.value ?: it.invested },
        )
        return total to all.any { it.value != null }
    }

    /** The first SIP date on or after [from]. Day 31 falls on the last day of shorter months. */
    fun sipDateOnOrAfter(from: Long, dayOfMonth: Int): Long {
        val d = LocalDate.ofEpochDay(from)
        fun inMonth(m: LocalDate) = m.withDayOfMonth(dayOfMonth.coerceIn(1, m.lengthOfMonth()))
        val thisMonth = inMonth(d)
        return (if (thisMonth >= d) thisMonth else inMonth(d.withDayOfMonth(1).plusMonths(1))).toEpochDay()
    }

    /** The SIP date in the month after [date]. */
    fun nextSipDate(date: Long, dayOfMonth: Int): Long {
        val next = LocalDate.ofEpochDay(date).withDayOfMonth(1).plusMonths(1)
        return next.withDayOfMonth(dayOfMonth.coerceIn(1, next.lengthOfMonth())).toEpochDay()
    }
}

/** "12.5%" or "-3.2%" */
fun formatPercent(value: Double): String = "%.1f%%".format(java.util.Locale.US, value)
