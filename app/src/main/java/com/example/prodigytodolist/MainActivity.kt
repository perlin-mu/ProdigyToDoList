
package com.example.prodigytodolist

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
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

    private val prefs by lazy {
        getSharedPreferences("todo_tasks", MODE_PRIVATE)
    }

    private lateinit var edtTask: EditText
    private lateinit var btnAddTask: Button
    private lateinit var recyclerTasks: RecyclerView
    private lateinit var taskProgressBar: ProgressBar
    private lateinit var txtTaskProgress: TextView
    private lateinit var btnPickDate: Button
    private lateinit var btnPickTime: Button

    private val tasks = mutableListOf<Task>()
    private lateinit var taskAdapter: TaskAdapter

    private var nextTaskId = 1L
    private var selectedDate: Calendar? = null
    private var selectedReminderTime: Calendar? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        edtTask = findViewById(R.id.edtTask)
        btnAddTask = findViewById(R.id.btnAddTask)
        recyclerTasks = findViewById(R.id.recyclerTasks)
        taskProgressBar = findViewById(R.id.taskProgressBar)
        txtTaskProgress = findViewById(R.id.txtTaskProgress)
        btnPickDate = findViewById(R.id.btnPickDate)
        btnPickTime = findViewById(R.id.btnPickTime)

        taskAdapter = TaskAdapter(tasks) {
            sortTasks()
            saveTasks()
            updateProgress()
        }

        recyclerTasks.layoutManager = LinearLayoutManager(this)
        recyclerTasks.adapter = taskAdapter

        loadTasks()
        updateProgress()

        btnAddTask.setOnClickListener {
            addTask()
        }

        btnPickDate.setOnClickListener {
            showDatePicker()
        }

        btnPickTime.setOnClickListener {
            showTimePicker()
        }

        requestNotificationPermission()
    }

    private fun addTask() {

        val taskName = edtTask.text.toString().trim()

        if (taskName.isEmpty()) {
            Toast.makeText(
                this,
                "Please enter a task",
                Toast.LENGTH_SHORT
            ).show()
            return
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
                    return
                }

                selectedTime
            }

            else -> {
                Toast.makeText(
                    this,
                    "Choose both date and time, or leave both blank",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        val task = Task(
            id = nextTaskId++,
            title = taskName,
            isCompleted = false,
            reminderAtMillis = reminderTime
        )

        tasks.add(task)

        // Schedule notifications only when a reminder exists.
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
    }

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

    private fun sortTasks() {

        tasks.sortWith(
            compareBy<Task> { it.isCompleted }
                .thenBy {
                    it.reminderAtMillis ?: Long.MAX_VALUE
                }
        )

        taskAdapter.refresh()
    }
}
