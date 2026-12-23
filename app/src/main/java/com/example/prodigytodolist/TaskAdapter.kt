
package com.example.prodigytodolist

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TaskAdapter(
    private val tasks: MutableList<Task>,
    private val onTasksChanged: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class DisplayItem {
        data class Header(val title: String) : DisplayItem()
        data class TaskItem(val task: Task) : DisplayItem()
    }

    private val displayItems = mutableListOf<DisplayItem>()

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_TASK = 1
    }

    init {
        refresh()
    }

    fun refresh() {
        displayItems.clear()

        val pendingTasks = tasks.filter { !it.isCompleted }
        val completedTasks = tasks.filter { it.isCompleted }

        val sections = linkedMapOf<String, List<Task>>()

        val labels = listOf(
            "Overdue",
            "Today",
            "Tomorrow",
            "Upcoming",
            "No Reminder"
        )

        for (label in labels) {
            val matchingTasks = pendingTasks.filter {
                getSection(it) == label
            }

            if (matchingTasks.isNotEmpty()) {
                sections[label] = matchingTasks
            }
        }

        for ((title, sectionTasks) in sections) {
            displayItems.add(DisplayItem.Header(title))

            sectionTasks.forEach {
                displayItems.add(DisplayItem.TaskItem(it))
            }
        }

        if (completedTasks.isNotEmpty()) {
            displayItems.add(DisplayItem.Header("Completed"))

            completedTasks.forEach {
                displayItems.add(DisplayItem.TaskItem(it))
            }
        }

        notifyDataSetChanged()
    }

    private fun getSection(task: Task): String {
        val time = task.reminderAtMillis ?: return "No Reminder"

        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val taskDate = Calendar.getInstance().apply {
            timeInMillis = time
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val difference =
            (taskDate.timeInMillis - today.timeInMillis) /
                    (24 * 60 * 60 * 1000L)

        return when {
            difference < 0 -> "Overdue"
            difference == 0L -> "Today"
            difference == 1L -> "Tomorrow"
            else -> "Upcoming"
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when (displayItems[position]) {
            is DisplayItem.Header -> TYPE_HEADER
            is DisplayItem.TaskItem -> TYPE_TASK
        }
    }

    class HeaderViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {
        val title: TextView =
            view.findViewById(R.id.txtSectionTitle)
    }

    class TaskViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {
        val chkTask: CheckBox =
            view.findViewById(R.id.chkTask)

        val txtTaskDateTime: TextView =
            view.findViewById(R.id.txtTaskDateTime)

        val btnDelete: Button =
            view.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RecyclerView.ViewHolder {

        val layout = if (viewType == TYPE_HEADER) {
            R.layout.item_task_header
        } else {
            R.layout.item_task
        }

        val view = LayoutInflater.from(parent.context)
            .inflate(layout, parent, false)

        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(view)
        } else {
            TaskViewHolder(view)
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int
    ) {
        when (val item = displayItems[position]) {

            is DisplayItem.Header -> {
                (holder as HeaderViewHolder).title.text = item.title
            }

            is DisplayItem.TaskItem -> {
                val task = item.task
                val taskHolder = holder as TaskViewHolder

                // Display the actual saved task name
                taskHolder.chkTask.text = task.title

                // Restore the completion status
                taskHolder.chkTask.isChecked = task.isCompleted

                // Display the actual reminder date and time
                taskHolder.txtTaskDateTime.text =
                    task.reminderAtMillis?.let {
                        SimpleDateFormat(
                            "dd MMM yyyy • h:mm a",
                            Locale.getDefault()
                        ).format(Date(it))
                    } ?: "No reminder set"

                taskHolder.chkTask.setOnCheckedChangeListener { _, checked ->

                    task.isCompleted = checked

                    if (checked) {
                        // Completed task: cancel all reminders
                        ReminderScheduler.cancel(
                            taskHolder.itemView.context,
                            task
                        )
                    } else {
                        // Task reopened: schedule reminders again
                        ReminderScheduler.schedule(
                            taskHolder.itemView.context,
                            task
                        )
                    }

                    onTasksChanged()
                }

                taskHolder.btnDelete.setOnClickListener {

                    // Cancel reminders before deleting
                    ReminderScheduler.cancel(
                        taskHolder.itemView.context,
                        task
                    )

                    tasks.remove(task)
                    onTasksChanged()
                }
            }
        }
    }

    override fun getItemCount(): Int = displayItems.size
}
