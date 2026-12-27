package com.lifetrack.app.reminders

import com.lifetrack.app.ui.Routes
import com.lifetrack.app.widget.TodayWidget
import java.time.DayOfWeek
import java.time.LocalDate
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lifetrack.app.App
import com.lifetrack.app.MainActivity
import com.lifetrack.app.R
import com.lifetrack.app.data.Settings
import com.lifetrack.app.data.Task
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.data.TaskOps
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.formatTime
import com.lifetrack.app.util.toMillis
import com.lifetrack.app.util.today
import kotlinx.coroutines.launch

/**
 * Reminders work with ONE alarm: the app works out the next moment something needs announcing,
 * sets an alarm for it, and when the alarm rings it announces everything that became due
 * and sets the next alarm.
 */
object Reminders {
    private const val CH_TASKS = "tasks"
    private const val CH_DAILY = "daily"
    const val ACTION_CHECK = "com.lifetrack.app.CHECK"
    const val ACTION_DONE = "com.lifetrack.app.DONE"
    const val ACTION_SNOOZE = "com.lifetrack.app.SNOOZE"
    const val ACTION_SNOOZE_FIRE = "com.lifetrack.app.SNOOZE_FIRE"
    const val EXTRA_TASK = "taskId"
    private const val DEFAULT_TIME = 9 * 60          // 9:00 AM when a task has a date but no time
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val ID_MORNING = 1001
    private const val ID_EVENING = 1002
    private const val ID_REVIEW = 1003

    /** kind: 0 task, 1 morning, 2 evening, 3 a plain note with its own title and text (SIP, maturity) */
    private class Event(val at: Long, val kind: Int, val task: Task? = null, val title: String = "", val text: String = "", val id: Int = 0, val route: String? = null)

    /** SIP instalments and maturity dates, announced at 9:00 AM on the day (after quiet hours). */
    private suspend fun moneyEvents(app: App, s: Settings): List<Event> {
        val investments = app.db.invest().allInvestments()
        val names = investments.associate { it.id to it.name }
        val sips = app.db.invest().allSips().filter { it.active && it.reminder }.map {
            Event(
                outsideQuiet(it.nextDate, DEFAULT_TIME, s), 3,
                title = "SIP due: ${names[it.investmentId] ?: "Investment"}",
                text = "${formatMoney(it.amount)} today. Open Investments to log it.",
                id = ("sip" + it.id + it.nextDate).hashCode(), route = Routes.investment(it.investmentId),
            )
        }
        val maturing = investments.filter { it.maturityReminder && it.maturityDate != null }.map {
            Event(
                outsideQuiet(it.maturityDate!!, DEFAULT_TIME, s), 3,
                title = "${it.name} matures today",
                text = "Decide whether to renew it or withdraw the money.",
                id = ("mat" + it.id).hashCode(), route = Routes.investment(it.id),
            )
        }
        // The weekly review: Sunday at 10:00 AM, about the week that just ended.
        val review = if (!s.reviewOn) emptyList() else ((today() - 1)..(today() + 7))
            .filter { LocalDate.ofEpochDay(it).dayOfWeek == DayOfWeek.SUNDAY }
            .map {
                Event(outsideQuiet(it, 10 * 60, s), 3, title = "Your week in review", text = "See how last week went.", id = ID_REVIEW, route = Routes.REVIEW)
            }
        return sips + maturing + review
    }

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_TASKS, "Chores and tasks", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DAILY, "Daily summary", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /** Moves a time that falls inside quiet hours to the end of quiet hours. */
    private fun outsideQuiet(day: Long, minutes: Int, s: Settings): Long {
        val start = s.quietStart
        val end = s.quietEnd
        if (start == end) return toMillis(day, minutes)
        val inQuiet = if (start < end) minutes in start until end else minutes >= start || minutes < end
        if (!inQuiet) return toMillis(day, minutes)
        return if (minutes < end) toMillis(day, end) else toMillis(day + 1, end)
    }

    /** Everything that should be announced after [from] and up to [to]. */
    private fun events(tasks: List<Task>, doneToday: Set<String>, s: Settings, from: Long, to: Long): List<Event> {
        val out = mutableListOf<Event>()
        val today = today()
        for (day in (today - 1)..(today + 3)) {
            if (s.morningOn) out += Event(toMillis(day, s.morningTime), 1)
            if (s.eveningOn) out += Event(toMillis(day, s.eveningTime), 2)
            for (t in tasks) {
                if (t.kind == TaskKind.HABIT && t.reminder && t.dueTime != null) {
                    if (day == today && t.id in doneToday) continue
                    out += Event(outsideQuiet(day, t.dueTime, s), 0, t)
                }
            }
        }
        for (t in tasks) {
            if (t.kind != TaskKind.HABIT && t.reminder && !t.done && t.dueDate != null) {
                out += Event(outsideQuiet(t.dueDate, t.dueTime ?: DEFAULT_TIME, s), 0, t)
            }
        }
        return out.filter { it.at > from && it.at <= to }
    }

    private fun pending(ctx: Context, action: String, taskId: String? = null): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).setAction(action)
        if (taskId != null) intent.putExtra(EXTRA_TASK, taskId)
        val code = (action + (taskId ?: "")).hashCode()
        return PendingIntent.getBroadcast(
            ctx, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(ctx: Context, at: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        // Exact alarms ring on the minute. If Android does not allow them, fall back to an
        // ordinary alarm, which may ring a little late.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** Sets the alarm for the next thing to announce. Safe to call as often as you like. */
    suspend fun schedule(ctx: Context) {
        val app = ctx.applicationContext as App
        var s = app.prefs.get()
        val now = System.currentTimeMillis()
        if (s.lastReminderCheck == 0L) {
            app.prefs.update { it.copy(lastReminderCheck = now) }
            s = app.prefs.get()
        }
        val tasks = app.db.tasks().allTasks()
        val doneToday = app.db.tasks().completionsOn(today()).map { it.taskId }.toSet()
        // If nothing is coming up, still wake once a day so far-away tasks are picked up.
        val money = moneyEvents(app, s).filter { it.at > now && it.at <= now + 3 * DAY }
        val next = (events(tasks, doneToday, s, now, now + 3 * DAY) + money).minOfOrNull { it.at } ?: (now + DAY)
        setAlarm(ctx, next, pending(ctx, ACTION_CHECK))
    }

    /** Called when the alarm rings: announce what became due, then set the next alarm. */
    suspend fun check(ctx: Context) {
        val app = ctx.applicationContext as App
        val s = app.prefs.get()
        val now = System.currentTimeMillis()
        val from = if (s.lastReminderCheck == 0L) now else maxOf(s.lastReminderCheck, now - DAY)
        val tasks = app.db.tasks().allTasks()
        val doneToday = app.db.tasks().completionsOn(today()).map { it.taskId }.toSet()
        val due = events(tasks, doneToday, s, from, now)
        due.filter { it.kind == 0 }.mapNotNull { it.task }.distinctBy { it.id }.forEach { notifyTask(ctx, it) }
        if (due.any { it.kind == 1 }) notifyMorning(ctx, tasks, doneToday)
        if (due.any { it.kind == 2 }) {
            notifyPlain(ctx, ID_EVENING, "Log your day", "Add today's expenses and tick off what you did.")
        }
        moneyEvents(app, s).filter { it.at > from && it.at <= now }.forEach { notifyPlain(ctx, it.id, it.title, it.text, it.route) }
        app.prefs.update { it.copy(lastReminderCheck = now) }
        schedule(ctx)
    }

    private fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    /** Opens the app when a notification is tapped, on [route] if one is given. */
    private fun openApp(ctx: Context, route: String? = null): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).setAction("com.lifetrack.app.OPEN:" + (route ?: ""))
        if (route != null) intent.putExtra(TodayWidget.EXTRA_ROUTE, route)
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @Suppress("MissingPermission")
    fun notifyTask(ctx: Context, task: Task) {
        if (!canNotify(ctx)) return
        val text = when {
            task.kind == TaskKind.HABIT -> "Time for your habit"
            task.dueTime != null -> "Due at ${formatTime(task.dueTime)}"
            else -> "Due today"
        }
        val n = NotificationCompat.Builder(ctx, CH_TASKS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(task.title)
            .setContentText(text)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .addAction(0, "Done", pending(ctx, ACTION_DONE, task.id))
            .addAction(0, "Snooze 1 hour", pending(ctx, ACTION_SNOOZE, task.id))
            .build()
        NotificationManagerCompat.from(ctx).notify(task.id.hashCode(), n)
    }

    private fun notifyMorning(ctx: Context, tasks: List<Task>, doneToday: Set<String>) {
        val today = today()
        val open = tasks.filter { it.kind != TaskKind.HABIT && !it.done && it.dueDate != null }
        val dueToday = open.count { it.dueDate == today }
        val overdue = open.count { it.dueDate!! < today }
        val habits = tasks.count { it.kind == TaskKind.HABIT && it.id !in doneToday }
        val parts = mutableListOf<String>()
        if (dueToday > 0) parts += "$dueToday due today"
        if (overdue > 0) parts += "$overdue overdue"
        if (habits > 0) parts += "$habits habits"
        notifyPlain(ctx, ID_MORNING, "Your day", if (parts.isEmpty()) "Nothing due today." else parts.joinToString(" · "))
    }

    @Suppress("MissingPermission")
    private fun notifyPlain(ctx: Context, id: Int, title: String, text: String, route: String? = null) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_DAILY)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(ctx, route))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun snooze(ctx: Context, taskId: String) {
        NotificationManagerCompat.from(ctx).cancel(taskId.hashCode())
        setAlarm(ctx, System.currentTimeMillis() + 60 * 60 * 1000L, pending(ctx, ACTION_SNOOZE_FIRE, taskId))
    }
}

/** Android calls this when an alarm rings, a notification button is pressed, or the phone restarts. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as App
        val taskId = intent.getStringExtra(Reminders.EXTRA_TASK)
        val result = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    Reminders.ACTION_CHECK -> Reminders.check(ctx)
                    Intent.ACTION_BOOT_COMPLETED -> Reminders.schedule(ctx)
                    Reminders.ACTION_SNOOZE -> if (taskId != null) Reminders.snooze(ctx, taskId)
                    Reminders.ACTION_DONE -> if (taskId != null) {
                        NotificationManagerCompat.from(ctx).cancel(taskId.hashCode())
                        app.db.tasks().task(taskId)?.let { TaskOps.complete(app.db, it, today()) }
                    }
                    Reminders.ACTION_SNOOZE_FIRE -> if (taskId != null) {
                        app.db.tasks().task(taskId)?.let { if (!it.deleted && !it.done) Reminders.notifyTask(ctx, it) }
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}
