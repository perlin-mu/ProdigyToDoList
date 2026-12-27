
package com.example.prodigytodolist

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.Switch
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    // Preferences
    private val prefs by lazy {
        getSharedPreferences("todo_tasks", MODE_PRIVATE)
    }

    private val settingsPrefs by lazy {
        getSharedPreferences("todo_settings", MODE_PRIVATE)
    }

    // UI elements
    private lateinit var edtTask: EditText
    private lateinit var btnAddTask: Button
    private lateinit var recyclerTasks: RecyclerView
    private lateinit var taskProgressBar: ProgressBar
    private lateinit var txtTaskProgress: TextView
    private lateinit var btnPickDate: Button
    private lateinit var btnPickTime: Button
    private lateinit var switchVoiceAssistant: Switch
    private lateinit var btnVoiceCommand: Button

    // Task data
    private val tasks = mutableListOf<Task>()
    private lateinit var taskAdapter: TaskAdapter

    private var nextTaskId = 1L
    private var selectedDate: Calendar? = null
    private var selectedReminderTime: Calendar? = null

    // Voice assistant
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    private val audioPermissionCode = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Connect UI
        edtTask = findViewById(R.id.edtTask)
        btnAddTask = findViewById(R.id.btnAddTask)
        recyclerTasks = findViewById(R.id.recyclerTasks)
        taskProgressBar = findViewById(R.id.taskProgressBar)
        txtTaskProgress = findViewById(R.id.txtTaskProgress)
        btnPickDate = findViewById(R.id.btnPickDate)
        btnPickTime = findViewById(R.id.btnPickTime)
        switchVoiceAssistant = findViewById(R.id.switchVoiceAssistant)
        btnVoiceCommand = findViewById(R.id.btnVoiceCommand)

        // Restore voice setting
        val voiceEnabled = settingsPrefs.getBoolean(
            "voice_enabled",
            true
        )

        switchVoiceAssistant.isChecked = voiceEnabled

        switchVoiceAssistant.setOnCheckedChangeListener { _, isChecked ->

            settingsPrefs.edit()
                .putBoolean("voice_enabled", isChecked)
                .apply()

            val message = if (isChecked) {
                "Voice Assistant enabled 🎤"
            } else {
                "Voice Assistant disabled 🔇"
            }

            Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT
            ).show()
        }

        // Setup task adapter
        taskAdapter = TaskAdapter(tasks) {
            sortTasks()
            saveTasks()
            updateProgress()
        }

        recyclerTasks.layoutManager = LinearLayoutManager(this)
        recyclerTasks.adapter = taskAdapter

        // Load saved tasks
        loadTasks()
        updateProgress()

        // Task button
        btnAddTask.setOnClickListener {
            addTask()
        }

        // Date picker
        btnPickDate.setOnClickListener {
            showDatePicker()
        }

        // Time picker
        btnPickTime.setOnClickListener {
            showTimePicker()
        }

        // Setup voice assistant
        setupTextToSpeech()
        setupSpeechRecognition()

        btnVoiceCommand.setOnClickListener {
            startVoiceListening()
        }

        requestNotificationPermission()
    }

    // ------------------------------------------------
    // ADD TASK
    // ------------------------------------------------

    private fun addTask(): Boolean {

        val taskName = edtTask.text.toString().trim()

        if (taskName.isEmpty()) {
            Toast.makeText(
                this,
                "Please enter a task",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }

        // Date and time are optional, but must be selected together.
        val reminderTime: Long? = when {

            selectedDate == null &&
                    selectedReminderTime == null -> {
                null
            }

            selectedDate != null &&
                    selectedReminderTime != null -> {

                val reminderCalendar = Calendar.getInstance()

                reminderCalendar.set(
                    Calendar.YEAR,
                    selectedDate!!.get(Calendar.YEAR)
                )

                reminderCalendar.set(
                    Calendar.MONTH,
                    selectedDate!!.get(Calendar.MONTH)
                )

                reminderCalendar.set(
                    Calendar.DAY_OF_MONTH,
                    selectedDate!!.get(Calendar.DAY_OF_MONTH)
                )

                reminderCalendar.set(
                    Calendar.HOUR_OF_DAY,
                    selectedReminderTime!!.get(Calendar.HOUR_OF_DAY)
                )

                reminderCalendar.set(
                    Calendar.MINUTE,
                    selectedReminderTime!!.get(Calendar.MINUTE)
                )

                reminderCalendar.set(Calendar.SECOND, 0)
                reminderCalendar.set(Calendar.MILLISECOND, 0)

                val selectedTime = reminderCalendar.timeInMillis

                if (selectedTime <= System.currentTimeMillis()) {
                    Toast.makeText(
                        this,
                        "Please select a future date and time",
                        Toast.LENGTH_SHORT
                    ).show()
                    return false
                }

                selectedTime
            }

            else -> {
                Toast.makeText(
                    this,
                    "Choose both date and time, or leave both blank",
                    Toast.LENGTH_LONG
                ).show()
                return false
            }
        }

        val task = Task(
            id = nextTaskId++,
            title = taskName,
            isCompleted = false,
            reminderAtMillis = reminderTime
        )

        tasks.add(task)

        // Schedule reminders only when a reminder exists.
        if (reminderTime != null) {
            ReminderScheduler.schedule(this, task)
        }

        sortTasks()
        saveTasks()
        updateProgress()

        edtTask.text.clear()

        selectedDate = null
        selectedReminderTime = null

        btnPickDate.text = "Choose Date"
        btnPickTime.text = "Choose Time"

        val message = if (reminderTime != null) {
            "Task and reminder saved!"
        } else {
            "Task saved without reminder!"
        }

        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()

        return true
    }

    // ------------------------------------------------
    // SAVE TASKS
    // ------------------------------------------------

    private fun saveTasks() {

        val jsonArray = JSONArray()

        for (task in tasks) {

            val jsonObject = JSONObject()

            jsonObject.put("id", task.id)
            jsonObject.put("title", task.title)
            jsonObject.put("isCompleted", task.isCompleted)

            jsonObject.put(
                "reminderAtMillis",
                task.reminderAtMillis ?: JSONObject.NULL
            )

            jsonArray.put(jsonObject)
        }

        prefs.edit()
            .putString("tasks", jsonArray.toString())
            .apply()
    }

    // ------------------------------------------------
    // LOAD TASKS
    // ------------------------------------------------

    private fun loadTasks() {

        val savedTasks = prefs.getString("tasks", null) ?: return

        try {

            val jsonArray = JSONArray(savedTasks)
            tasks.clear()

            for (i in 0 until jsonArray.length()) {

                val obj = jsonArray.getJSONObject(i)

                val reminder = if (
                    obj.isNull("reminderAtMillis")
                ) {
                    null
                } else {
                    obj.getLong("reminderAtMillis")
                }

                val savedTitle = obj.optString("title", "")

                if (savedTitle.isNotBlank()) {

                    tasks.add(
                        Task(
                            id = obj.getLong("id"),
                            title = savedTitle,
                            isCompleted = obj.optBoolean(
                                "isCompleted",
                                false
                            ),
                            reminderAtMillis = reminder
                        )
                    )
                }
            }

            nextTaskId =
                (tasks.maxOfOrNull { it.id } ?: 0L) + 1L

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Could not load saved tasks",
                Toast.LENGTH_SHORT
            ).show()
        }

        sortTasks()
    }

    // ------------------------------------------------
    // UPDATE PROGRESS
    // ------------------------------------------------

    private fun updateProgress() {

        val totalTasks = tasks.size
        val completedTasks = tasks.count { it.isCompleted }

        val percentage = if (totalTasks == 0) {
            0
        } else {
            (completedTasks * 100) / totalTasks
        }

        taskProgressBar.progress = percentage

        txtTaskProgress.text =
            "$completedTasks of $totalTasks tasks completed ($percentage%)"
    }

    // ------------------------------------------------
    // DATE PICKER
    // ------------------------------------------------

    private fun showDatePicker() {

        val calendar = selectedDate ?: Calendar.getInstance()

        val datePicker = DatePickerDialog(
            this,
            { _, year, month, day ->

                val date = Calendar.getInstance()

                date.set(year, month, day, 0, 0, 0)
                date.set(Calendar.MILLISECOND, 0)

                selectedDate = date

                btnPickDate.text = String.format(
                    Locale.getDefault(),
                    "%02d/%02d/%04d",
                    day,
                    month + 1,
                    year
                )
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        datePicker.datePicker.minDate = today.timeInMillis

        datePicker.show()
    }

    // ------------------------------------------------
    // TIME PICKER
    // ------------------------------------------------

    private fun showTimePicker() {

        val calendar =
            selectedReminderTime ?: Calendar.getInstance()

        TimePickerDialog(
            this,
            { _, hour, minute ->

                val time = Calendar.getInstance()

                time.set(Calendar.HOUR_OF_DAY, hour)
                time.set(Calendar.MINUTE, minute)

                selectedReminderTime = time

                val displayHour = when {
                    hour == 0 -> 12
                    hour > 12 -> hour - 12
                    else -> hour
                }

                val amPm = if (hour < 12) "AM" else "PM"

                btnPickTime.text = String.format(
                    Locale.getDefault(),
                    "%02d:%02d %s",
                    displayHour,
                    minute,
                    amPm
                )
            },
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            false
        ).show()
    }

    // ------------------------------------------------
    // NOTIFICATION PERMISSION
    // ------------------------------------------------

    private fun requestNotificationPermission() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }
    }

    // ------------------------------------------------
    // SORT TASKS
    // ------------------------------------------------

    private fun sortTasks() {

        tasks.sortWith(
            compareBy<Task> { it.isCompleted }
                .thenBy {
                    it.reminderAtMillis ?: Long.MAX_VALUE
                }
        )

        taskAdapter.refresh()
    }

    // ------------------------------------------------
    // TEXT TO SPEECH
    // ------------------------------------------------

    private fun setupTextToSpeech() {

        textToSpeech = TextToSpeech(this) { status ->

            if (status == TextToSpeech.SUCCESS) {

                val result = textToSpeech?.setLanguage(Locale.US)

                isTtsReady =
                    result != TextToSpeech.LANG_MISSING_DATA &&
                            result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    private fun speak(message: String) {

        if (
            isTtsReady &&
            settingsPrefs.getBoolean("voice_enabled", true)
        ) {
            textToSpeech?.speak(
                message,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "todo_voice_reply"
            )
        }
    }

    // ------------------------------------------------
    // SPEECH RECOGNITION
    // ------------------------------------------------

    private fun setupSpeechRecognition() {

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {

            Toast.makeText(
                this,
                "Speech recognition is not available on this device",
                Toast.LENGTH_LONG
            ).show()

            btnVoiceCommand.isEnabled = false
            return
        }

        speechRecognizer =
            SpeechRecognizer.createSpeechRecognizer(this)

        speechRecognizer?.setRecognitionListener(
            object : RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    btnVoiceCommand.text = "🎤 Listening..."
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    btnVoiceCommand.text = "Processing..."
                }

                override fun onError(error: Int) {

                    btnVoiceCommand.text = "🎤 Talk to me"

                    Toast.makeText(
                        this@MainActivity,
                        "Didn't catch that. Please try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                override fun onResults(results: Bundle?) {

                    btnVoiceCommand.text = "🎤 Talk to me"

                    val matches = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )

                    val spokenText = matches?.firstOrNull()

                    if (!spokenText.isNullOrBlank()) {
                        handleVoiceCommand(spokenText)
                    }
                }

                override fun onPartialResults(
                    partialResults: Bundle?
                ) {}

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?
                ) {}
            }
        )
    }

    // ------------------------------------------------
    // START LISTENING
    // ------------------------------------------------

    private fun startVoiceListening() {

        if (!settingsPrefs.getBoolean("voice_enabled", true)) {

            Toast.makeText(
                this,
                "Please enable Voice Assistant first",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {

            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                audioPermissionCode
            )

            return
        }

        val intent = Intent(
            RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        ).apply {

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                Locale.getDefault()
            )

            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Tell me what to do..."
            )

            putExtra(
                RecognizerIntent.EXTRA_MAX_RESULTS,
                1
            )
        }

        try {

            speechRecognizer?.startListening(intent)

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Could not start voice recognition",
                Toast.LENGTH_SHORT
            ).show()

            btnVoiceCommand.text = "🎤 Talk to me"
        }
    }

    // ------------------------------------------------
    // UNDERSTAND VOICE COMMANDS
    // ------------------------------------------------

    private fun handleVoiceCommand(spokenText: String) {

        val command = spokenText.trim()

        val lowerCommand =
            command.lowercase(Locale.getDefault())

        when {

            // ADD TASK
            lowerCommand.startsWith("add task") ||
                    lowerCommand.startsWith("create task") -> {

                val taskName = command.replaceFirst(
                    Regex(
                        "^(add task|create task)\\s*[:,-]?\\s*",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                ).trim()

                if (taskName.isNotBlank()) {

                    edtTask.setText(taskName)

                    val added = addTask()

                    if (added) {
                        speak(
                            "Your task has been added. Great job, bro!"
                        )
                    }

                } else {

                    speak("What task should I add?")
                }
            }

            // SHOW TASKS
            lowerCommand.contains("show my tasks") ||
                    lowerCommand.contains("show tasks") -> {

                recyclerTasks.smoothScrollToPosition(0)

                speak("Here are your tasks, bro!")
            }

            // CHECK PROGRESS
            lowerCommand.contains("progress") -> {

                val total = tasks.size
                val completed = tasks.count { it.isCompleted }

                val percentage = if (total == 0) {
                    0
                } else {
                    completed * 100 / total
                }

                speak(
                    "You completed $completed out of $total tasks. " +
                            "Your progress is $percentage percent. Keep going!"
                )
            }

            // UNKNOWN COMMAND
            else -> {

                speak(
                    "Sorry bro, I didn't understand. " +
                            "Try saying add task."
                )

                Toast.makeText(
                    this,
                    "You said: $command",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ------------------------------------------------

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == audioPermissionCode) {
            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                startVoiceListening()
            } else {
                Toast.makeText(
                    this,
                    "Microphone permission is required for voice commands.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // CLEANUP
    // ------------------------------------------------

    override fun onDestroy() {

        speechRecognizer?.destroy()
        speechRecognizer = null

        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null

        super.onDestroy()
    }
}
