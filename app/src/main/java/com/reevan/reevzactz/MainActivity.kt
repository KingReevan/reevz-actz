package com.reevan.reevzactz

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.reevan.reevzactz.ui.ReevzActzApp
import com.reevan.reevzactz.ui.settings.PreferencesViewModel
import com.reevan.reevzactz.ui.theme.ReevzActzTheme
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.clockChanges
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How often to look for changes from other devices while the app is on screen. */
private const val CLOUD_CHECK_MILLIS = 60_000L

class MainActivity : ComponentActivity() {

    // Same instance Settings gets from viewModel(), so a new day-start hour applies immediately.
    private val preferences: PreferencesViewModel by viewModels { PreferencesViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme follows the phone's light/dark, so the default bar icon colours already match.
        enableEdgeToEdge()
        holdFirstFrameUntilTodayIsKnown()

        // Restarted on every return to the foreground, so "today" is re-read after the phone has
        // slept through the start of a day, then kept ticking while the app stays on screen. A
        // clock, time zone or date change restarts it too, and so does a new day-start hour.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val dayStartHour = preferences.settings.filterNotNull().map { it.dayStartHour }.distinctUntilChanged()
                combine(clockChanges(this@MainActivity), dayStartHour) { _, hour -> hour }
                    .collectLatest { hour -> TodayClock.instance.tick(hour) }
            }
        }

        // Cloud sync (if signed in): on coming on screen, then every minute while here, to bring in
        // changes made on another device. Changes made here sync by themselves, just after.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val cloud = (application as ReevzActzApplication).cloud
                while (true) {
                    cloud.syncSoon()
                    delay(CLOUD_CHECK_MILLIS)
                }
            }
        }

        setContent {
            ReevzActzTheme {
                ReevzActzApp()
            }
        }
    }

    /**
     * Keeps the system splash screen up until "today" has been worked out with the stored
     * day-start hour — a single-row query, so a few milliseconds — instead of drawing a day that
     * might be wrong and then switching.
     */
    private fun holdFirstFrameUntilTodayIsKnown() {
        val content: View = findViewById(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val hour = preferences.settings.value?.dayStartHour ?: return false
                    if (TodayClock.instance.today.value == null || TodayClock.instance.dayStartHour != hour) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }
}
