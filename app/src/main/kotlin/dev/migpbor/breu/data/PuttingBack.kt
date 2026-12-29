package dev.migpbor.breu.data

/**
 * This list with [item] back where it was in the order [before]: right after the closest one above it that is still
 * here, or first when there is none.
 */
internal fun <T, K> List<T>.puttingBack(item: T, before: List<K>, key: (T) -> K): List<T> {
    val others = filter { key(it) != key(item) }
    val keys = others.map(key)
    val above = before.takeWhile { it != key(item) }.asReversed().firstOrNull { it in keys }
    return others.toMutableList().apply { add(if (above == null) 0 else keys.indexOf(above) + 1, item) }
}
