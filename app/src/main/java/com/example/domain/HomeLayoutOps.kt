package com.example.domain

/** Pure layout edits behind drag and drop, so they can be reasoned about (and tested) on their own. */
object HomeLayoutOps {

    private const val MAX_PAGE_INDEX = 5

    /** Moves an app, folder or widget to the target's place, or to the end of [page]. */
    fun moveItem(layout: HomeLayoutState, id: String, targetId: String?, page: Int): HomeLayoutState {
        val widget = layout.widgets.firstOrNull { it.id == id }
        if (widget != null) {
            val targetIndex = layout.widgets.indexOfFirst { it.id == targetId }
            val targetPage = layout.widgets.getOrNull(targetIndex)?.page ?: page.coerceIn(0, MAX_PAGE_INDEX)
            val widgets = layout.widgets.filterNot { it.id == id }.toMutableList()
            val insertAt = if (targetIndex >= 0) targetIndex.coerceAtMost(widgets.size) else widgets.size
            widgets.add(insertAt, widget.copy(page = targetPage))
            return layout.copy(widgets = widgets, pageCount = maxOf(layout.pageCount, targetPage + 1))
        }
        val placed = layout.homeApps.map { Triple(it.componentKey, it.page, it.position) } +
            layout.folders.map { Triple(it.id, it.page, it.position) }
        if (placed.none { it.first == id }) return layout
        val targetPage = placed.firstOrNull { it.first == targetId }?.second
            ?: page.coerceIn(0, MAX_PAGE_INDEX)
        val order = placed.filter { it.second == targetPage }.sortedBy { it.third }.map { it.first }
        val targetIndex = order.indexOf(targetId)
        val reordered = order.filterNot { it == id }.toMutableList()
        reordered.add(if (targetIndex >= 0) targetIndex.coerceAtMost(reordered.size) else reordered.size, id)
        val positions = reordered.withIndex().associate { it.value to it.index }
        return layout.copy(
            homeApps = layout.homeApps.map { slot ->
                positions[slot.componentKey]?.let { slot.copy(page = targetPage, position = it) } ?: slot
            },
            folders = layout.folders.map { folder ->
                positions[folder.id]?.let { folder.copy(page = targetPage, position = it) } ?: folder
            },
            pageCount = maxOf(layout.pageCount, targetPage + 1)
        )
    }

    /**
     * Drops an app into the dock at [targetKey]'s place. An app coming from the grid into a full
     * dock swaps with the icon it lands on.
     */
    fun moveToDock(
        layout: HomeLayoutState,
        key: String,
        targetKey: String?,
        installed: Set<String>,
        maxDock: Int
    ): HomeLayoutState {
        val dock = layout.dockApps.filter { it in installed }.toMutableList()
        val targetIndex = dock.indexOf(targetKey)
        val gridSlot = layout.homeApps.firstOrNull { it.componentKey == key }
        val gridWithoutKey = layout.homeApps.filterNot { it.componentKey == key }
        if (key in dock || dock.size < maxDock) {
            dock.remove(key)
            dock.add(if (targetIndex >= 0) targetIndex.coerceAtMost(dock.size) else dock.size, key)
            return layout.copy(dockApps = dock, homeApps = gridWithoutKey)
        }
        if (targetIndex < 0 || gridSlot == null) return layout
        val displaced = dock[targetIndex]
        dock[targetIndex] = key
        val others = gridWithoutKey.filterNot { it.componentKey == displaced }
        return layout.copy(dockApps = dock, homeApps = others + gridSlot.copy(componentKey = displaced))
    }

    /** Drags an app out of the dock onto the grid. */
    fun moveFromDock(layout: HomeLayoutState, key: String, targetId: String?, page: Int): HomeLayoutState {
        val undocked = layout.copy(dockApps = layout.dockApps.filterNot { it == key })
        return moveItem(addToPage(undocked, key, page), key, targetId, page)
    }

    /** Puts an app at the end of a page, unless it is already on the grid. */
    fun addToPage(layout: HomeLayoutState, key: String, page: Int): HomeLayoutState {
        if (layout.homeApps.any { it.componentKey == key }) return layout
        val target = page.coerceIn(0, MAX_PAGE_INDEX)
        val taken = layout.homeApps.filter { it.page == target }.map { it.position } +
            layout.folders.filter { it.page == target }.map { it.position }
        val slot = HomeAppSlot(key, target, (taken.maxOrNull() ?: -1) + 1)
        return layout.copy(
            homeApps = layout.homeApps + slot,
            pageCount = maxOf(layout.pageCount, target + 1)
        )
    }

    /** Places newly installed apps after the last icon. Full pages overflow on screen. */
    fun addNewApps(layout: HomeLayoutState, keys: List<String>): HomeLayoutState {
        val present = (layout.homeApps.map { it.componentKey } + layout.dockApps +
            layout.folders.flatMap { it.appKeys }).toSet()
        val lastPage = (layout.homeApps.map { it.page } + layout.folders.map { it.page }).maxOrNull() ?: 0
        return keys.filterNot { it in present }.fold(layout) { acc, key -> addToPage(acc, key, lastPage) }
    }
}
