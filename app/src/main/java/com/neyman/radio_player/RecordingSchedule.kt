package com.neyman.radio_player

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class RecordingSchedule(
    val id: Long,
    val stationName: String,
    val stationUrl: String,
    val stationCountry: String = "",
    val triggerTimeMillis: Long,
    val durationMinutes: Int = 30,
    val repeatMode: String = "once", // "once" or "daily"
    val withSound: Boolean = false,
    val postAction: String = "keep", // "keep", "stop_playback", "close_app"
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("stationName", stationName)
        put("stationUrl", stationUrl)
        put("stationCountry", stationCountry)
        put("triggerTimeMillis", triggerTimeMillis)
        put("durationMinutes", durationMinutes)
        put("repeatMode", repeatMode)
        put("withSound", withSound)
        put("postAction", postAction)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(j: JSONObject): RecordingSchedule {
            return RecordingSchedule(
                id = j.optLong("id", System.currentTimeMillis()),
                stationName = j.optString("stationName", ""),
                stationUrl = j.optString("stationUrl", ""),
                stationCountry = j.optString("stationCountry", ""),
                triggerTimeMillis = j.optLong("triggerTimeMillis", 0L),
                durationMinutes = j.optInt("durationMinutes", 30),
                repeatMode = j.optString("repeatMode", "once"),
                withSound = j.optBoolean("withSound", false),
                postAction = j.optString("postAction", "keep"),
                enabled = j.optBoolean("enabled", true)
            )
        }
    }
}

object RecordingScheduler {
    const val ACTION_START_SCHEDULED_RECORD = "com.neyman.radio.ACTION_START_SCHEDULED_RECORD"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleAlarm(context: Context, schedule: RecordingSchedule) {
        if (!schedule.enabled || schedule.triggerTimeMillis <= System.currentTimeMillis()) {
            cancelAlarm(context, schedule.id)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, RecordingAlarmReceiver::class.java).apply {
            action = ACTION_START_SCHEDULED_RECORD
            putExtra("schedule_id", schedule.id)
        }
        val requestCode = (schedule.id % Int.MAX_VALUE).toInt()
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, schedule.triggerTimeMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, schedule.triggerTimeMillis, pi)
            }
            AppLogger.log(context, "RecordingScheduler", "Alarm set for id=${schedule.id} at ${schedule.triggerTimeMillis}, station=${schedule.stationName}")
        } catch (e: Exception) {
            AppLogger.log(context, "RecordingScheduler", "Failed to schedule alarm: ${e.message}")
        }
    }

    fun cancelAlarm(context: Context, scheduleId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, RecordingAlarmReceiver::class.java).apply {
            action = ACTION_START_SCHEDULED_RECORD
            putExtra("schedule_id", scheduleId)
        }
        val requestCode = (scheduleId % Int.MAX_VALUE).toInt()
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun computeNextDailyTrigger(previousTriggerMillis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = previousTriggerMillis }
        val now = System.currentTimeMillis()
        while (cal.timeInMillis <= now + 5000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun rescheduleAll(context: Context) {
        val settings = SettingsManager(context)
        val list = settings.loadRecordingSchedules()
        var changed = false
        val updated = list.map { sch ->
            if (!sch.enabled) {
                sch
            } else if (sch.triggerTimeMillis <= System.currentTimeMillis()) {
                if (sch.repeatMode == "daily") {
                    val nextTime = computeNextDailyTrigger(sch.triggerTimeMillis)
                    val newSch = sch.copy(triggerTimeMillis = nextTime)
                    scheduleAlarm(context, newSch)
                    changed = true
                    newSch
                } else {
                    changed = true
                    sch.copy(enabled = false)
                }
            } else {
                scheduleAlarm(context, sch)
                sch
            }
        }
        if (changed) {
            settings.saveRecordingSchedules(updated)
        }
    }
}
