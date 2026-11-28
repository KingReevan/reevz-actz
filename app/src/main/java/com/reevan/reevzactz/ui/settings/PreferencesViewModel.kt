package com.reevan.reevzactz.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzactz.ReevzActzApplication
import com.reevan.reevzactz.data.AppSettings
import com.reevan.reevzactz.data.AppSettingsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * App-wide preferences. MainActivity and Settings share one instance (`viewModel()` resolves to
 * the activity's store), so a new day-start hour reaches TodayClock at once.
 */
class PreferencesViewModel(
    private val dao: AppSettingsDao,
    private val appScope: CoroutineScope,
) : ViewModel() {

    /**
     * The stored settings, or null until the first read completes. MainActivity holds the first
     * frame until "today" is known, which needs this. Started eagerly so that read begins before
     * anything is on screen to subscribe.
     */
    val settings: StateFlow<AppSettings?> =
        dao.observe()
            .map { it ?: AppSettings() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    fun setDayStartHour(hour: Int) {
        appScope.launch { dao.setDayStartHour(hour) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication
                PreferencesViewModel(dao = app.database.appSettingsDao(), appScope = app.appScope)
            }
        }
    }
}
