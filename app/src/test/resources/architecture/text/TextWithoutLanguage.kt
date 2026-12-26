package dev.migpbor.breu.modules.reading

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Setting

private const val PAGE_ID = "reading"

val showCover = Setting.Toggle(key = "show_cover", label = R.string.cover, default = true, batteryImpact = false)

@Suppress("LongMethod")
@Composable
fun Progress(book: String, percent: Int) = Column(Modifier.testTag("progress $book")) {
    // Not "language" either.
    Text(stringResource(R.string.current_book))
    Text("$book · ${percent.coerceIn(0, 100)}%")
    require(percent >= 0) { "The progress is negative" }
    Log.w("Breu", "Shown on $PAGE_ID")
}
