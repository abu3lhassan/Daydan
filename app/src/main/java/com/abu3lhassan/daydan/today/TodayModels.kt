package com.abu3lhassan.daydan.today

import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.tasks.Task
import java.time.LocalDate
import java.time.LocalTime

enum class TodayKind { OVERDUE_TASK, ALL_DAY, REMINDER, INVITATION, CALENDAR_EVENT, TASK_DUE }

data class TodayItem(
    val kind: TodayKind,
    val id: String,
    val title: String,
    /** null = no time (tasks, all-day items) */
    val time: LocalTime?,
    /** for overdue tasks: their due date */
    val date: LocalDate? = null,
    /** calendar colour for Google Calendar items */
    val color: Int? = null,
)

object TodayAggregate {
    /**
     * Today's list: overdue tasks first (oldest first), then all-day calendar items,
     * then everything with a time in time order, then tasks due today.
     */
    fun build(
        today: LocalDate,
        tasks: List<Task>,
        timed: List<TodayItem>,
        allDay: List<TodayItem> = emptyList(),
    ): List<TodayItem> {
        val open = tasks.filter { !it.done }
        val overdue = open.filter { it.dueDate != null && it.dueDate.isBefore(today) }
            .sortedBy { it.dueDate }
            .map { TodayItem(TodayKind.OVERDUE_TASK, it.id, it.title, null, it.dueDate) }
        val due = open.filter { it.dueDate == today }
            .sortedBy { it.createdAt }
            .map { TodayItem(TodayKind.TASK_DUE, it.id, it.title, null, it.dueDate) }
        val byTime = timed.sortedWith(compareBy({ it.time ?: LocalTime.MAX }, { it.title }))
        return overdue + allDay + byTime + due
    }

    fun pinned(notes: List<Note>): List<Note> = notes.filter { it.pinned }.sortedByDescending { it.updatedAt }
}
