package org.avmedia.gshockGoogleSync.h5600

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.avmedia.gshockapi.io.H5600HealthDecoder
import org.avmedia.gshockapi.io.H5600LifeLog
import org.avmedia.gshockapi.model.WorkoutSession
import org.avmedia.smartsync.plugin.api.Capability
import org.avmedia.smartsync.plugin.api.DataKind
import org.avmedia.smartsync.plugin.api.DayRecord
import org.avmedia.smartsync.plugin.api.Delivered
import org.avmedia.smartsync.plugin.api.Delivery
import org.avmedia.smartsync.plugin.api.FailReason
import org.avmedia.smartsync.plugin.api.HeartRateSample
import org.avmedia.smartsync.plugin.api.HistoryRange
import org.avmedia.smartsync.plugin.api.HistoryRecord
import org.avmedia.smartsync.plugin.api.HourRecord
import org.avmedia.smartsync.plugin.api.NightRecord
import org.avmedia.smartsync.plugin.api.PairedWatch
import org.avmedia.smartsync.plugin.api.PluginApi
import org.avmedia.smartsync.plugin.api.PluginHost
import org.avmedia.smartsync.plugin.api.PluginNeeds
import org.avmedia.smartsync.plugin.api.PluginResult
import org.avmedia.smartsync.plugin.api.PluginStatus
import org.avmedia.smartsync.plugin.api.PluginStorage
import org.avmedia.smartsync.plugin.api.SettingInfo
import org.avmedia.smartsync.plugin.api.SettingsSnapshot
import org.avmedia.smartsync.plugin.api.SleepStage
import org.avmedia.smartsync.plugin.api.ValueInfo
import org.avmedia.smartsync.plugin.api.WatchCommand
import org.avmedia.smartsync.plugin.api.WatchEvent
import org.avmedia.smartsync.plugin.api.WatchId
import org.avmedia.smartsync.plugin.api.WatchNotification
import org.avmedia.smartsync.plugin.api.WatchValues
import org.avmedia.smartsync.plugin.api.WorkoutRecord
import org.avmedia.smartsync.plugin.healthconnect.HealthConnectPlugin
import org.json.JSONObject
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Health Connect for the DW-H5600, through ExcuseMi's Health Connect plugin (smartsync-plugins, the same one upstream
 * uses), run by a small host of our own instead of upstream's plugin system. The host serves the plugin what this app
 * already keeps: hourly steps ([H5600Steps]), nights ([H5600Sleep]), workouts ([H5600Workouts]), plus heart rate and
 * resting heart rate kept here from each LifeLog read. Off until turned on in Settings; the plugin only writes.
 */
object HealthConnectBridge {
    private const val PREFS = "health_connect_plugin"
    private const val KEY_ENABLED = "enabled"
    private const val HR_PREFS = "h5600_heart_rate" // "hr": {"<epoch minute UTC>": bpm}, "rest": {"yyyy-MM-dd": bpm}
    private const val KEEP_DAYS = 8L

    /** What a LifeLog read hands over: the last [KEEP_DAYS] days, every kind the plugin may write. */
    private val READ_KINDS: Set<DataKind<*>> = setOf(DataKind.Hours, DataKind.HeartRate, DataKind.Days, DataKind.Nights, DataKind.Workouts)

    val WATCH = WatchId("dw-h5600")
    private const val WATCH_NAME = "CASIO DW-H5600"
    val CAPABILITIES = setOf(
        Capability.ALWAYS_CONNECTED, Capability.STEPS, Capability.HEALTH_LOG, Capability.HEART_RATE,
        Capability.SLEEP, Capability.WORKOUTS,
    )

    val plugin = HealthConnectPlugin()

    /** The write permissions for the record types this watch fills (no blood oxygen on the DW-H5600). */
    val PERMISSIONS: Set<String> get() = org.avmedia.smartsync.plugin.healthconnect.HealthConnectSink.permissions(
        org.avmedia.smartsync.plugin.healthconnect.RecordType.offeredBy(CAPABILITIES),
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    @Volatile private var host: Host? = null

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    /** App start: activates the plugin when it was left on. */
    fun init(context: Context) {
        if (isEnabled(context)) scope.launch { activate(context.applicationContext) }
    }

    /** The Settings switch. Turning it on writes what is already stored once the permissions are there. */
    suspend fun setEnabled(context: Context, on: Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) {
            activate(app)
            writeStored(app)
        } else {
            lock.withLock {
                if (host != null) runCatching { plugin.deactivate() }
                host = null
            }
        }
    }

    private suspend fun activate(app: Context) = lock.withLock {
        if (host != null) return@withLock
        val h = Host(app)
        runCatching { plugin.activate(h) }
            .onSuccess { host = h; Timber.i("Health Connect plugin on") }
            .onFailure { Timber.e(it, "Health Connect plugin did not start") }
    }

    /** Hands the plugin everything stored for the last days (after a permission grant, or "Write now"). */
    suspend fun writeStored(context: Context) {
        if (!isEnabled(context)) return
        activate(context.applicationContext)
        val now = LocalDateTime.now()
        deliver(WatchEvent.HealthRead(WATCH, HistoryRange(now.minusDays(KEEP_DAYS), now.plusMinutes(1)), READ_KINDS))
    }

    /** After each LifeLog read ([H5600Steps.merge]): keeps its heart rate, then lets the plugin write. */
    fun onLifeLog(context: Context, r: H5600LifeLog.Result) {
        runCatching { storeHeartRate(context, r) }.onFailure { Timber.e(it, "Heart rate not stored") }
        if (!isEnabled(context)) return
        val app = context.applicationContext
        scope.launch { writeStored(app) }
    }

    /** After a workout was stored ([H5600Workouts]). */
    fun onWorkout(context: Context, session: WorkoutSession) {
        if (!isEnabled(context)) return
        val record = toRecord(session) ?: return
        val app = context.applicationContext
        scope.launch {
            activate(app)
            deliver(WatchEvent.WorkoutStored(WATCH, record))
        }
    }

    private suspend fun deliver(event: WatchEvent) {
        if (host == null) return
        runCatching { plugin.onEvent(event) }.onFailure { Timber.e(it, "Health Connect plugin failed on $event") }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---- Heart rate kept on the phone ----

    private const val FRAME_HEADER = 5 // type + int32 length, before the records
    private const val HR_RECORD = 4
    private const val MIN_BPM = 30
    private const val MAX_BPM = 220

    private fun body(frame: ByteArray?): ByteArray? =
        frame?.takeIf { it.size > FRAME_HEADER }?.copyOfRange(FRAME_HEADER, frame.size)

    /**
     * Pure. Section 0x52, one record per [H5600HealthDecoder.HR_SLOT_MINUTES] (2 min): newest first, record i starts i slots
     * before the header time rounded down to the slot (the rule of upstream's H5600HealthDecoder.heartRateSlots).
     * Returns epoch minute (UTC) to bpm.
     */
    fun heartRateSlots(frame: ByteArray?, headerUtc: LocalDateTime): Map<Long, Int> {
        val b = body(frame) ?: return emptyMap()
        val slot = H5600HealthDecoder.HR_SLOT_MINUTES
        val first = headerUtc.withSecond(0).withNano(0).minusMinutes(headerUtc.minute % slot)
        return (0 until b.size / HR_RECORD).mapNotNull { i ->
            val bpm = b[i * HR_RECORD].toInt() and 0xFF
            if (bpm !in MIN_BPM..MAX_BPM) return@mapNotNull null
            first.minusMinutes(slot * i).toEpochSecond(ZoneOffset.UTC) / 60 to bpm
        }.toMap()
    }

    private fun storeHeartRate(context: Context, r: H5600LifeLog.Result) {
        val p = context.getSharedPreferences(HR_PREFS, Context.MODE_PRIVATE)
        val hr = readMap(p.getString("hr", null))
        heartRateSlots(r.frames[0x52], r.headerTimeUtc).forEach { (m, bpm) -> hr[m.toString()] = bpm }
        val cutoff = r.headerTimeUtc.minusDays(KEEP_DAYS).toEpochSecond(ZoneOffset.UTC) / 60
        hr.keys.removeAll { (it.toLongOrNull() ?: 0) < cutoff }
        val rest = readMap(p.getString("rest", null))
        H5600HealthDecoder.closedDays(body(r.frames[0x63])).forEach { d ->
            d.heartRate?.restingBpm?.let { rest[d.date.toString()] = it }
        }
        rest.keys.removeAll { runCatching { LocalDate.parse(it) }.getOrNull()?.isBefore(LocalDate.now().minusDays(400)) ?: true }
        p.edit().putString("hr", JSONObject(hr as Map<*, *>).toString()).putString("rest", JSONObject(rest as Map<*, *>).toString()).apply()
    }

    private fun readMap(json: String?): MutableMap<String, Int> = runCatching {
        val o = JSONObject(json ?: "{}")
        o.keys().asSequence().associateWith { o.getInt(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    // ---- Our stores as the plugin's history records ----

    private fun local(utcEpochMinute: Long, zone: ZoneId): LocalDateTime =
        LocalDateTime.ofEpochSecond(utcEpochMinute * 60, 0, ZoneOffset.UTC).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime()

    private fun hours(context: Context, range: HistoryRange, zone: ZoneId): List<HourRecord> =
        H5600Steps.storedSlots(context)
            .entries.groupBy({ local(it.key, zone).withMinute(0) }, { it.value })
            .filterKeys { range.contains(it) }
            .map { (start, steps) -> HourRecord(start, steps = steps.sum()) }
            .sortedBy { it.start }

    private fun heartRate(context: Context, range: HistoryRange, zone: ZoneId): List<HeartRateSample> =
        readMap(context.getSharedPreferences(HR_PREFS, Context.MODE_PRIVATE).getString("hr", null))
            .mapNotNull { (k, bpm) -> k.toLongOrNull()?.let { HeartRateSample(local(it, zone), bpm) } }
            .filter { range.contains(it.time) }
            .sortedBy { it.time }

    private fun days(context: Context, range: HistoryRange): List<DayRecord> {
        val steps = H5600Steps.storedDays(context)
        val rest = readMap(context.getSharedPreferences(HR_PREFS, Context.MODE_PRIVATE).getString("rest", null))
        return (steps.keys + rest.keys).mapNotNull { k -> runCatching { LocalDate.parse(k) }.getOrNull() }
            .distinct()
            .filter { range.contains(it.atStartOfDay()) }
            .sorted()
            .map { d -> DayRecord(d, steps = steps[d.toString()], hrRest = rest[d.toString()]) }
    }

    private fun nights(context: Context, range: HistoryRange): List<NightRecord> =
        H5600Sleep.load(context).filter { range.contains(it.date.atStartOfDay()) }.map { n ->
            NightRecord(
                date = n.date, score = n.score, fellAsleep = n.fellAsleep, wokeUp = n.wokeUp, totalMin = n.totalMin,
                deepMin = n.deepMin, lightMin = n.lightMin, remMin = n.remMin, awakeMin = n.awakeMin,
                heartRate = n.heartRate, breathing = n.breathing,
                stages = n.stages.map { (t, s) -> SleepStage(t, s) },
                stagesConfirmed = false, // upstream: the 0x53 timeline is unconfirmed; only the session is written
            )
        }

    private fun workouts(context: Context, range: HistoryRange, zone: ZoneId): List<WorkoutRecord> =
        H5600Workouts.load(context).mapNotNull(::toRecord)
            .filter { range.contains(LocalDateTime.ofInstant(it.start, zone)) }

    fun toRecord(s: WorkoutSession): WorkoutRecord? {
        val start = s.startUtcMillis ?: return null
        return WorkoutRecord(
            id = "$start:${s.slot}",
            start = Instant.ofEpochMilli(start),
            end = s.endUtcMillis?.let(Instant::ofEpochMilli),
            sport = s.sport,
            sportName = s.sportName,
            totalSec = s.summary.totalSeconds,
            distance = s.summary.distance,
            kcal = s.summary.kcal,
            hrAvg = s.summary.hrAvg,
            hrMax = s.summary.hrMax,
            hrMin = s.summary.hrMin,
            ascent = s.summary.ascent,
            descent = s.summary.descent,
            unconfirmed = s.unconfirmed.keys + WorkoutRecord.DISTANCE,
        )
    }

    // ---- The host ----

    private class Store(context: Context, name: String) : PluginStorage {
        private val p = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        override fun get(key: String): String? = p.getString(key, null)
        override fun put(key: String, value: String) = p.edit().putString(key, value).apply()
        override fun delete(key: String) = p.edit().remove(key).apply()
        override fun putAll(values: Map<String, String?>) = p.edit().apply {
            values.forEach { (k, v) -> if (v == null) remove(k) else putString(k, v) }
        }.apply()
        override fun keys(): Set<String> = p.all.keys
    }

    private class Host(override val context: Context) : PluginHost {
        override val appVersion: String = org.avmedia.gshockGoogleSync.BuildConfig.VERSION_NAME
        override val apiVersion: String = PluginApi.VERSION

        override fun watches(): List<PairedWatch> =
            listOf(PairedWatch(WATCH, WATCH_NAME, CAPABILITIES, connected = connected() != null))

        override fun connected(): WatchId? =
            WATCH.takeIf { org.avmedia.gshockapi.WatchInfo.model == org.avmedia.gshockapi.WatchInfo.WatchModel.DW_H5600 }

        override fun current(): WatchId = WATCH

        override fun watchName(watch: WatchId): String? = WATCH_NAME.takeIf { watch == WATCH }

        override suspend fun notify(watch: WatchId, notification: WatchNotification, delivery: Delivery): PluginResult<Delivered> =
            PluginResult.Failed(FailReason.NOT_SUPPORTED, "This app runs only the Health Connect plugin")

        override suspend fun command(watch: WatchId, command: WatchCommand, delivery: Delivery): PluginResult<Delivered> =
            PluginResult.Failed(FailReason.NOT_SUPPORTED, "This app runs only the Health Connect plugin")

        override fun valueCatalog(): List<ValueInfo> = emptyList()
        override fun lastValues(watch: WatchId) = WatchValues(watch)
        override fun settings(watch: WatchId) = SettingsSnapshot(watch, emptyMap(), null)
        override fun settingCatalog(watch: WatchId): List<SettingInfo> = emptyList()

        @Suppress("UNCHECKED_CAST")
        override suspend fun <T : HistoryRecord> history(watch: WatchId, kind: DataKind<T>, range: HistoryRange): PluginResult<List<T>> {
            if (watch != WATCH) return PluginResult.Failed(FailReason.INVALID, "unknown watch")
            val zone = ZoneId.systemDefault()
            val list: List<HistoryRecord> = runCatching {
                when (kind) {
                    DataKind.Hours -> hours(context, range, zone)
                    DataKind.HeartRate -> heartRate(context, range, zone)
                    DataKind.Days -> days(context, range)
                    DataKind.Nights -> nights(context, range)
                    DataKind.Workouts -> workouts(context, range, zone)
                }
            }.getOrElse { return PluginResult.Failed(FailReason.INTERNAL, it.message ?: "read failed") }
            return PluginResult.Ok(list as List<T>)
        }

        override fun storage(): PluginStorage = Store(context, "plugin_${HealthConnectPlugin.ID}")
        override fun storage(watch: WatchId): PluginStorage = Store(context, "plugin_${HealthConnectPlugin.ID}_${watch.key}")

        override fun missingPermissions(): Set<String> = emptySet()
        override fun requestPermissions() = Unit // the Settings card asks
        override fun declareNeeds(needs: PluginNeeds) = Unit // LifeLog reads run anyway (Health tab, hourly)
        override fun status(status: PluginStatus) {
            Timber.i("Health Connect plugin status: ${status.text}")
        }
    }
}
