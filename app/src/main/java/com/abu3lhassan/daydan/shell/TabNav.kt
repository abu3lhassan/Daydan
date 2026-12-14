package com.abu3lhassan.daydan.shell

enum class DaydanTab { Today, Prayer, Calendar, Countdowns, Notes, Places }

/**
 * Per-tab back stacks. Each tab keeps its own stack of routes; switching tabs never clears another tab.
 * Pure state (saved as strings), so it survives recreation and is unit-testable.
 */
data class TabNavState(
    val current: DaydanTab = DaydanTab.Today,
    val stacks: Map<DaydanTab, List<String>> = emptyMap(),
) {
    fun stack(tab: DaydanTab = current): List<String> = stacks[tab].orEmpty()
    val top: String? get() = stack().lastOrNull()

    /** Selecting the active tab pops it to its root; any other tab keeps its stack. */
    fun select(tab: DaydanTab): TabNavState =
        if (tab == current) copy(stacks = stacks - tab) else copy(current = tab)

    fun push(route: String): TabNavState = copy(stacks = stacks + (current to (stack() + route)))

    /** Back: pop the current tab, else go to Today, else nothing to do (null = let the system handle it). */
    fun back(): TabNavState? = when {
        stack().isNotEmpty() -> copy(stacks = (stacks + (current to stack().dropLast(1))).filterValues { it.isNotEmpty() })
        current != DaydanTab.Today -> copy(current = DaydanTab.Today)
        else -> null
    }

    fun encode(): String = buildString {
        append(current.name)
        DaydanTab.entries.forEach { t -> append('\n').append(t.name).append('\t').append(stack(t).joinToString("\t")) }
    }

    companion object {
        fun decode(text: String?): TabNavState {
            if (text.isNullOrBlank()) return TabNavState()
            val lines = text.split('\n')
            val current = DaydanTab.entries.firstOrNull { it.name == lines.first() } ?: DaydanTab.Today
            val stacks = lines.drop(1).mapNotNull { line ->
                val parts = line.split('\t')
                val tab = DaydanTab.entries.firstOrNull { it.name == parts.first() } ?: return@mapNotNull null
                tab to parts.drop(1).filter { it.isNotEmpty() }
            }.filter { it.second.isNotEmpty() }.toMap()
            return TabNavState(current, stacks)
        }
    }
}
