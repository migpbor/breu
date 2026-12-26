package dev.migpbor.breu.modules.clock

import android.os.Handler

fun tick(handler: Handler, update: Runnable) = handler.postDelayed(update, 1_000)
