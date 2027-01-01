package dev.migpbor.breu.ui.theme

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.themes.SavedThemeFormat
import dev.migpbor.breu.data.themes.ThemesSource
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A theme of the user has the same data and the same check as a built-in one, and always a name and an id of its own. */
object CustomThemeFormat : SavedThemeFormat<Theme> {
    override fun idOf(theme: Theme): String = theme.id

    override fun write(theme: Theme): String = theme.toJson()

    override fun read(text: String): DataResult<Theme> {
        val theme = themeFromJson(text)
        val isCustom = theme is DataResult.Ok && !theme.value.isBuiltIn && !theme.value.name.isNullOrBlank()
        return if (isCustom) theme else DataResult.Invalid
    }
}

/** Whether it came with Breu, and so never changes. */
internal val Theme.isBuiltIn: Boolean
    get() = BuiltInThemes.any { it.id == id }

/** A theme of the user that looks the same as this one, which stays as it is. */
internal fun Theme.copyNamed(name: String): Theme = copy(id = UUID.randomUUID().toString(), name = name)

/**
 * What the launcher draws for the saved [id], and again when that theme changes: the default one when it is damaged, not
 * valid or gone. Reads no other theme, and none at all for a built-in one.
 */
fun ThemesSource<Theme>.shown(id: String): Flow<Theme> {
    val builtIn = BuiltInThemes.find { it.id == id } ?: return theme(id).map {
        (it as? DataResult.Ok)?.value ?: DefaultTheme
    }
    return flowOf(builtIn)
}
