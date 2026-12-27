package com.lifetrack.app.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/* A "Dao" is the list of questions the app can ask the database. */

@Dao
interface FinanceDao {
    @Query("SELECT * FROM accounts WHERE deleted = 0 ORDER BY name")
    fun accounts(): Flow<List<Account>>

    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY name")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM transactions WHERE deleted = 0 ORDER BY date DESC, createdAt DESC")
    fun txns(): Flow<List<Txn>>

    @Query("SELECT s.* FROM transaction_splits s JOIN transactions t ON t.id = s.txnId WHERE t.deleted = 0")
    fun splits(): Flow<List<TxnSplit>>

    @Query("SELECT * FROM budgets WHERE deleted = 0")
    fun budgets(): Flow<List<Budget>>

    @Query("SELECT * FROM savings_goals WHERE deleted = 0 ORDER BY createdAt")
    fun goals(): Flow<List<SavingsGoal>>

    @Query("SELECT * FROM goal_deposits WHERE deleted = 0 ORDER BY date DESC")
    fun deposits(): Flow<List<GoalDeposit>>

    @Query("SELECT * FROM people WHERE deleted = 0 ORDER BY name")
    fun people(): Flow<List<Person>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun categoryCount(): Int

    @Upsert suspend fun save(item: Account)
    @Upsert suspend fun save(item: Category)
    @Upsert suspend fun saveCategories(items: List<Category>)
    @Upsert suspend fun save(item: Txn)
    @Upsert suspend fun saveSplits(items: List<TxnSplit>)
    @Upsert suspend fun save(item: Budget)
    @Upsert suspend fun save(item: SavingsGoal)
    @Upsert suspend fun save(item: GoalDeposit)
    @Upsert suspend fun save(item: Person)

    @Query("DELETE FROM transaction_splits WHERE txnId = :txnId")
    suspend fun clearSplits(txnId: String)

    /** Saves a transaction together with its category splits, as one step. */
    @Transaction
    suspend fun saveTxn(txn: Txn, splits: List<TxnSplit>) {
        save(txn)
        clearSplits(txn.id)
        saveSplits(splits)
    }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM areas WHERE deleted = 0 ORDER BY name")
    fun areas(): Flow<List<Area>>

    @Query("SELECT * FROM tasks WHERE deleted = 0 ORDER BY priority DESC, title")
    fun tasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE deleted = 0")
    suspend fun allTasks(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: String): Task?

    @Query("SELECT * FROM subtasks ORDER BY position")
    fun subtasks(): Flow<List<Subtask>>

    @Query("SELECT * FROM task_completions WHERE deleted = 0 ORDER BY doneAt DESC")
    fun completions(): Flow<List<TaskCompletion>>

    @Query("SELECT * FROM task_completions WHERE deleted = 0 AND doneDate = :day")
    suspend fun completionsOn(day: Long): List<TaskCompletion>

    @Query("SELECT COUNT(*) FROM areas")
    suspend fun areaCount(): Int

    @Upsert suspend fun save(item: Area)
    @Upsert suspend fun saveAreas(items: List<Area>)
    @Upsert suspend fun save(item: Task)
    @Upsert suspend fun save(item: TaskCompletion)
    @Upsert suspend fun saveSubtasks(items: List<Subtask>)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun clearSubtasks(taskId: String)

    @Query("UPDATE subtasks SET done = :done WHERE id = :id")
    suspend fun setSubtaskDone(id: String, done: Boolean)

    @Query("UPDATE subtasks SET done = 0 WHERE taskId = :taskId")
    suspend fun resetSubtasks(taskId: String)

    @Transaction
    suspend fun saveTask(task: Task, subtasks: List<Subtask>) {
        save(task)
        clearSubtasks(task.id)
        saveSubtasks(subtasks)
    }
}

@Dao
interface HomeDao {
    @Query("SELECT * FROM home_cards ORDER BY position")
    fun cards(): Flow<List<HomeCard>>

    @Query("SELECT COUNT(*) FROM home_cards")
    suspend fun count(): Int

    @Upsert suspend fun save(items: List<HomeCard>)
}
