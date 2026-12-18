package dev.plainhome.launcher.logic

import dev.plainhome.launcher.model.AppEntry
import dev.plainhome.launcher.model.AppListEntry
import dev.plainhome.launcher.model.AppRow
import dev.plainhome.launcher.model.AppSections
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

fun mapApps(apps: List<AppEntry>, favoriteKeys: List<String>, query: String): AppSections {
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    val ordered = apps.sortedWith { left, right ->
        val byLabel = collator.compare(left.label, right.label)
        if (byLabel != 0) byLabel else left.component.compareTo(right.component)
    }
    val duplicateLabels = ordered
        .groupingBy { normalizeForSearch(it.label) }
        .eachCount()
        .filterValues { it > 1 }
        .keys
    val byComponent = ordered.associateBy { it.component }

    fun row(entry: AppEntry, pinned: Boolean) = AppRow(
        component = entry.component,
        label = entry.label,
        packageName = entry.packageName,
        activityName = entry.activityName,
        showPackage = normalizeForSearch(entry.label) in duplicateLabels,
        pinned = pinned,
    )

    val pinnedKeys = normalizeFavoriteKeys(favoriteKeys)
    val favorites = pinnedKeys.mapNotNull { key -> byComponent[key]?.let { row(it, pinned = true) } }
    val pinnedSet = favorites.map { it.component }.toSet()
    val needle = normalizeForSearch(query.trim())
    val searching = needle.isNotEmpty()
    val pool = if (searching) {
        ordered.filter { app ->
            normalizeForSearch(app.label).contains(needle) ||
                normalizeForSearch(app.packageName).contains(needle)
        }
    } else {
        ordered.filter { it.component !in pinnedSet }
    }

    val entries = mutableListOf<AppListEntry>()
    var lastLetter: String? = null
    for (entry in pool) {
        val letter = sectionLetter(entry.label)
        if (letter != lastLetter) {
            entries += AppListEntry.Letter(letter)
            lastLetter = letter
        }
        entries += AppListEntry.App(row(entry, pinned = entry.component in pinnedSet))
    }

    return AppSections(
        searching = searching,
        favorites = if (searching) emptyList() else favorites,
        entries = entries,
        emptyBecauseNoApps = ordered.isEmpty(),
        emptyBecauseNoMatches = searching && pool.isEmpty() && ordered.isNotEmpty(),
        everyAppPinned = !searching && ordered.isNotEmpty() && pool.isEmpty(),
    )
}

fun sectionLetter(label: String): String {
    val character = label.trim().firstOrNull() ?: return "#"
    return if (character.isLetter()) character.uppercase(Locale.getDefault()) else "#"
}

fun normalizeForSearch(value: String): String {
    val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
    return decomposed.replace(MARKS, "").lowercase(Locale.getDefault())
}

private val MARKS = "\\p{M}+".toRegex()
