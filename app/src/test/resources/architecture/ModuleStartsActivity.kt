package dev.migpbor.breu.modules.clock

import android.content.Context
import android.content.Intent

fun open(context: Context) = context.startActivity(Intent("android.intent.action.SHOW_ALARMS"))
