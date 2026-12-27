package com.lifetrack.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lifetrack.app.App
import com.lifetrack.app.data.DB_NAME
import com.lifetrack.app.data.categoryLabel
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.kgInput
import com.lifetrack.app.util.kmInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Backup = a copy of the database file, written to a folder you choose.
 * With a password the copy is encrypted (AES-256); without one it is a plain database file.
 */
object Backup {
    private val MAGIC = "LTB1".toByteArray()
    private val SQLITE = "SQLite format 3".toByteArray()

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun encrypt(data: ByteArray, password: String): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(data)
    }

    private fun decrypt(data: ByteArray, password: String): ByteArray {
        val salt = data.copyOfRange(4, 20)
        val iv = data.copyOfRange(20, 32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(data, 32, data.size - 32)
    }

    private fun ByteArray.startsWith(prefix: ByteArray) =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    /** Creates a file inside the chosen backup folder and writes [bytes] into it. */
    private fun writeToFolder(ctx: Context, folder: String, name: String, mime: String, bytes: ByteArray) {
        val tree = Uri.parse(folder)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(ctx.contentResolver, parent, mime, name)
            ?: error("Could not create $name in the backup folder")
        ctx.contentResolver.openOutputStream(doc)?.use { it.write(bytes) } ?: error("Could not write $name")
    }

    /** Returns the name of the file that was written. */
    suspend fun backupNow(app: App): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val s = app.prefs.get()
            require(s.backupFolder.isNotEmpty()) { "Choose a backup folder first" }
            // Make sure everything is written into the main database file before copying it.
            app.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val raw = app.getDatabasePath(DB_NAME).readBytes()
            val encrypted = s.backupPassword.isNotEmpty()
            val name = "lifetrack-${LocalDate.now()}-${System.currentTimeMillis() / 1000 % 100000}" +
                if (encrypted) ".ltbackup" else ".db"
            val bytes = if (encrypted) encrypt(raw, s.backupPassword) else raw
            writeToFolder(app, s.backupFolder, name, "application/octet-stream", bytes)
            app.prefs.update { it.copy(lastBackup = System.currentTimeMillis()) }
            name
        }
    }

    /**
     * Replaces all current data with the data in the chosen backup file.
     * The app must be restarted afterwards (the caller does that).
     */
    suspend fun restore(app: App, file: Uri, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val data = app.contentResolver.openInputStream(file)?.use { it.readBytes() }
                ?: error("Could not read the file")
            val raw = when {
                data.startsWith(MAGIC) -> try {
                    decrypt(data, password)
                } catch (e: Exception) {
                    error("Wrong password for this backup")
                }
                else -> data
            }
            require(raw.startsWith(SQLITE)) { "This is not a Life Track backup" }
            app.db.close()
            val path = app.getDatabasePath(DB_NAME)
            path.writeBytes(raw)
            java.io.File(path.path + "-wal").delete()
            java.io.File(path.path + "-shm").delete()
            Unit
        }
    }

    private fun csv(vararg cells: Any?): String = cells.joinToString(",") {
        val t = (it ?: "").toString()
        if (t.any { c -> c == ',' || c == '"' || c == '\n' }) "\"" + t.replace("\"", "\"\"") + "\"" else t
    } + "\n"

    /** Writes transactions and chores as CSV files (they open in Excel) into the backup folder. */
    suspend fun exportCsv(app: App): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val s = app.prefs.get()
            require(s.backupFolder.isNotEmpty()) { "Choose a backup folder first" }
            val st = app.store
            val accounts = st.accounts.value.associateBy { it.id }
            val cats = st.categories.value
            val people = st.people.value.associateBy { it.id }
            val splits = st.splits.value.groupBy { it.txnId }
            val stamp = LocalDate.now().toString()

            val tx = StringBuilder(csv("Date", "Type", "Amount", "Account", "To account", "Category", "Person", "Note"))
            for (t in st.txns.value) {
                val parts = splits[t.id].orEmpty()
                val rows = if (parts.size > 1) parts.map { it.categoryId to it.amount }
                else listOf(parts.firstOrNull()?.categoryId to t.amount)
                for ((catId, amount) in rows) {
                    val cat = cats.firstOrNull { it.id == catId }
                    tx.append(
                        csv(
                            LocalDate.ofEpochDay(t.date), t.type.label, formatMoney(amount).removePrefix("₹").replace(",", ""),
                            accounts[t.accountId]?.name, t.toAccountId?.let { accounts[it]?.name },
                            cat?.let { categoryLabel(it, cats) }, t.personId?.let { people[it]?.name }, t.note
                        )
                    )
                }
            }
            writeToFolder(app, s.backupFolder, "lifetrack-transactions-$stamp.csv", "text/csv", tx.toString().toByteArray())

            val areas = st.areas.value.associateBy { it.id }
            val tasks = st.tasks.value.associateBy { it.id }
            val done = StringBuilder(csv("Date", "Kind", "Title", "Area"))
            for (c in st.completions.value) {
                val t = tasks[c.taskId] ?: continue
                done.append(csv(LocalDate.ofEpochDay(c.doneDate), t.kind.label, t.title, t.areaId?.let { areas[it]?.name }))
            }
            writeToFolder(app, s.backupFolder, "lifetrack-chores-done-$stamp.csv", "text/csv", done.toString().toByteArray())

            val exercises = st.exercises.value.associateBy { it.id }
            val sessions = st.workouts.value.associateBy { it.id }
            val gym = StringBuilder(csv("Date", "Session", "Exercise", "Set", "Weight (kg)", "Reps"))
            val doneSets = st.workoutSets.value.filter { it.done && it.workoutId in sessions }
                .sortedWith(compareByDescending<com.lifetrack.app.data.WorkoutSet> { sessions.getValue(it.workoutId).date }.thenBy { it.workoutId }.thenBy { it.exIndex }.thenBy { it.setNo })
            var number = 0
            var previous: Pair<String, Int>? = null
            for (set in doneSets) {
                val w = sessions.getValue(set.workoutId)
                val group = set.workoutId to set.exIndex
                number = if (group == previous) number + 1 else 1
                previous = group
                gym.append(csv(LocalDate.ofEpochDay(w.date), w.name, exercises[set.exerciseId]?.name, number, kgInput(set.weightG).ifEmpty { "0" }, set.reps))
            }
            writeToFolder(app, s.backupFolder, "lifetrack-gym-$stamp.csv", "text/csv", gym.toString().toByteArray())

            val walked = StringBuilder(csv("Date", "Minutes", "Distance (km)", "Steps", "Note"))
            for (w in st.walks.value) {
                walked.append(csv(LocalDate.ofEpochDay(w.date), w.minutes, kmInput(w.distanceM).ifEmpty { "0" }, w.steps, w.note))
            }
            writeToFolder(app, s.backupFolder, "lifetrack-walks-$stamp.csv", "text/csv", walked.toString().toByteArray())

            val holdings = st.investments.value.associateBy { it.id }
            val invested = StringBuilder(csv("Date", "Investment", "Kind", "Type", "Amount", "Note"))
            for (e in st.investEntries.value) {
                val inv = holdings[e.investmentId] ?: continue
                invested.append(csv(LocalDate.ofEpochDay(e.date), inv.name, inv.kind.label, e.type.label, formatMoney(e.amount).removePrefix("₹").replace(",", ""), e.note))
            }
            writeToFolder(app, s.backupFolder, "lifetrack-investments-$stamp.csv", "text/csv", invested.toString().toByteArray())

            val trackerNames = st.trackers.value.associateBy { it.id }
            val tracked = StringBuilder(csv("Date", "Tracker", "Value", "Unit", "Note"))
            for (e in st.trackerEntries.value) {
                val t = trackerNames[e.trackerId] ?: continue
                tracked.append(csv(LocalDate.ofEpochDay(e.date), t.name, e.value, t.unit, e.note))
            }
            writeToFolder(app, s.backupFolder, "lifetrack-trackers-$stamp.csv", "text/csv", tracked.toString().toByteArray())
            "6 CSV files"
        }
    }

    /** Asks Android to run a backup about once a week, as long as a folder has been chosen. */
    suspend fun ensureWeekly(app: App) {
        val wm = WorkManager.getInstance(app)
        if (app.prefs.get().backupFolder.isEmpty()) {
            wm.cancelUniqueWork("weekly-backup")
        } else {
            wm.enqueueUniquePeriodicWork(
                "weekly-backup",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build()
            )
        }
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ok = Backup.backupNow(applicationContext as App).isSuccess
        return if (ok) Result.success() else Result.retry()
    }
}
