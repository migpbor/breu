package dev.migpbor.breu.core.module

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

/**
 * What the screen showed last of [values], in memory only, so that a module is drawn whole at once when its page comes
 * back. It is where the drawing starts and never an answer about the data: whoever shows it reads again and goes on with
 * what is true now. Create one per module and keep it.
 */
class LastKnown<T : Any>(private val values: Flow<T>) {
    /** The same as [value], for a part of the module beside the one that reads. Reads nothing by itself. */
    var last by mutableStateOf<T?>(null)
        private set

    /** Null until something was read. Reads only while the module is on screen, again each time it comes back. */
    @Composable
    fun value(): T? {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(this, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { values.collect { last = it } }
        }
        return last
    }
}

/** One [LastKnown] for each key, such as the number of a widget or how many books to read. */
class LastKnownByKey<K : Any, T : Any>(private val valuesOf: (K) -> Flow<T>) {
    private val known = mutableMapOf<K, LastKnown<T>>()

    operator fun get(key: K): LastKnown<T> = known.getOrPut(key) { LastKnown(valuesOf(key)) }
}

/** Keeps the place of a module that was never read, so that nothing below it moves when it is. */
@Composable
fun Loading(modifier: Modifier = Modifier) {
    val place = LocalPlaceHeight.current
    Spacer(
        modifier.layout { measurable, constraints ->
            val height = minOf(constraints.maxHeight, place?.invoke() ?: constraints.maxHeight)
            val space = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
            layout(space.width, space.height) { space.place(0, 0) }
        }
    )
}

/**
 * How tall, in pixels, the place of a module is that gets more room than that ([BreuModule.growsWhenOpen]), or null for
 * one that gets only its place. Read while measuring.
 */
internal val LocalPlaceHeight = staticCompositionLocalOf<(() -> Int)?> { null }

/**
 * How many times the user went Home since the app started. What a module keeps from a visit, such as the day that was
 * chosen in a calendar, ends when this is another number.
 */
val LocalTimesHome = compositionLocalOf { 0 }

/**
 * False on a page that is ready beside the one on screen, or below another screen. Its lifecycle is not started either,
 * so what is collected with it reads nothing. This is for what does not follow a lifecycle, such as a view.
 */
val LocalOnScreen = compositionLocalOf { true }
