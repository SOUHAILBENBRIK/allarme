package com.allarme.app.alarm

import android.content.BroadcastReceiver
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Runs suspend work from a receiver while keeping the broadcast alive via goAsync(). */
fun BroadcastReceiver.runAsync(block: suspend CoroutineScope.() -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(this@runAsync.javaClass.simpleName, "Receiver work failed", t)
        } finally {
            pending.finish()
        }
    }
}
