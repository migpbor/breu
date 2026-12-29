package dev.migpbor.breu.preview

import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.ui.theme.Reticula

/**
 * The whole launcher, with the saved layout, in Reticula. The launcher settings choose dark or paper. The theme preview
 * has a button for it, or open it with `adb shell am start -n dev.migpbor.breu/.preview.ReticulaActivity`.
 */
class ReticulaActivity : MainActivity() {
    override val previewTheme = Reticula
}
