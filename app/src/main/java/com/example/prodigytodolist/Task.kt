package com.example.prodigytodolist

data class Task(
    val id: Long,
    val title: String,
    var isCompleted: Boolean = false,
    var reminderAtMillis: Long? = null
)
