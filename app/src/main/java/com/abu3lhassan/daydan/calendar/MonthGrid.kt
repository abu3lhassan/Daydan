package com.abu3lhassan.daydan.calendar

import java.time.DayOfWeek
import java.time.LocalDate

data class GridDay(val hijriDay: Int, val date: LocalDate)

data class MonthGrid(
    val year: Int,
    val month: Int,
    val estimated: Boolean,
    /** null = empty cell before day 1 or after the last day; always a multiple of 7 */
    val cells: List<GridDay?>,
) {
    val days get() = cells.filterNotNull()
}

object MonthGrids {
    fun build(engine: HijriEngine, year: Int, month: Int, firstDayOfWeek: DayOfWeek): MonthGrid {
        val start = engine.startOf(year, month)
        val length = engine.monthLength(year, month)
        val lead = (start.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
        val cells = ArrayList<GridDay?>()
        repeat(lead) { cells.add(null) }
        for (d in 1..length) cells.add(GridDay(d, start.plusDays((d - 1).toLong())))
        while (cells.size % 7 != 0) cells.add(null)
        return MonthGrid(year, month, engine.isEstimated(year, month), cells)
    }

    /** Dates in [grid] that carry at least one item from any source. */
    fun dots(grid: MonthGrid, vararg sources: Set<LocalDate>): Set<LocalDate> {
        val all = sources.fold(emptySet<LocalDate>()) { acc, s -> acc + s }
        return grid.days.map { it.date }.filter { it in all }.toSet()
    }
}
