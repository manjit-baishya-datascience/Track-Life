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

// ---------- Fitness ----------

/** Groups used to sort the exercise list. */
val muscleGroups = listOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Other")

@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val muscle: String = "Other",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** A saved plan for a gym session, for example "Push day". */
@Entity(tableName = "routines")
data class Routine(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** One line of a routine: which exercise, how many sets and the reps to aim for. */
@Entity(tableName = "routine_exercises", indices = [Index("routineId")])
data class RoutineExercise(
    @PrimaryKey val id: String = newId(),
    val routineId: String,
    val exerciseId: String,
    val position: Int,
    val sets: Int = 3,
    val reps: Int = 10,
)

/** One gym session. finishedAt stays empty while the session is still going. */
@Entity(tableName = "workouts", indices = [Index("date")])
data class Workout(
    @PrimaryKey val id: String = newId(),
    val date: Long,
    val name: String,
    val routineId: String? = null,
    val startedAt: Long = now(),
    val finishedAt: Long? = null,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/**
 * One set inside a session. Weight is stored in grams (42.5 kg = 42500), 0 means body weight.
 * exIndex is the position of the exercise in the session, setNo the position of the set.
 */
@Entity(tableName = "workout_sets", indices = [Index("workoutId")])
data class WorkoutSet(
    @PrimaryKey val id: String = newId(),
    val workoutId: String,
    val exerciseId: String,
    val exIndex: Int,
    val setNo: Int,
    val weightG: Int = 0,
    val reps: Int = 0,
    val done: Boolean = false,
)

/** One walk. Distance is stored in metres. Fill in whichever numbers you know. */
@Entity(tableName = "walks", indices = [Index("date")])
data class Walk(
    @PrimaryKey val id: String = newId(),
    val date: Long,
    val minutes: Int = 0,
    val distanceM: Int = 0,
    val steps: Int = 0,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Investments ----------

enum class InvestKind(val label: String) {
    MUTUAL_FUND("Mutual fund"), STOCK("Stock"), FIXED_DEPOSIT("Fixed deposit"), GOLD("Gold"), OTHER("Other")
}

enum class InvestEntryType(val label: String) {
    BUY("Invested"), SELL("Withdrawn"), DIVIDEND("Dividend")
}

/** One fund, deposit or other holding. */
@Entity(tableName = "investments")
data class Investment(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val kind: InvestKind = InvestKind.MUTUAL_FUND,
    /** What it is worth now, typed in by hand. Empty until you enter it. */
    val currentValue: Long? = null,
    /** The day the value above was entered. */
    val valueDate: Long? = null,
    val maturityDate: Long? = null,
    val maturityReminder: Boolean = false,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** Money put in, taken out, or a dividend received. */
@Entity(tableName = "investment_entries", indices = [Index("investmentId")])
data class InvestEntry(
    @PrimaryKey val id: String = newId(),
    val investmentId: String,
    val date: Long,
    val type: InvestEntryType,
    val amount: Long,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** A monthly SIP. nextDate is the next instalment that has not been logged yet. */
@Entity(tableName = "sip_plans", indices = [Index("investmentId")])
data class SipPlan(
    @PrimaryKey val id: String = newId(),
    val investmentId: String,
    val amount: Long,
    val dayOfMonth: Int,
    val nextDate: Long,
    val reminder: Boolean = true,
    val active: Boolean = true,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Projects ----------

/** A project groups tasks (see Task.projectId) with notes and an optional deadline. */
@Entity(tableName = "projects")
data class Project(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val notes: String = "",
    val deadline: Long? = null,
    val done: Boolean = false,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Custom trackers ----------

enum class TrackerKind(val label: String) { NUMBER("Number"), YES_NO("Yes / no") }

/** Something of your own to track, for example "Sleep" in hours or "Meditated" as yes / no. */
@Entity(tableName = "trackers")
data class Tracker(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val kind: TrackerKind = TrackerKind.NUMBER,
    /** Shown after the number, for example "hours" or "pages". Not used for yes / no. */
    val unit: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** One logged value. Several entries on the same day are added up. A yes is stored as 1. */
@Entity(tableName = "tracker_entries", indices = [Index("trackerId")])
data class TrackerEntry(
    @PrimaryKey val id: String = newId(),
    val trackerId: String,
    val date: Long,
    val value: Double,
    val note: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Links between items ----------

/** The kinds of item that can be linked to each other. */
enum class LinkType(val label: String) {
    TXN("Transaction"), TASK("Task"), PROJECT("Project"), INVESTMENT("Investment"), WORKOUT("Gym session")
}

/** Connects two items from any sections, for example an expense and the project it was for. */
@Entity(tableName = "links")
data class Link(
    @PrimaryKey val id: String = newId(),
    val aType: LinkType,
    val aId: String,
    val bType: LinkType,
    val bId: String,
    val createdAt: Long = now(),
    val deleted: Boolean = false,
)

// ---------- Steps ----------

/** Steps for one day, copied from Health Connect so they are available offline and in reviews. */
@Entity(tableName = "daily_steps")
data class DailySteps(
    @PrimaryKey val date: Long,
    val steps: Int,
    val updatedAt: Long = now(),
)

// ---------- App ----------

/** Order and visibility of the big cards on the home screen. id is the section key. */
@Entity(tableName = "home_cards")
data class HomeCard(
    @PrimaryKey val id: String,
    val position: Int,
    val visible: Boolean = true,
)
