package dev.migpbor.breu.preview

import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.OneOpen

/**
 * The whole launcher, with the saved layout, in a theme that shows one open module at a time. The theme preview has a
 * button for it, or open it with `adb shell am start -n dev.migpbor.breu/.preview.OneOpenActivity`. Add
 * `-c android.intent.category.HOME` to do what the Home button does.
 */
class OneOpenActivity : MainActivity() {
    override val previewTheme = OneOpenTheme
}

internal val OneOpenTheme =
    DefaultTheme.copy(id = "one_open_preview", slots = DefaultTheme.slots.copy(pageArrangement = OneOpen.id))
