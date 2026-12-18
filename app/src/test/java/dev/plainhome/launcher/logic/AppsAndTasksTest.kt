package dev.plainhome.launcher.logic

import dev.plainhome.launcher.model.AppEntry
import dev.plainhome.launcher.model.AppListEntry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsAndTasksTest {
    @Test
    fun favoritesKeepOrderAndTheFullListSkipsThemUntilSearch() {
        val firefox = app("org.mozilla.firefox/.App", "Firefox", "org.mozilla.firefox")
        val settings = app("com.android.settings/.Settings", "Settings", "com.android.settings")
        val phoneA = app("com.a/.P", "Phone", "com.a")
        val phoneB = app("com.b/.P", "Phone", "com.b")
        val sections = mapApps(
            apps = listOf(settings, phoneB, firefox, phoneA),
            favoriteKeys = listOf(firefox.component, "missing/.Gone", settings.component),
            query = "",
        )
        assertEquals(listOf("Firefox", "Settings"), sections.favorites.map { it.label })
        assertFalse(sections.favorites.first().showPackage)
        val listed = sections.entries.filterIsInstance<AppListEntry.App>().map { it.row }
        assertEquals(listOf("Phone", "Phone"), listed.map { it.label })
        assertTrue(listed.all { it.showPackage })
        assertTrue(sections.entries.first() is AppListEntry.Letter)
    }

    @Test
    fun searchMatchesNameOrPackageAndIgnoresAccents() {
        val naive = app("dev.notes/.Main", "Naïve Notes", "dev.notes")
        val found = mapApps(listOf(naive), emptyList(), "naive")
        assertTrue(found.searching)
        assertTrue(found.favorites.isEmpty())
        assertEquals("Naïve Notes", found.entries.filterIsInstance<AppListEntry.App>().single().row.label)

        val byPackage = mapApps(listOf(naive), emptyList(), "dev.notes")
        assertEquals(1, byPackage.entries.count { it is AppListEntry.App })
        val none = mapApps(listOf(naive), emptyList(), "calendar")
        assertTrue(none.emptyBecauseNoMatches)
    }

    @Test
    fun favoriteEditsNormalizeAndKeepUnknownKeysInPlace() {
        assertEquals(listOf("a", "b"), normalizeFavoriteKeys(listOf(" a ", "", "b", "a")))
        assertEquals(listOf("a", "b", "c"), pinFavorite(listOf("a", "b"), "c"))
        assertEquals(listOf("a", "b"), pinFavorite(listOf("a", "b"), "a"))
        assertEquals(listOf("a"), unpinFavorite(listOf("a", "b", " b "), "b"))
        assertEquals(listOf("b", "a", "c"), moveFavorite(listOf("a", "b", "c"), "a", 1))
        assertEquals(listOf("a", "b"), moveFavorite(listOf("a", "b"), "a", -1))
        assertEquals(listOf("a", "b"), moveFavorite(listOf("a", "b"), "missing", 1))
    }

    @Test
    fun taskProvidersPreferTheTasksOrgApiAndSkipProvidersThatCannotBeRead() {
        assertEquals("org.tasks.api", TASK_PROVIDERS.first().authority)
        assertEquals(TaskProviderKind.TASKS_ORG_API, TASK_PROVIDERS.first().kind)
        assertTrue(TASK_PROVIDERS.none { it.authority.contains("jtx") || it.authority.contains("google") })
        assertEquals(
            listOf("org.tasks.api", "org.tasks.opentasks", "foundation.e.tasks", "org.dmfs.tasks"),
            TASK_PROVIDERS.map { it.authority },
        )
    }

    @Test
    fun tasksOrgTodayQueryUsesAnExclusiveWindowAroundTheLocalDay() {
        val query = tasksOrgWindowQuery(LocalDate.of(2026, 12, 18), offset = 40, limit = 200)
        assertTrue(query.contains("due_after=2026-12-17"))
        assertTrue(query.contains("due_before=2026-12-20"))
        assertTrue(query.contains("completed=0"))
        assertTrue(query.contains("offset=40"))
        assertTrue(query.contains("limit=200"))
        assertFalse(query.contains("SELECT"))
        val overdue = tasksOrgOverdueQuery(offset = 0, limit = 200)
        assertTrue(overdue.contains("overdue=1"))
        assertTrue(overdue.contains("completed=0"))
    }

    private fun app(component: String, label: String, packageName: String) = AppEntry(
        component = component,
        label = label,
        packageName = packageName,
        activityName = component.substringAfter('/'),
    )
}
