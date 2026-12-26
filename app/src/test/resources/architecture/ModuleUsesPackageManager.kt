package dev.migpbor.breu.modules.clock

import android.content.Context

fun apps(context: Context) = context.packageManager.getInstalledApplications(0)
