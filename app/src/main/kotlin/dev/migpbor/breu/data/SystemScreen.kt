package dev.migpbor.breu.data

import android.app.Activity

/**
 * A screen of Android or of another app that answers the launcher. A data source creates it, so that modules never see
 * how it starts: some screens need the activity itself and not only an intent, such as a widget's configuration.
 */
fun interface SystemScreen {
    /** Starts the screen for a result with [requestCode]. Returns false, and never throws, when it cannot be opened. */
    fun open(activity: Activity, requestCode: Int): Boolean
}
