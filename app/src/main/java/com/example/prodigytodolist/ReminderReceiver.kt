
package com.example.prodigytodolist

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {

        val pendingResult = goAsync()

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
        val spokenMessage: String

        when (reminderType) {

            0 -> {
                title = "Upcoming Task 🔔"
                message = "$taskTitle is due in 10 minutes."
                spokenMessage =
                    "Hey bro! Your task $taskTitle is coming up in 10 minutes. Get ready!"
            }

            1 -> {
                title = "Task Time! ⏰"
                message = "It's time to complete: $taskTitle"
                spokenMessage =
                    "Haa..! Bro, your task time has come! $taskTitle. Let's do it!"
            }

            else -> {
                title = "Task Overdue! ⚠️"
                message = "$taskTitle is overdue. Have you completed it?"
                spokenMessage =
                    "Brooo! Your task $taskTitle is waiting. Don't forget it!"
            }
        }

        // Show notification
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(message)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(
            (taskId * 10 + reminderType).toInt(),
            notification
        )

        val preferences = context.getSharedPreferences(
            "todo_settings",
            Context.MODE_PRIVATE
        )

        val voiceEnabled = preferences.getBoolean("voice_enabled", true)

        if (!voiceEnabled) {
            return
        }

        // Text-to-Speech setup
        val handler = Handler(Looper.getMainLooper())
        val completed = AtomicBoolean(false)

        val engineHolder = arrayOfNulls<TextToSpeech>(1)

        val timeoutRunnable = Runnable {
            if (completed.compareAndSet(false, true)) {
                engineHolder[0]?.shutdown()
                pendingResult.finish()
            }
        }

        fun finishReceiver() {
            if (completed.compareAndSet(false, true)) {
                handler.removeCallbacks(timeoutRunnable)
                engineHolder[0]?.shutdown()
                pendingResult.finish()
            }
        }

        // Safety timeout
        handler.postDelayed(timeoutRunnable, 20000)

        engineHolder[0] = TextToSpeech(
            context.applicationContext
        ) { status ->

            if (completed.get()) {
                return@TextToSpeech
            }

            val tts = engineHolder[0] ?: run {
                finishReceiver()
                return@TextToSpeech
            }

            if (status == TextToSpeech.SUCCESS) {

                var languageResult = tts.setLanguage(Locale.getDefault())

                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    languageResult = tts.setLanguage(Locale.US)
                }

                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    finishReceiver()
                    return@TextToSpeech
                }

                tts.setSpeechRate(0.95f)
                tts.setPitch(1.1f)

                tts.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {

                        override fun onStart(utteranceId: String?) {
                        }

                        override fun onDone(utteranceId: String?) {
                            finishReceiver()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            finishReceiver()
                        }
                    }
                )

                val result = tts.speak(
                    spokenMessage,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "task_reminder_voice"
                )

                if (result == TextToSpeech.ERROR) {
                    finishReceiver()
                }

            } else {
                finishReceiver()
            }
        }
    }
}
