package com.reevan.reevzactz.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzactz.ReevzActzApplication
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.util.TodayClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Home: what was planned last night for today. The list itself is read-only except for crossing
 * things out; the box under it adds more for today (D8).
 */
class HomeViewModel(private val app: ReevzActzApplication) : ViewModel() {

    /** Today's plan in written order; null until first read. Follows the day as it changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val acts: StateFlow<List<Act>?> = TodayClock.instance.today
        .filterNotNull()
        .flatMapLatest { today -> app.database.actDao().observeDay(today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What's typed in the box under the list, until it's added (kept across tab switches). */
    var newAct by mutableStateOf("")
        private set

    fun typeNewAct(text: String) {
        newAct = text
    }

    /**
     * Adds what's typed to the end of today's list, and empties the box for the next one. Returns
     * false if there was nothing to add.
     */
    fun addNewAct(): Boolean {
        val today = TodayClock.instance.today.value ?: return false
        if (newAct.isBlank()) return false
        app.addAct(today, newAct)
        newAct = ""
        return true
    }

    /** Crosses [act] out, or back in. Flipped in the database, so a quick double tap can't stick. */
    fun toggle(act: Act) {
        app.appScope.launch {
            app.database.actDao().toggleDone(act.id)
            app.cloud.syncSoon()
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication)
            }
        }
    }
}
