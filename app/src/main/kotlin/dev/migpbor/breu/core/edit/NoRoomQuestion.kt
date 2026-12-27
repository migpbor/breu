package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.Shrink
import dev.migpbor.breu.core.module.placing
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.core.module.shrinking
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A change that has no room yet. Nothing of it is saved until the user has made enough room. */
@Serializable
internal data class PendingPlacement(
    val placement: Placement,
    /** How tall the user let other modules become so far, by id. */
    val shrunk: Map<String, Int> = emptyMap()
) {
    fun applyTo(layout: Layout, registry: ModuleRegistry): Layout =
        layout.placing(placement, registry).shrinking(shrunk, registry)

    operator fun plus(shrink: Shrink) = copy(shrunk = shrunk + shrink.cells.associate { it.id to shrink.rows })

    companion object {
        val Saver = Saver<PendingPlacement?, String>(
            save = { pending -> pending?.let { Json.encodeToString(serializer(), it) } },
            restore = { Json.decodeFromString(serializer(), it) }
        )
    }
}

/**
 * Says that a page is full and offers to make another module smaller or to use a new page.
 *
 * @param name the module that needs the room.
 * @param missing how many rows it still needs.
 * @param shrinks what can become smaller. When one is not enough, the question stays for the rest.
 */
@Composable
internal fun NoRoomQuestion(
    name: String,
    missing: Int,
    shrinks: List<Shrink>,
    onShrink: (Shrink) -> Unit,
    onNewPage: () -> Unit,
    onCancel: () -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.no_room),
            style = BreuTheme.typography.pageTitle,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = pluralStringResource(R.plurals.rows_missing, missing, name, missing),
            style = BreuTheme.typography.body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    Column {
        Text(
            text = stringResource(R.string.shrink_another),
            style = BreuTheme.typography.sectionTitle,
            modifier = Modifier.semantics { heading() }
        )
        shrinks.forEach { shrink ->
            val names = shrink.cells.map { it.label() }
            ChoiceRow(
                name = if (names.size == 1) names[0] else stringResource(R.string.two_modules, names[0], names[1]),
                note = pluralStringResource(R.plurals.shrink_rows, shrink.rows, shrink.cells.rows, shrink.rows),
                onClick = { onShrink(shrink) }
            )
        }
        if (shrinks.isEmpty()) Note(stringResource(R.string.nothing_to_shrink))
    }
    Column {
        BreuButton(onClick = onNewPage) { Text(stringResource(R.string.put_on_new_page, name)) }
        BreuTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}
