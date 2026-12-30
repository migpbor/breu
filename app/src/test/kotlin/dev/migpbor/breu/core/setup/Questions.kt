package dev.migpbor.breu.core.setup

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** What Android opens for a question about a permission. */
const val QUESTION = "android.content.pm.action.REQUEST_PERMISSIONS"

/** Ends the question as Android does, with no results when something else ended it. Call it on the main thread. */
fun Activity.endQuestion(permission: String, requestCode: Int, granted: Boolean?) {
    val results = when (granted) {
        null -> intArrayOf()
        true -> intArrayOf(PackageManager.PERMISSION_GRANTED)
        false -> intArrayOf(PackageManager.PERMISSION_DENIED)
    }
    val data = Intent()
        .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES", arrayOf(permission).copyOf(results.size))
        .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS", results)
    // Only this way the activity also knows that the question ended, and lets Breu ask again.
    ReflectionHelpers.callInstanceMethod<Unit>(
        Activity::class.java,
        this,
        "dispatchActivityResult",
        ClassParameter.from(String::class.java, "@android:requestPermissions:"),
        ClassParameter.from(Int::class.javaPrimitiveType, requestCode),
        ClassParameter.from(Int::class.javaPrimitiveType, Activity.RESULT_OK),
        ClassParameter.from(Intent::class.java, data),
        ClassParameter.from(String::class.java, "test")
    )
}
