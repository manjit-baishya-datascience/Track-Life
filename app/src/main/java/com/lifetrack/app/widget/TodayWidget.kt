package com.lifetrack.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lifetrack.app.App
import com.lifetrack.app.MainActivity
import com.lifetrack.app.R
import com.lifetrack.app.data.TaskKind
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.totalOf
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.util.budgetPeriod
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.today
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The home-screen widget. It shows this budget month's spending and what is due today,
 * with buttons that open the app straight on "new expense" or "new task".
 */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        (context.applicationContext as App).scope.launch {
            try {
                refresh(context)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        /** Extra on the intent that tells the app which screen to open. */
        const val EXTRA_ROUTE = "route"

        private fun open(ctx: Context, route: String?): PendingIntent {
            val intent = Intent(ctx, MainActivity::class.java)
                .setAction("com.lifetrack.app.OPEN:" + (route ?: ""))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (route != null) intent.putExtra(EXTRA_ROUTE, route)
            return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Redraws every copy of the widget with the latest numbers. Does nothing if none is on the home screen. */
        suspend fun refresh(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val app = ctx.applicationContext as App
            val s = app.prefs.get()
            val today = today()

            val (from, to) = budgetPeriod(s.monthStartDay)
            val spent = totalOf(app.db.finance().txns().first(), TxnType.EXPENSE, from, to)

            val tasks = app.db.tasks().allTasks()
            val open = tasks.filter { it.kind != TaskKind.HABIT && !it.done && it.dueDate != null }
            val due = open.count { it.dueDate == today }
            val overdue = open.count { it.dueDate!! < today }
            val habits = tasks.filter { it.kind == TaskKind.HABIT }
            val habitsDone = app.db.tasks().completionsOn(today).map { it.taskId }.toSet().count { id -> habits.any { it.id == id } }
            val line = listOfNotNull(
                if (due == 0 && overdue == 0) "Nothing due" else "$due due today",
                if (overdue > 0) "$overdue overdue" else null,
                if (habits.isNotEmpty()) "habits $habitsDone/${habits.size}" else null,
            ).joinToString(" · ")

            val views = RemoteViews(ctx.packageName, R.layout.widget_today)
            // With "Hide amounts" on, the widget never shows the amount: the home screen is visible to anyone.
            views.setTextViewText(R.id.w_spent, if (s.hideAmounts) "₹ ••••" else formatMoney(spent))
            views.setTextViewText(R.id.w_tasks, line)
            views.setOnClickPendingIntent(R.id.w_root, open(ctx, null))
            views.setOnClickPendingIntent(R.id.w_add_expense, open(ctx, Routes.txn(type = "EXPENSE")))
            views.setOnClickPendingIntent(R.id.w_add_task, open(ctx, Routes.task(kind = "TASK")))
            manager.updateAppWidget(ids, views)
        }
    }
}
