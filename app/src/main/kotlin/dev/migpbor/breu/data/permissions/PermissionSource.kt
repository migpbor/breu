package dev.migpbor.breu.data.permissions

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SystemScreen
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable

/**
 * The permissions that Android asks the user for. [file] only has which ones were asked for, because Android does not
 * tell a question that it never showed from one that it will not show again. Create only one per file.
 */
class PermissionSource(private val context: Context, file: File, scope: CoroutineScope) {
    private val file = JsonFile(file, scope, AskedPermissions.serializer(), default = AskedPermissions())

    fun isGranted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Whether it is granted, read once each time it is collected. Android says nothing when that changes, but Breu is
     * off the screen then, so a module reads it again whenever it comes on screen, as `LastKnown` does.
     */
    fun granted(permission: String): Flow<Boolean> = flow { emit(isGranted(permission)) }

    /** The question of Android. It answers at once, without being shown, after the user refused twice. */
    internal fun question(permission: String) = SystemScreen { activity, requestCode ->
        activity.requestPermissions(arrayOf(permission), requestCode)
        true
    }

    /** The page of Breu in the settings of Android, where every permission can be changed. */
    internal val settings = SystemScreen { activity: Activity, requestCode ->
        val page = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", activity.packageName, null)
        )
        try {
            activity.startActivityForResult(page, requestCode)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no page for the permissions of an app", e)
            false
        }
    }

    /** Whether an earlier question about [permission] was answered. */
    internal suspend fun wasAsked(permission: String): Boolean = permission in file.values.first().asked

    /** Returns false when it could not be saved. */
    internal suspend fun rememberAsked(permission: String): Boolean =
        file.update { if (permission in it.asked) it else it.copy(asked = it.asked + permission) }
}

@Serializable
private data class AskedPermissions(val asked: Set<String> = emptySet())
