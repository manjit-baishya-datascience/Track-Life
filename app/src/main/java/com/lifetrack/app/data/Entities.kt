package com.lifetrack.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/*
 * Every table has: a unique id, created/updated times and a "deleted" marker.
 * Rows are never really removed (except child rows like splits), they are marked deleted.
 * That makes it possible to add sync between devices later.
 *
 * Money is stored in paise (1 rupee = 100 paise) as whole numbers, so there are no rounding errors.
 * Dates are stored as "epoch days" (days since 1 Jan 1970).
 */

fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

// ---------- Finance ----------

enum class AccountType(val label: String) {
    CASH("Cash"), BANK("Bank"), CARD("Credit card"), WALLET("Wallet"), LOAN("Loan")
}

enum class TxnType(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), TRANSFER("Transfer"),
    LENT("Lent"), BORROWED("Borrowed"), RECEIVED_BACK("Got back"), PAID_BACK("Paid back");

    /** true when money leaves the main account */
    val isOutflow get() = this == EXPENSE || this == TRANSFER || this == LENT || this == PAID_BACK
    val needsPerson get() = this == LENT || this == BORROWED || this == RECEIVED_BACK || this == PAID_BACK
    val needsCategory get() = this == EXPENSE || this == INCOME
}

enum class CategoryKind { EXPENSE, INCOME }

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val type: AccountType,
    /** Balance on the day the account was added. Negative for cards and loans (money owed). */
    val openingBalance: Long = 0,
    val creditLimit: Long? = null,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val loanPrincipal: Long? = null,
    val interestRate: Double? = null,
    val emiAmount: Long? = null,
    val emiDay: Int? = null,
    val loanEndDate: Long? = null,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val kind: CategoryKind,
    val parentId: String? = null,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "transactions", indices = [Index("date")])
data class Txn(
    @PrimaryKey val id: String = newId(),
    val date: Long,
    val type: TxnType,
    val amount: Long,
    val accountId: String,
    /** Only for transfers: the account that receives the money. */
    val toAccountId: String? = null,
    /** Only for lent / borrowed entries. */
    val personId: String? = null,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** One transaction can be split over several categories. A normal transaction has exactly one split. */
@Entity(tableName = "transaction_splits", indices = [Index("txnId")])
data class TxnSplit(
    @PrimaryKey val id: String = newId(),
    val txnId: String,
    val categoryId: String,
    val amount: Long,
)

/** categoryId = null means the overall monthly budget. */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val id: String = newId(),
    val categoryId: String?,
    val monthlyLimit: Long,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "savings_goals")
data class SavingsGoal(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val target: Long,
    val targetDate: Long? = null,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "goal_deposits", indices = [Index("goalId")])
data class GoalDeposit(
    @PrimaryKey val id: String = newId(),
    val goalId: String,
    val date: Long,
    val amount: Long,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "people")
data class Person(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Chores, tasks and habits ----------

enum class TaskKind(val label: String) { CHORE("Chore"), TASK("Task"), HABIT("Habit") }

enum class RepeatType(val label: String) {
    NONE("No repeat"), FIXED("On a schedule"), AFTER_DONE("After it's done")
}

enum class RepeatUnit(val label: String, val one: String) {
    DAY("days", "day"), WEEK("weeks", "week"), MONTH("months", "month");

    /** "week" for 1, "3 weeks" for 3 */
    fun count(n: Int): String = if (n == 1) one else "$n $label"
}

@Entity(tableName = "areas")
data class Area(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey val id: String = newId(),
    val title: String,
    val kind: TaskKind,
    val areaId: String? = null,
    /** Used from stage 3, when Projects arrive. */
    val projectId: String? = null,
    /** 0 = low, 1 = medium, 2 = high */
    val priority: Int = 1,
    val notes: String = "",
    val dueDate: Long? = null,
    /** Minutes after midnight, for the reminder. */
    val dueTime: Int? = null,
    val repeatType: RepeatType = RepeatType.NONE,
    val repeatEvery: Int = 1,
    val repeatUnit: RepeatUnit = RepeatUnit.WEEK,
    val reminder: Boolean = false,
    /** Only for tasks that do not repeat. */
    val done: Boolean = false,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "subtasks", indices = [Index("taskId")])
data class Subtask(
    @PrimaryKey val id: String = newId(),
    val taskId: String,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
)

/** One row each time a chore, task or habit is ticked off. Drives history and streaks. */
@Entity(tableName = "task_completions", indices = [Index("taskId")])
data class TaskCompletion(
    @PrimaryKey val id: String = newId(),
    val taskId: String,
    val doneAt: Long = now(),
    val doneDate: Long,
    val deleted: Boolean = false,
)

// ---------- App ----------

/** Order and visibility of the big cards on the home screen. id is the section key. */
@Entity(tableName = "home_cards")
data class HomeCard(
    @PrimaryKey val id: String,
    val position: Int,
    val visible: Boolean = true,
)
