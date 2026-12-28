package dev.migpbor.breu.preview

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.setup.SetupScreen
import dev.migpbor.breu.core.setup.SetupState
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.modules.reading.FoldersSetup
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Tries the choice of the reading folders and how KOReader opens a book. Prepare an emulator with
 * `scripts/prepare-emulator.sh`, then open this with
 * `adb shell am start -n dev.migpbor.breu/.preview.BookOpenActivity`. Add `--ez light true` for the light theme.
 */
class BookOpenActivity : ComponentActivity() {
    private val koreader by lazy { KoreaderApp(this) }
    private val folders by lazy { (application as BreuApplication).foldersSource }
    private val books by lazy { (application as BreuApplication).koreaderBooksSource }
    private val setup by lazy {
        SetupState(
            registry = ModuleRegistry(listOf(FoldersModule(folders))),
            scope = (application as BreuApplication).saveScope,
            openScreen = { it.open(this, SETUP_REQUEST) },
            // The folders are not in the layout, so there is nothing to change.
            change = { _, onEnd -> onEnd(true) }
        )
    }
    private var shelf by mutableStateOf<Shelf?>(null)
    private var problem by mutableStateOf<OpenProblem?>(null)

    /** Reads the folders again each time this screen comes back. */
    private var visits by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(SETUP_KEY)?.let(setup::restore)
        val dark = !intent.getBooleanExtra(LIGHT, false)
        val bars =
            if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            val current by books.current.collectAsStateWithLifecycle(initialValue = null)
            LaunchedEffect(visits) {
                folders.chosen.collect {
                    shelf =
                        (it as? DataResult.Ok)?.let { ok -> folders.shelf(ok.value, contentResolver) }
                }
            }
            BreuTheme(darkTheme = dark) {
                val inSetup = setup.moduleIn(OnlyFolders)
                if (inSetup != null) {
                    SetupScreen(inSetup, setup, saveFailures = 0)
                } else {
                    BookOpenScreen(
                        books = shelf?.books,
                        problem = problem,
                        folderProblems = shelf?.problems.orEmpty(),
                        current = (current as? DataResult.Ok)?.value,
                        onPickFolder = { setup.start(OnlyFolders.pages.single().modules.single()) },
                        onOpen = { open(it.uri, it.type) },
                        onOpenCurrent = { open(it.uri, it.type) }
                    )
                }
            }
        }
    }

    /** KOReader may have been installed or removed while this screen was away. */
    override fun onResume() {
        super.onResume()
        visits++
        problem = if (koreader.isInstalled()) null else OpenProblem.KoreaderMissing
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SETUP_KEY, setup.save())
    }

    // As in MainActivity.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SETUP_REQUEST) {
            setup.onScreenClosed(ScreenResult(accepted = resultCode == RESULT_OK, uri = data?.dataString))
        }
    }

    private fun open(uri: Uri, type: String) {
        problem = when (koreader.open(uri, type)) {
            is DataResult.Ok -> null
            DataResult.Missing -> OpenProblem.KoreaderMissing
            DataResult.Invalid -> OpenProblem.BookNotShared
        }
    }

    private companion object {
        const val SETUP_KEY = "setup"
        const val SETUP_REQUEST = 1
        const val LIGHT = "light"
    }
}

/** Only the setup that the reading modules share. Never on a page. */
private class FoldersModule(folders: FoldersSource) : BreuModule {
    override val id = MODULE_ID
    override val name = R.string.reading_folders
    override val description = R.string.reading_folders
    override val settings = emptyList<Setting<*>>()
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
    override val permissions = emptySet<String>()
    override val setup = FoldersSetup(folders)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
}

private const val MODULE_ID = "folders_preview"
private val OnlyFolders =
    Layout(pages = listOf(Page(id = MODULE_ID, modules = listOf(ModuleInstance(MODULE_ID, MODULE_ID)))))
