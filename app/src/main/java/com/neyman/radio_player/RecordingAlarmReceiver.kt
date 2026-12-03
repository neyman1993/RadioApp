package com.neyman.radio_player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class RecordingAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                RecordingScheduler.rescheduleAll(context)
            }
            RecordingScheduler.ACTION_START_SCHEDULED_RECORD -> {
                val scheduleId = intent.getLongExtra("schedule_id", -1L)
                if (scheduleId == -1L) return
                AppLogger.log(context, "RecordingAlarmReceiver", "Alarm fired for scheduleId=$scheduleId")
                val svcIntent = Intent(context, PlaybackService::class.java).apply {
                    action = "SCHEDULED_RECORD_START"
                    putExtra("schedule_id", scheduleId)
                }
                ContextCompat.startForegroundService(context, svcIntent)
            }
        }
    }
}
