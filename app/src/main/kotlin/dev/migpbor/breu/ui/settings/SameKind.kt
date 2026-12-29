package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R

/**
 * What tells apart the modules with the same name in a list: the page of each and, for two on the same page, which one
 * it is there. Null for a module whose name says enough.
 *
 * @param modules the name of each module and the name of its page, in the order of the pages.
 */
@Composable
internal fun placesOf(modules: List<Pair<String, String>>): List<String?> = modules.mapIndexed { index, module ->
    val (name, page) = module
    when {
        modules.count { it.first == name } == 1 -> null

        modules.count { it == module } == 1 -> page

        else -> stringResource(
            R.string.module_on_page,
            page,
            modules.take(index + 1).count { it == module }
        )
    }
}
