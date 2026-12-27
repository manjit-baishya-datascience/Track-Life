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
        HomeCard::class,
    ],
    // Raise this number whenever a table changes, and say below how to get from the old version to the new one.
    version = 3,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // 2: fitness tables
        AutoMigration(from = 2, to = 3), // 3: investments and projects
    ],
    exportSchema = true,
)
abstract class AppDb : RoomDatabase() {
    abstract fun finance(): FinanceDao
    abstract fun tasks(): TaskDao
    abstract fun fitness(): FitnessDao
    abstract fun invest(): InvestDao
    abstract fun projects(): ProjectDao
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
    val all = listOf(FINANCE, CHORES, FITNESS, INVESTMENTS, PROJECTS)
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
    if (db.home().count() == 0) {
        db.home().save(Sections.all.mapIndexed { i, key -> HomeCard(id = key, position = i) })
    }
}
