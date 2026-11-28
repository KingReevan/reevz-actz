package com.reevan.reevzactz.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzactz.ReevzActzApplication
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.oldestKeptDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Settings > Past 7 days: the seven days before today, newest first. Today is Home's. */
class HistoryViewModel(app: ReevzActzApplication) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val days: StateFlow<List<HistoryDay>?> = TodayClock.instance.today
        .filterNotNull()
        .flatMapLatest { today ->
            app.database.actDao().observeBetween(oldestKeptDay(today), today).map(::groupHistory)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HistoryViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication)
            }
        }
    }
}
