package com.lifetrack.app.data

import java.time.LocalDate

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
