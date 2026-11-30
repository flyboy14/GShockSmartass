package org.avmedia.gshockGoogleSync.h5600

import android.content.Context
import org.avmedia.gshockapi.io.H5600LifeLog
import org.avmedia.gshockapi.io.H5600SleepDecoder
import org.avmedia.gshockapi.model.SleepNight
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * DW-H5600 sleep, kept on the phone: the watch sends each night once, inside the LifeLog sync
 * (0x5A nightly record, 55 bytes per night; 0x53 stage timeline, 2016 bytes per night), decoded with
 * upstream's [H5600SleepDecoder]. The nightly record was checked on the user's watch (night of
 * 2026-11-22: deep + light + REM = total). The stage timeline is stored but not shown yet (upstream:
 * unconfirmed). The watch only records sleep with heart-rate measurement on.
 */
object H5600Sleep {
    private const val FILE = "sleep.json"
    private const val FRAME_HEADER = 5 // type + int32 length, before the records

    data class Night(
        val date: LocalDate,
        val fellAsleep: LocalDateTime?,
        val wokeUp: LocalDateTime?,
        val totalMin: Int?,
        val deepMin: Int?,
        val lightMin: Int?,
        val remMin: Int?,
        val awakeMin: Int?,
        val score: Int?,
        val heartRate: Int?,
        val hrv: Int?,
        val breathing: Float?,
        /** Stage changes (time, "deep" / "light" / "rem" / "awake"); unconfirmed, not shown yet. */
        val stages: List<Pair<LocalDateTime, String>> = emptyList(),
    )

    private fun body(frame: ByteArray?): ByteArray? =
        frame?.takeIf { it.size > FRAME_HEADER }?.copyOfRange(FRAME_HEADER, frame.size)

    private fun fromDecoder(n: SleepNight) = Night(
        date = n.date, fellAsleep = n.fellAsleep, wokeUp = n.wokeUp, totalMin = n.totalSleepMinutes,
        deepMin = n.deepMinutes, lightMin = n.lightMinutes, remMin = n.remMinutes, awakeMin = n.awakeMinutes,
        score = n.sleepScore, heartRate = n.heartRateNight, hrv = n.heartRateVariability, breathing = n.breathingRate,
    )

    /** Pure: the nights in one sync's frames (empty "no data" nights left out). */
    fun decode(frames: Map<Int, ByteArray>): List<Night> {
        val data = runCatching { H5600SleepDecoder.decode(body(frames[0x53]), body(frames[0x5A])) }
            .onFailure { Timber.e(it, "Sleep decode failed") }.getOrNull() ?: return emptyList()
        val nights = data.nights.filter { !it.isEmpty }.map(::fromDecoder)
        val start = data.stagesStart ?: return nights
        val stages = data.stages.map { it.time to it.stage }
        // The timeline goes with the night whose sleep window holds its start (or the night of that date).
        return nights.map { n ->
            val holds = n.fellAsleep != null && n.wokeUp != null &&
                !start.isBefore(n.fellAsleep.minusHours(3)) && !start.isAfter(n.wokeUp)
            if (holds || (n.fellAsleep == null && n.date == start.toLocalDate())) n.copy(stages = stages) else n
        }
    }

    /** Called after every LifeLog sync: adds this sync's nights to the store. */
    fun merge(context: Context, r: H5600LifeLog.Result) {
        val new = decode(r.frames)
        if (new.isEmpty()) return
        save(context, (load(context).associateBy { it.date } + new.associateBy { it.date }).values)
        Timber.i("Sleep: stored ${new.map { it.date }}")
    }

    /** Nights on the phone, newest first. The first call also imports nightly records from the raw frame files. */
    fun load(context: Context): List<Night> {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) importSavedFrames(context)
        return runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList()).sortedByDescending { it.date }
    }

    /**
     * One-off: the nightly records (0x5A) in files/lifelog/ saved before sleep was decoded. Their stage
     * timelines (0x53) were cut by the old reassembly rule, so only the nightly records are taken.
     */
    private fun importSavedFrames(context: Context) {
        val nights = mutableMapOf<LocalDate, Night>()
        File(context.filesDir, "lifelog").listFiles()?.sortedBy { it.name }?.forEach { file ->
            runCatching {
                val hex = JSONObject(file.readText()).optString("5A", "")
                if (hex.isNotEmpty()) {
                    val frame = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                    decode(mapOf(0x5A to frame)).forEach { nights[it.date] = it }
                }
            }
        }
        save(context, nights.values)
        Timber.i("Sleep: imported ${nights.keys} from saved frames")
    }

    private fun save(context: Context, nights: Collection<Night>) {
        val a = JSONArray()
        nights.sortedBy { it.date }.forEach { a.put(toJson(it)) }
        File(context.filesDir, FILE).writeText(a.toString())
    }

    private fun toJson(n: Night) = JSONObject().apply {
        put("date", n.date.toString())
        n.fellAsleep?.let { put("fell", it.toString()) }
        n.wokeUp?.let { put("woke", it.toString()) }
        n.totalMin?.let { put("total", it) }
        n.deepMin?.let { put("deep", it) }
        n.lightMin?.let { put("light", it) }
        n.remMin?.let { put("rem", it) }
        n.awakeMin?.let { put("awake", it) }
        n.score?.let { put("score", it) }
        n.heartRate?.let { put("hr", it) }
        n.hrv?.let { put("hrv", it) }
        n.breathing?.let { put("breathing", it.toDouble()) }
        if (n.stages.isNotEmpty()) put("stages", JSONArray().apply {
            n.stages.forEach { (t, s) -> put(JSONArray().put(t.toString()).put(s)) }
        })
    }

    private fun fromJson(o: JSONObject): Night {
        fun int(k: String) = if (o.has(k)) o.getInt(k) else null
        fun time(k: String) = if (o.has(k)) LocalDateTime.parse(o.getString(k)) else null
        val st = o.optJSONArray("stages")
        return Night(
            date = LocalDate.parse(o.getString("date")), fellAsleep = time("fell"), wokeUp = time("woke"),
            totalMin = int("total"), deepMin = int("deep"), lightMin = int("light"), remMin = int("rem"),
            awakeMin = int("awake"), score = int("score"), heartRate = int("hr"), hrv = int("hrv"),
            breathing = if (o.has("breathing")) o.getDouble("breathing").toFloat() else null,
            stages = if (st == null) emptyList() else (0 until st.length()).map {
                val p = st.getJSONArray(it); LocalDateTime.parse(p.getString(0)) to p.getString(1)
            },
        )
    }
}
