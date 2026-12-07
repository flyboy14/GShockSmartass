package org.avmedia.gshockGoogleSync.h5600

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.avmedia.gshockapi.io.H5600WorkoutIO
import org.avmedia.gshockapi.model.WorkoutSession
import timber.log.Timber
import java.io.File

/**
 * DW-H5600 workouts, kept on the phone (files/workouts.json). Upstream's [H5600WorkoutIO] downloads
 * them (on connect when the watch says some are waiting, or when asked) and hands each one to the
 * sink installed here; without a sink it does not download at all, so nothing is lost before this
 * runs. A workout is identified by its start time and slot; a second download of it replaces it.
 */
object H5600Workouts {
    private const val FILE = "workouts.json"
    private val gson = Gson()
    private val lock = Any()

    /** Called once at app start. */
    fun install(context: Context) {
        val app = context.applicationContext
        H5600WorkoutIO.sink = { session ->
            runCatching { add(app, session) }
                .onFailure { Timber.e(it, "Workout not stored") }
                .onSuccess { HealthConnectBridge.onWorkout(app, session) }
                .isSuccess
        }
    }

    private fun key(s: WorkoutSession) = "${s.startUtcMillis}:${s.slot}"

    private fun add(context: Context, session: WorkoutSession) = synchronized(lock) {
        val all = load(context).associateBy(::key).toMutableMap()
        all[key(session)] = session
        File(context.filesDir, FILE).writeText(gson.toJson(all.values.toList()))
        Timber.i("Workout stored: ${session.sportName} ${session.startUtcMillis}")
    }

    /** Removes one workout from the phone (the watch has already handed it over; it is not sent again). */
    fun remove(context: Context, session: WorkoutSession) = synchronized(lock) {
        val left = load(context).filter { key(it) != key(session) }
        File(context.filesDir, FILE).writeText(gson.toJson(left))
        Timber.i("Workout removed: ${session.sportName} ${session.startUtcMillis}")
    }

    /** Workouts on the phone, newest first. */
    fun load(context: Context): List<WorkoutSession> = synchronized(lock) {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return emptyList()
        runCatching {
            gson.fromJson<List<WorkoutSession>>(f.readText(), object : TypeToken<List<WorkoutSession>>() {}.type)
        }.getOrNull().orEmpty().sortedByDescending { it.startUtcMillis ?: 0L }
    }

    /** Reads the watch's waiting workouts now (pull to refresh on the Activity tab). Returns a short status. */
    suspend fun readNow(): String {
        val r = runCatching { H5600WorkoutIO.download(userAsked = true) }
            .onFailure { Timber.e(it, "Workout read failed") }
        val res = r.getOrNull()
        return when {
            r.isFailure -> "Workout read failed"
            res == null -> "Workout read not started"
            res.error != null -> "Workout read: ${res.error}"
            res.downloaded == 0 -> "No new workouts on the watch"
            else -> "${res.downloaded} new workout(s)"
        }
    }
}
