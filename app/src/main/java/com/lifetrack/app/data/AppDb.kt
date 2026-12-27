package com.lifetrack.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

const val DB_NAME = "lifetrack.db"

/** The database itself: one file on the phone that holds every table. */
@Database(
    entities = [
        Account::class, Category::class, Txn::class, TxnSplit::class, Budget::class,
        SavingsGoal::class, GoalDeposit::class, Person::class,
        Area::class, Task::class, Subtask::class, TaskCompletion::class,
        Exercise::class, Routine::class, RoutineExercise::class, Workout::class, WorkoutSet::class, Walk::class,
        Investment::class, InvestEntry::class, SipPlan::class, Project::class,
        Tracker::class, TrackerEntry::class, Link::class, DailySteps::class,
        HomeCard::class,
    ],
    // Raise this number whenever a table changes, and say below how to get from the old version to the new one.
    version = 4,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // 2: fitness tables
        AutoMigration(from = 2, to = 3), // 3: investments and projects
        AutoMigration(from = 3, to = 4), // 4: custom trackers, links, steps
    ],
    exportSchema = true,
)
abstract class AppDb : RoomDatabase() {
    abstract fun finance(): FinanceDao
    abstract fun tasks(): TaskDao
    abstract fun fitness(): FitnessDao
    abstract fun invest(): InvestDao
    abstract fun projects(): ProjectDao
    abstract fun extras(): ExtrasDao
    abstract fun home(): HomeDao

    companion object {
        fun open(context: Context): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, DB_NAME).build()
    }
}

/** Sections that can appear as cards on the home screen. */
object Sections {
    const val FINANCE = "finance"
    const val FITNESS = "fitness"
    const val CHORES = "chores"
    const val INVESTMENTS = "investments"
    const val PROJECTS = "projects"
    const val TRACKERS = "trackers"
    val all = listOf(FINANCE, CHORES, FITNESS, INVESTMENTS, PROJECTS, TRACKERS)
}

/** Fills a brand-new database with starter categories, areas, exercises and home cards. */
suspend fun seedIfEmpty(db: AppDb) {
    if (db.finance().categoryCount() == 0) {
        val expense = listOf(
            "Food", "Groceries", "Transport", "Bills", "Rent", "Shopping",
            "Health", "Entertainment", "Travel", "Other"
        ).map { Category(name = it, kind = CategoryKind.EXPENSE) }
        val income = listOf("Salary", "Interest", "Other income")
            .map { Category(name = it, kind = CategoryKind.INCOME) }
        db.finance().saveCategories(expense + income)
    }
    if (db.tasks().areaCount() == 0) {
        db.tasks().saveAreas(
            listOf("Kitchen", "Bedroom", "Bathroom", "Living room", "Outside").map { Area(name = it) }
        )
    }
    if (db.fitness().exerciseCount() == 0) {
        val starter = mapOf(
            "Chest" to listOf("Bench press", "Incline dumbbell press", "Chest fly", "Push-up"),
            "Back" to listOf("Lat pulldown", "Seated row", "Barbell row", "Pull-up", "Deadlift"),
            "Legs" to listOf("Squat", "Leg press", "Leg curl", "Leg extension", "Lunge", "Calf raise"),
            "Shoulders" to listOf("Overhead press", "Lateral raise", "Face pull"),
            "Arms" to listOf("Bicep curl", "Hammer curl", "Tricep pushdown", "Dips"),
            "Core" to listOf("Crunch", "Leg raise", "Russian twist"),
        )
        db.fitness().saveExercises(starter.flatMap { (muscle, names) -> names.map { Exercise(name = it, muscle = muscle) } })
    }
    // Home cards: add a card for every section that does not have one yet (new sections arrive with updates).
    val cards = db.home().all()
    val missing = Sections.all.filter { key -> cards.none { it.id == key } }
    if (missing.isNotEmpty()) {
        val start = (cards.maxOfOrNull { it.position } ?: -1) + 1
        db.home().save(missing.mapIndexed { i, key -> HomeCard(id = key, position = start + i) })
    }
}
