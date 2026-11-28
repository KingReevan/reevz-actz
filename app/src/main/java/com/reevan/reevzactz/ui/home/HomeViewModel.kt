package com.reevan.reevzactz.ui.home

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

/** Home: what was planned last night for today. Read-only except for crossing things out. */
class HomeViewModel(private val app: ReevzActzApplication) : ViewModel() {

    /** Today's plan in written order; null until first read. Follows the day as it changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val acts: StateFlow<List<Act>?> = TodayClock.instance.today
        .filterNotNull()
        .flatMapLatest { today -> app.database.actDao().observeDay(today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Crosses [act] out, or back in. Flipped in the database, so a quick double tap can't stick. */
    fun toggle(act: Act) {
        app.appScope.launch { app.database.actDao().toggleDone(act.id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication)
            }
        }
    }
}
