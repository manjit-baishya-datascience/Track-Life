package com.lifetrack.app

import com.lifetrack.app.health.Health
import com.lifetrack.app.widget.TodayWidget
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lifetrack.app.backup.Backup
import com.lifetrack.app.data.AppDb
import com.lifetrack.app.data.Prefs
import com.lifetrack.app.data.Store
import com.lifetrack.app.data.seedIfEmpty
import com.lifetrack.app.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Created once when the app starts. Holds the things every screen shares. */
class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var db: AppDb
    lateinit var prefs: Prefs
    lateinit var store: Store

    /** True after you tap the eye icon: hidden amounts are shown until the app is closed. */
    var revealed by mutableStateOf(false)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        db = AppDb.open(this)
        prefs = Prefs(this)
        store = Store(db, prefs, scope)
        Reminders.createChannels(this)
        scope.launch { seedIfEmpty(db) }

        // Whenever tasks or reminder settings change, work out the next reminder again.
        val reminderSettings = prefs.flow.map {
            listOf(it.quietStart, it.quietEnd, it.morningTime, it.eveningTime, it.morningOn, it.eveningOn, it.reviewOn)
        }.distinctUntilChanged()
        scope.launch {
            combine(store.tasks, store.sips, store.investments, reminderSettings) { _, _, _, _ -> }
                .debounce(800)
                .collect { Reminders.schedule(this@App) }
        }
        // Keep the home-screen widget up to date.
        scope.launch {
            combine(store.txns, store.tasks, store.completions, store.settings) { _, _, _, _ -> }
                .debounce(1500)
                .collect { runCatching { TodayWidget.refresh(this@App) } }
        }
        // Fetch new steps whenever the app starts, if that is switched on.
        scope.launch { if (prefs.get().healthOn) Health.sync(this@App) }
        scope.launch { Backup.ensureWeekly(this@App) }
    }

    /** Runs a database change in the background: app.io { db.finance().save(x) } */
    fun io(block: suspend () -> Unit) {
        scope.launch(writes) { block() }
    }

    /** One at a time, so changes typed quickly are saved in the order they were made. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val writes = Dispatchers.Default.limitedParallelism(1)
}
