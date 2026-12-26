package dev.migpbor.breu.modules.clock

import android.content.Context
import android.content.Intent

fun start(context: Context, service: Intent) = context.startForegroundService(service)
