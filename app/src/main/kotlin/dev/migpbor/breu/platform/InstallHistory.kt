package dev.migpbor.breu.platform

import android.content.Context

/**
 * Whether an earlier version of Breu was already opened here, with its data still in place. An update alone is not
 * enough, because the user may have cleared the data after it. Ask before this version saves anything.
 */
fun Context.wasUsedBeforeUpdate(): Boolean {
    val info = packageManager.getPackageInfo(packageName, 0)
    return info.lastUpdateTime > info.firstInstallTime && !filesDir.list().isNullOrEmpty()
}
