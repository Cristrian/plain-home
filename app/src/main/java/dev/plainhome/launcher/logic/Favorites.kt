package dev.plainhome.launcher.logic

fun normalizeFavoriteKeys(keys: List<String>): List<String> =
    keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

fun pinFavorite(keys: List<String>, component: String): List<String> {
    val normalized = normalizeFavoriteKeys(keys)
    if (component.isBlank() || component in normalized) return normalized
    return normalized + component
}

fun unpinFavorite(keys: List<String>, component: String): List<String> =
    normalizeFavoriteKeys(keys).filterNot { it == component }

fun moveFavorite(keys: List<String>, component: String, delta: Int): List<String> {
    val normalized = normalizeFavoriteKeys(keys)
    val index = normalized.indexOf(component)
    if (index < 0 || delta == 0) return normalized
    val target = index + delta
    if (target !in normalized.indices) return normalized
    val mutable = normalized.toMutableList()
    val item = mutable.removeAt(index)
    mutable.add(target, item)
    return mutable
}
