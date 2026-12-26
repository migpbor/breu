package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.ui.theme.Spacing

/**
 * Changes the modules of one page. Every change is saved at once.
 *
 * @param pageId the page to edit; the first one when it is null or no longer exists.
 * @param layoutWasReset shows one line about it until the user taps it.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 * @param onRequestPermissions asks for what a module needs, right after the user adds it.
 */
@Composable
fun EditScreen(
    layout: Layout,
    registry: ModuleRegistry,
    pageId: String?,
    saveFailed: Boolean,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onRequestPermissions: (Set<String>) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val index = layout.indexOfPage(pageId)
    val page = layout.pages.getOrNull(index) ?: return
    val modules = registry.resolve(page)
    var adding by rememberSaveable { mutableStateOf(false) }
    var configuredId by rememberSaveable { mutableStateOf<String?>(null) }
    val configured = modules.find { it.instance.id == configuredId }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            adding -> {
                BackHandler { adding = false }
                EditColumn("add") {
                    AddModuleList(registry.modules) { module ->
                        adding = false
                        onChange({ it.adding(page.id, module.id) }, {})
                        if (module.permissions.isNotEmpty()) onRequestPermissions(module.permissions)
                    }
                }
            }

            configured != null -> {
                BackHandler { configuredId = null }
                EditColumn("configure") {
                    ModuleSettingsForm(configured, saveFailed) { change ->
                        onChange({ it.configuring(configured.instance.id, change) }, {})
                    }
                }
            }

            else -> {
                BackHandler(onBack = onClose)
                EditColumn("page") {
                    PageEditor(
                        layout = layout,
                        pageIndex = index,
                        modules = modules,
                        saveFailed = saveFailed,
                        layoutWasReset = layoutWasReset,
                        onDismissReset = onDismissReset,
                        onChange = onChange,
                        onAdd = { adding = true },
                        onConfigure = { configuredId = it },
                        onOpenSettings = onOpenSettings,
                        onClose = onClose
                    )
                }
            }
        }
    }
}

/** Each [screen] scrolls on its own. */
@Composable
private fun EditColumn(screen: String, content: @Composable ColumnScope.() -> Unit) = key(screen) {
    Column(
        modifier =
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.large),
        verticalArrangement = Arrangement.spacedBy(Spacing.large),
        content = content
    )
}
