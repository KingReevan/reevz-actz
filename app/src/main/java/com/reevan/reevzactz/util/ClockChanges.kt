package com.reevan.reevzactz.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart

/**
 * Emits once immediately, then every time the system clock, time zone or date is changed out from
 * under the app. [TodayClock.tick] sleeps with a coroutine delay, which counts elapsed time and
 * can't see the wall clock jump. (From Reevz Habitz.)
 *
 * The receiver is registered only while collected, i.e. while the app is on screen. These are
 * system broadcasts, which reach a not-exported receiver.
 */
fun clockChanges(context: Context): Flow<Unit> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(Unit)
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
        addAction(Intent.ACTION_DATE_CHANGED)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    awaitClose { context.unregisterReceiver(receiver) }
}.onStart { emit(Unit) }
