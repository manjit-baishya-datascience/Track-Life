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
interface FitnessDao {
    @Query("SELECT * FROM exercises WHERE deleted = 0 ORDER BY name")
    fun exercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM routines WHERE deleted = 0 ORDER BY name")
    fun routines(): Flow<List<Routine>>

    @Query("SELECT * FROM routine_exercises ORDER BY position")
    fun routineExercises(): Flow<List<RoutineExercise>>

    @Query("SELECT * FROM workouts WHERE deleted = 0 ORDER BY date DESC, startedAt DESC")
    fun workouts(): Flow<List<Workout>>

    @Query("SELECT s.* FROM workout_sets s JOIN workouts w ON w.id = s.workoutId WHERE w.deleted = 0 ORDER BY s.exIndex, s.setNo")
    fun workoutSets(): Flow<List<WorkoutSet>>

    @Query("SELECT * FROM walks WHERE deleted = 0 ORDER BY date DESC, createdAt DESC")
    fun walks(): Flow<List<Walk>>

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun exerciseCount(): Int

    @Upsert suspend fun save(item: Exercise)
    @Upsert suspend fun saveExercises(items: List<Exercise>)
    @Upsert suspend fun save(item: Routine)
    @Upsert suspend fun saveRoutineExercises(items: List<RoutineExercise>)
    @Upsert suspend fun save(item: Workout)
    @Upsert suspend fun save(item: WorkoutSet)
    @Upsert suspend fun saveSets(items: List<WorkoutSet>)
    @Upsert suspend fun save(item: Walk)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun clearRoutineExercises(routineId: String)

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteSet(id: String)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId AND exIndex = :exIndex")
    suspend fun deleteExerciseSets(workoutId: String, exIndex: Int)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId AND done = 0")
    suspend fun deleteUntickedSets(workoutId: String)

    @Transaction
    suspend fun saveRoutine(routine: Routine, lines: List<RoutineExercise>) {
        save(routine)
        clearRoutineExercises(routine.id)
        saveRoutineExercises(lines)
    }

    /** Starts a session: the session row and its prepared sets, as one step. */
    @Transaction
    suspend fun startWorkout(workout: Workout, sets: List<WorkoutSet>) {
        save(workout)
        saveSets(sets)
    }

    /** Ends a session: sets that were never ticked are dropped. */
    @Transaction
    suspend fun finishWorkout(workout: Workout) {
        deleteUntickedSets(workout.id)
        save(workout)
    }
}

@Dao
interface InvestDao {
    @Query("SELECT * FROM investments WHERE deleted = 0 ORDER BY name")
    fun investments(): Flow<List<Investment>>

    @Query("SELECT e.* FROM investment_entries e JOIN investments i ON i.id = e.investmentId WHERE e.deleted = 0 AND i.deleted = 0 ORDER BY e.date DESC, e.createdAt DESC")
    fun entries(): Flow<List<InvestEntry>>

    @Query("SELECT p.* FROM sip_plans p JOIN investments i ON i.id = p.investmentId WHERE p.deleted = 0 AND i.deleted = 0 ORDER BY p.nextDate")
    fun sips(): Flow<List<SipPlan>>

    @Query("SELECT * FROM investments WHERE deleted = 0")
    suspend fun allInvestments(): List<Investment>

    @Query("SELECT p.* FROM sip_plans p JOIN investments i ON i.id = p.investmentId WHERE p.deleted = 0 AND i.deleted = 0")
    suspend fun allSips(): List<SipPlan>

    @Upsert suspend fun save(item: Investment)
    @Upsert suspend fun save(item: InvestEntry)
    @Upsert suspend fun save(item: SipPlan)

    /** Records this month's SIP instalment and moves the plan to the next month, as one step. */
    @Transaction
    suspend fun logSip(entry: InvestEntry, plan: SipPlan) {
        save(entry)
        save(plan)
    }
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE deleted = 0 ORDER BY done, deadline IS NULL, deadline, name")
    fun projects(): Flow<List<Project>>

    @Upsert suspend fun save(item: Project)
}

@Dao
interface ExtrasDao {
    @Query("SELECT * FROM trackers WHERE deleted = 0 ORDER BY createdAt")
    fun trackers(): Flow<List<Tracker>>

    @Query("SELECT e.* FROM tracker_entries e JOIN trackers t ON t.id = e.trackerId WHERE e.deleted = 0 AND t.deleted = 0 ORDER BY e.date DESC, e.createdAt DESC")
    fun trackerEntries(): Flow<List<TrackerEntry>>

    @Query("SELECT * FROM links WHERE deleted = 0 ORDER BY createdAt")
    fun links(): Flow<List<Link>>

    @Query("SELECT * FROM daily_steps ORDER BY date DESC")
    fun steps(): Flow<List<DailySteps>>

    @Upsert suspend fun save(item: Tracker)
    @Upsert suspend fun save(item: TrackerEntry)
    @Upsert suspend fun save(item: Link)
    @Upsert suspend fun saveSteps(items: List<DailySteps>)
}

@Dao
interface HomeDao {
    @Query("SELECT * FROM home_cards ORDER BY position")
    fun cards(): Flow<List<HomeCard>>

    @Query("SELECT * FROM home_cards")
    suspend fun all(): List<HomeCard>

    @Upsert suspend fun save(items: List<HomeCard>)
}
