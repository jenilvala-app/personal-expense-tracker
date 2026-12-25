package com.jenil.expensetracker

import com.jenil.expensetracker.domain.AppRoute
import com.jenil.expensetracker.domain.MainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigationTest {
    @Test
    fun mainTabsMatchDesignOrder() {
        assertEquals(
            listOf("Home", "History", "Reports", "Settings"),
            MainTab.entries.map { it.label },
        )
    }

    @Test
    fun addAndEditRoutesAreDistinct() {
        assertNotEquals(AppRoute.AddEditEntry(entryId = null), AppRoute.AddEditEntry(entryId = "123"))
    }
}
