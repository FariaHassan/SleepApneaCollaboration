package com.example.sleepapnea2

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SyncResult(
    val heartRate: Double?,
    val steps: Long?,
    val bmi: Double?,
    val systolic: Double?,
    val diastolic: Double?,
    /** How many of the 4 core fields we actually got a value for. */
    val filledCount: Int,
    /** Record types we had permission for but which failed to read (for diagnostics/logging). */
    val partialFailures: List<String>
)

object HealthSyncEngine {

    interface SyncCallback {
        fun onResult(result: SyncResult)
        fun onError(message: String)
        fun onPermissionsNeeded(missing: Set<String>)
    }

    @JvmStatic
    fun getPermissions(): Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(BloodPressureRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class),
    )

    @JvmStatic
    fun getStatus(context: Context): Int = HealthConnectClient.getSdkStatus(context)

    /**
     * Kicks off a sync using the given [scope] (pass `lifecycleScope` or `viewModelScope`
     * from the caller so the coroutine is cancelled automatically if the screen goes away
     * mid-sync, instead of leaking or calling back into a dead view).
     *
     * Unlike the previous version, this does NOT require every permission to be granted.
     * It syncs whatever the user allowed and reports what's missing separately, so a user
     * who denies e.g. blood pressure still gets heart rate / steps / BMI auto-filled.
     */
    @JvmStatic
    fun sync(context: Context, scope: CoroutineScope, callback: SyncCallback) {
        val status = HealthConnectClient.getSdkStatus(context)
        if (status != HealthConnectClient.SDK_AVAILABLE) {
            callback.onError(
                if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED)
                    "Please install/update the Health Connect app from Play Store"
                else
                    "Health Connect is not supported on this phone"
            )
            return
        }
        val client = HealthConnectClient.getOrCreate(context)
        scope.launch {
            try {
                val granted = client.permissionController.getGrantedPermissions()
                val missing = getPermissions() - granted
                if (granted.none { it in getPermissions() }) {
                    // Nothing at all granted yet — ask, rather than "syncing" zero fields.
                    callback.onPermissionsNeeded(missing)
                    return@launch
                }
                val result = withContext(Dispatchers.IO) { fetch(client, granted) }
                callback.onResult(result)
                if (missing.isNotEmpty()) {
                    // Caller can decide whether/when to re-prompt for the rest.
                    callback.onPermissionsNeeded(missing)
                }
            } catch (e: Exception) {
                callback.onError("Sync failed: " + (e.message ?: "unknown error"))
            }
        }
    }

    /**
     * Builds a fixed "today" window: local midnight -> now.
     * This matches what Samsung Health / most fitness apps mean by "today",
     * unlike a rolling last-24-hours window which drifts every time you sync.
     */
    private fun todayWindow(): TimeRangeFilter {
        val zone = ZoneId.systemDefault()
        val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val now = Instant.now()
        return TimeRangeFilter.between(startOfToday, now)
    }

    private suspend fun fetch(client: HealthConnectClient, granted: Set<String>): SyncResult {
        val today = todayWindow()
        val failures = mutableListOf<String>()

        val hasHr = HealthPermission.getReadPermission(HeartRateRecord::class) in granted
        val hasSteps = HealthPermission.getReadPermission(StepsRecord::class) in granted
        val hasBp = HealthPermission.getReadPermission(BloodPressureRecord::class) in granted
        val hasWeight = HealthPermission.getReadPermission(WeightRecord::class) in granted
        val hasHeight = HealthPermission.getReadPermission(HeightRecord::class) in granted

        // ---- Heart rate: today only ----
        val avgHr: Double? = if (hasHr) {
            try {
                val beats = client.readRecords(ReadRecordsRequest(HeartRateRecord::class, today))
                    .records.flatMap { it.samples }.map { it.beatsPerMinute }
                beats.takeIf { it.isNotEmpty() }?.average()
            } catch (e: Exception) {
                failures.add("heart_rate"); null
            }
        } else null

        // ---- Steps: today only, aggregated (Health Connect handles multi-source merge/dedup) ----
        val steps: Long? = if (hasSteps) {
            try {
                client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), today))[StepsRecord.COUNT_TOTAL]
            } catch (e: Exception) {
                failures.add("steps"); null
            }
        } else null

        // ---- Weight / height: most recent within last 30 days ----
        // Note: Health Connect restricts reads to the last 30 days unless the app
        // additionally declares/holds history-read permission. If a user's last
        // weigh-in is older than that, this will legitimately come back null.
        val now = Instant.now()
        val last30d = TimeRangeFilter.between(now.minus(Duration.ofDays(30)), now)

        val weight: Double? = if (hasWeight) {
            try {
                client.readRecords(ReadRecordsRequest(WeightRecord::class, last30d))
                    .records.maxByOrNull { it.time }?.weight?.inKilograms
            } catch (e: Exception) {
                failures.add("weight"); null
            }
        } else null

        val height: Double? = if (hasHeight) {
            try {
                client.readRecords(ReadRecordsRequest(HeightRecord::class, last30d))
                    .records.maxByOrNull { it.time }?.height?.inMeters
            } catch (e: Exception) {
                failures.add("height"); null
            }
        } else null

        val bmi = if (weight != null && height != null && height > 0)
            weight / (height * height) else null

        // ---- Blood pressure: today only, latest reading ----
        val bp = if (hasBp) {
            try {
                client.readRecords(ReadRecordsRequest(BloodPressureRecord::class, today))
                    .records.maxByOrNull { it.time }
            } catch (e: Exception) {
                failures.add("blood_pressure"); null
            }
        } else null
        val sys = bp?.systolic?.inMillimetersOfMercury
        val dia = bp?.diastolic?.inMillimetersOfMercury

        // ---- Apply the same plausibility bounds used for manual entry ----
        // A bad sensor reading or a misbehaving third-party source app can write
        // garbage into Health Connect; don't let that silently feed the model.
        val safeHr = avgHr?.takeIf { it in 30.0..200.0 }
        val safeBmi = bmi?.takeIf { it in 10.0..60.0 }
        val safeSteps = steps?.takeIf { it in 0..100_000 }
        val safeSys = sys?.takeIf { it in 70.0..220.0 }
        val safeDia = dia?.takeIf { it in 40.0..140.0 && (sys == null || it < sys) }

        var filled = 0
        if (safeHr != null) filled++
        if (safeSteps != null) filled++
        if (safeBmi != null) filled++
        if (safeSys != null && safeDia != null) filled++

        return SyncResult(safeHr, safeSteps, safeBmi, safeSys, safeDia, filled, failures)
    }

    /**
     * Debug helper: reads raw step records for today and groups them by source app
     * (e.g. Samsung Health vs a wearable's own app), so you can see what each source
     * reported before Health Connect's internal merge/dedup produces the aggregate
     * total used above. Gate any UI entry point to this behind BuildConfig.DEBUG.
     */
    @JvmStatic
    suspend fun debugStepsBySource(client: HealthConnectClient): Map<String, Long> {
        val today = todayWindow()
        val raw = client.readRecords(ReadRecordsRequest(StepsRecord::class, today)).records
        return raw.groupBy { it.metadata.dataOrigin.packageName }
            .mapValues { (_, records) -> records.sumOf { it.count } }
    }
}