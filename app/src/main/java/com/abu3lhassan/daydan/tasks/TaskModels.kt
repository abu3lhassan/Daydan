package com.abu3lhassan.daydan.tasks

import java.time.Instant
import java.time.LocalDate

data class Task(
    val id: String,
    val title: String,
    val done: Boolean,
    val dueDate: LocalDate?,
    val reminderId: String?,
    val createdAt: Instant,
    val doneAt: Instant?,
)

object Tasks {
    fun open(tasks: List<Task>) = tasks.filter { !it.done }
        .sortedWith(compareBy<Task>({ it.dueDate == null }, { it.dueDate }, { it.createdAt }))

    fun done(tasks: List<Task>) = tasks.filter { it.done }.sortedByDescending { it.doneAt }

    fun setDone(tasks: List<Task>, id: String, done: Boolean, now: Instant) =
        tasks.map { if (it.id == id) it.copy(done = done, doneAt = if (done) now else null) else it }

    fun clearDone(tasks: List<Task>) = tasks.filter { !it.done }
}
