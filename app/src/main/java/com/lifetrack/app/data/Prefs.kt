package com.lifetrack.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

/** The app's settings. Times are minutes after midnight (480 = 8:00 AM). */
data class Settings(
    val monthStartDay: Int = 4,
    val appLock: Boolean = false,
    val hideAmounts: Boolean = false,
    val quietStart: Int = 0,          // 12:00 AM
    val quietEnd: Int = 6 * 60,       // 6:00 AM
    val morningOn: Boolean = true,
    val morningTime: Int = 8 * 60,    // 8:00 AM
    val eveningOn: Boolean = true,
    val eveningTime: Int = 21 * 60,   // 9:00 PM
    val backupFolder: String = "",
    val backupPassword: String = "",
    val lastBackup: Long = 0,
    /** A notification on Sunday morning that last week's review is ready. */
    val reviewOn: Boolean = true,
    /** Whether steps are read from Health Connect. */
    val healthOn: Boolean = false,
    /** Last moment the reminder check ran, so nothing is announced twice. */
    val lastReminderCheck: Long = 0,
)

class Prefs(private val context: Context) {
    private object K {
        val monthStartDay = intPreferencesKey("monthStartDay")
        val appLock = booleanPreferencesKey("appLock")
        val hideAmounts = booleanPreferencesKey("hideAmounts")
        val quietStart = intPreferencesKey("quietStart")
        val quietEnd = intPreferencesKey("quietEnd")
        val morningOn = booleanPreferencesKey("morningOn")
        val morningTime = intPreferencesKey("morningTime")
        val eveningOn = booleanPreferencesKey("eveningOn")
        val eveningTime = intPreferencesKey("eveningTime")
        val backupFolder = stringPreferencesKey("backupFolder")
        val backupPassword = stringPreferencesKey("backupPassword")
        val lastBackup = longPreferencesKey("lastBackup")
        val reviewOn = booleanPreferencesKey("reviewOn")
        val healthOn = booleanPreferencesKey("healthOn")
        val lastReminderCheck = longPreferencesKey("lastReminderCheck")
    }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            monthStartDay = p[K.monthStartDay] ?: d.monthStartDay,
            appLock = p[K.appLock] ?: d.appLock,
            hideAmounts = p[K.hideAmounts] ?: d.hideAmounts,
            quietStart = p[K.quietStart] ?: d.quietStart,
            quietEnd = p[K.quietEnd] ?: d.quietEnd,
            morningOn = p[K.morningOn] ?: d.morningOn,
            morningTime = p[K.morningTime] ?: d.morningTime,
            eveningOn = p[K.eveningOn] ?: d.eveningOn,
            eveningTime = p[K.eveningTime] ?: d.eveningTime,
            backupFolder = p[K.backupFolder] ?: d.backupFolder,
            backupPassword = p[K.backupPassword] ?: d.backupPassword,
            lastBackup = p[K.lastBackup] ?: d.lastBackup,
            reviewOn = p[K.reviewOn] ?: d.reviewOn,
            healthOn = p[K.healthOn] ?: d.healthOn,
            lastReminderCheck = p[K.lastReminderCheck] ?: d.lastReminderCheck,
        )
    }

    val flow: Flow<Settings> = context.dataStore.data.map { read(it) }

    suspend fun get(): Settings = flow.first()

    /** Saves a changed copy of the settings: prefs.update { it.copy(appLock = true) } */
    suspend fun update(change: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val s = change(read(p))
            p[K.monthStartDay] = s.monthStartDay
            p[K.appLock] = s.appLock
            p[K.hideAmounts] = s.hideAmounts
            p[K.quietStart] = s.quietStart
            p[K.quietEnd] = s.quietEnd
            p[K.morningOn] = s.morningOn
            p[K.morningTime] = s.morningTime
            p[K.eveningOn] = s.eveningOn
            p[K.eveningTime] = s.eveningTime
            p[K.backupFolder] = s.backupFolder
            p[K.backupPassword] = s.backupPassword
            p[K.lastBackup] = s.lastBackup
            p[K.reviewOn] = s.reviewOn
            p[K.healthOn] = s.healthOn
            p[K.lastReminderCheck] = s.lastReminderCheck
        }
    }
}
