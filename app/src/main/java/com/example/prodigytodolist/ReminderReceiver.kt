
package com.example.prodigytodolist

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {

        val taskId = intent.getLongExtra("taskId", 0L)
        val taskTitle = intent.getStringExtra("taskTitle") ?: "Your task"
        val reminderType = intent.getIntExtra("reminderType", 1)

        val channelId = "todo_reminders"

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Task Reminders",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val title: String
        val message: String

        when (reminderType) {
            0 -> {
                title = "Upcoming Task 🔔"
                message = "$taskTitle is due in 10 minutes."
            }

            1 -> {
                title = "Task Time! ⏰"
                message = "It's time to complete: $taskTitle"
            }

            else -> {
                title = "Task Overdue! ⚠️"
                message = "$taskTitle is overdue. Have you completed it?"
            }
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify((taskId * 10 + reminderType).toInt(), notification)
    }
}
