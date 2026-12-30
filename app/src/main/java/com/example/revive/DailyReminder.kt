package com.example.revive

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal object DailyReminderScheduler {
    const val ACTION_DAILY_REMINDER = "com.example.revive.action.DAILY_REMINDER"

    private const val TAG = "DailyReminder"
    private const val PREFERENCES_NAME = "daily_reminder"
    private const val KEY_LAST_OPENED_DATE = "last_opened_date"
    private const val CHANNEL_ID = "daily_diary_reminder"
    private const val NOTIFICATION_ID = 1700
    private const val ALARM_REQUEST_CODE = 1700
    private const val REMINDER_HOUR = 17

    fun markAppOpened(context: Context) {
        preferences(context).edit {
            putString(KEY_LAST_OPENED_DATE, todayDateKey())
        }
    }

    fun scheduleNext(context: Context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val alarmManager = checkNotNull(context.getSystemService(AlarmManager::class.java)) {
            "AlarmManager service is unavailable."
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, DailyReminderReceiver::class.java).setAction(ACTION_DAILY_REMINDER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerTime = nextReminderTime(Calendar.getInstance())

        val exactAlarmAvailable = (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ||
            alarmManager.canScheduleExactAlarms()
        if (exactAlarmAvailable) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent,
                )
                return
            } catch (exception: SecurityException) {
                Log.w(TAG, "Exact alarm access unavailable; using an inexact alarm.", exception)
            }
        }

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
    }

    fun handleAlarm(context: Context) {
        try {
            val today = todayDateKey()
            val lastOpenedDate = preferences(context).getString(KEY_LAST_OPENED_DATE, null)
            if (shouldNotify(lastOpenedDate, today)) {
                postReminder(context)
            }
        } finally {
            scheduleNext(context)
        }
    }

    internal fun shouldNotify(lastOpenedDate: String?, today: String): Boolean =
        lastOpenedDate != today

    internal fun nextReminderTime(now: Calendar): Long {
        val nowMillis = now.timeInMillis
        return (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, REMINDER_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }

    private fun postReminder(context: Context) {
        createNotificationChannel(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.daily_reminder_message))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.daily_reminder_message)),
            )
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (exception: SecurityException) {
            Log.w(TAG, "Notification permission is no longer available.", exception)
        }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.daily_reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.daily_reminder_channel_description)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == DailyReminderScheduler.ACTION_DAILY_REMINDER) {
            DailyReminderScheduler.handleAlarm(context)
        } else {
            DailyReminderScheduler.scheduleNext(context)
        }
    }
}
