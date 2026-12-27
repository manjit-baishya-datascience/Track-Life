package com.lifetrack.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.lifetrack.app.App
import com.lifetrack.app.data.DailySteps
import java.time.LocalDate
import java.time.Period

/**
 * Steps from Health Connect, Android's shared store for health data. Apps such as
 * Samsung Health or Google Fit write steps there; Life Track only reads the daily totals
 * and keeps a copy, so they also show offline and in the weekly review.
 */
object Health {
    /** The one thing the app asks for: permission to read steps. */
    val permissions = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    /** False when Health Connect is not installed on this phone (or needs an update). */
    fun available(ctx: Context): Boolean =
        HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(ctx: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions().containsAll(permissions)
    }.getOrDefault(false)

    /** Copies the daily step totals of the last [days] days into the app. Returns how many days had steps. */
    suspend fun sync(app: App, days: Long = 35): Result<Int> = runCatching {
        check(available(app)) { "Health Connect is not available on this phone" }
        check(granted(app)) { "Life Track is not allowed to read steps" }
        val today = LocalDate.now()
        val response = HealthConnectClient.getOrCreate(app).aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(today.minusDays(days).atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        val rows = response.mapNotNull { day ->
            val steps = day.result[StepsRecord.COUNT_TOTAL] ?: return@mapNotNull null
            DailySteps(date = day.startTime.toLocalDate().toEpochDay(), steps = steps.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
        }
        app.db.extras().saveSteps(rows)
        rows.size
    }
}
