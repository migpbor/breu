package dev.migpbor.breu

import android.app.Application
import dev.migpbor.breu.core.module.LayoutStore
import java.io.File

class BreuApplication : Application() {
    /** Lives here because a file can only have one store per process. */
    val layoutStore by lazy { LayoutStore(File(filesDir, "layout.json")) }
}
