package dev.migpbor.breu.preview

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tries how KOReader opens a book. Prepare an emulator with `scripts/prepare-emulator.sh`, then open this with
 * `adb shell am start -n dev.migpbor.breu/.preview.BookOpenActivity`.
 */
class BookOpenActivity : ComponentActivity() {
    private val koreader by lazy { KoreaderApp(this) }
    private var folder by mutableStateOf<Uri?>(null)
    private var books by mutableStateOf<DataResult<List<BookFile>>?>(null)
    private var problem by mutableStateOf<OpenProblem?>(null)

    private val folderPicker = registerForActivityResult(OpenDocumentTree()) { if (it != null) folder = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        folder = savedInstanceState?.getString(FOLDER)?.let(Uri::parse)
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        setContent {
            LaunchedEffect(folder) {
                books = folder?.let { withContext(Dispatchers.IO) { contentResolver.booksIn(it) } }
            }
            BreuTheme(darkTheme = true) { BookOpenScreen(books, problem, ::pickFolder, ::open) }
        }
    }

    /** KOReader may have been installed or removed while this screen was away. */
    override fun onResume() {
        super.onResume()
        problem = if (koreader.isInstalled()) null else OpenProblem.KoreaderMissing
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(FOLDER, folder?.toString())
    }

    private fun pickFolder() = try {
        folderPicker.launch(null)
    } catch (e: ActivityNotFoundException) {
        Log.w("Breu", "This phone has no folder picker", e)
        books = DataResult.Invalid
    }

    private fun open(book: BookFile) {
        problem = when (koreader.open(book.uri, book.type)) {
            is DataResult.Ok -> null
            DataResult.Missing -> OpenProblem.KoreaderMissing
            DataResult.Invalid -> OpenProblem.BookNotShared
        }
    }

    private companion object {
        const val FOLDER = "folder"
    }
}
