
package com.example.prodigytodolist

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object ReminderScheduler {

    private const val TEN_MINUTES = 10 * 60 * 1000L
    private const val FIFTEEN_MINUTES = 15 * 60 * 1000L

    fun schedule(context: Context, task: Task) {

        val reminderTime = task.reminderAtMillis ?: return

        // 10 minutes before
        scheduleNotification(
            context,
            task,
            reminderTime - TEN_MINUTES,
            0
        )

        // At the selected time
        scheduleNotification(
            context,
            task,
            reminderTime,
            1
        )

        // 15 minutes after the selected time
        scheduleNotification(
            context,
            task,
            reminderTime + FIFTEEN_MINUTES,
            2
        )
    }

    private fun scheduleNotification(
        context: Context,
        task: Task,
        triggerTime: Long,
        reminderType: Int
    ) {

        if (triggerTime <= System.currentTimeMillis()) return

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("taskId", task.id)
            putExtra("taskTitle", task.title)
            putExtra("reminderType", reminderType)
        }

        val requestCode = (task.id * 10 + reminderType).toInt()

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            alarmManager.canScheduleExactAlarms()
        ) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }
    fun cancel(context: Context, task: Task) {
        for (reminderType in 0..2) {

            val requestCode =
                (task.id * 10 + reminderType).toInt()

            val intent = Intent(
                context,
                ReminderReceiver::class.java
            )

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or
                        PendingIntent.FLAG_IMMUTABLE
            )

            pendingIntent?.let {
                val alarmManager =
                    context.getSystemService(
                        Context.ALARM_SERVICE
                    ) as AlarmManager

                alarmManager.cancel(it)
                it.cancel()
            }
        }
    }
}
