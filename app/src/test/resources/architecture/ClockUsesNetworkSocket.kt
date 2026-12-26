package dev.migpbor.breu.modules.clock

import android.net.ConnectivityManager

fun connect(manager: ConnectivityManager) = manager.activeNetwork?.socketFactory?.createSocket("example.org", 80)
