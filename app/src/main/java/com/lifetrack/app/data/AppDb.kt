package com.lifetrack.app.data

import android.content.Context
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
        HomeCard::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDb : RoomDatabase() {
    abstract fun finance(): FinanceDao
    abstract fun tasks(): TaskDao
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

/** Fills a brand-new database with starter categories, areas and home cards. */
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
    if (db.home().count() == 0) {
        db.home().save(Sections.all.mapIndexed { i, key -> HomeCard(id = key, position = i) })
    }
}
