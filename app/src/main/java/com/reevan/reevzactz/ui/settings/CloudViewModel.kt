package com.reevan.reevzactz.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzactz.ReevzActzApplication
import com.reevan.reevzactz.sync.CloudError
import com.reevan.reevzactz.sync.CloudState
import com.reevan.reevzactz.sync.CloudSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** Settings > Cloud backup: signing in and out, and how syncing is going (D9). */
class CloudViewModel(private val cloud: CloudSync) : ViewModel() {

    val state: StateFlow<CloudState> = cloud.state

    /** The email last signed in with, to fill in. */
    val lastEmail: String get() = cloud.lastEmail

    /** A sign-in is under way. */
    var working by mutableStateOf(false)
        private set

    /** Why the last sign-in failed, to show in the dialog. */
    var error by mutableStateOf<String?>(null)
        private set

    /** Signs in, or creates the account ([newAccount]); calls [onSignedIn] when it worked. */
    fun signIn(email: String, password: String, newAccount: Boolean, onSignedIn: () -> Unit) {
        if (working) return
        working = true
        error = null
        viewModelScope.launch {
            try {
                cloud.signIn(email, password, newAccount)
                onSignedIn()
            } catch (e: CloudError) {
                error = e.message
            } catch (e: IOException) {
                error = "Couldn't reach the cloud. Check the connection and try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Unexpected reply from the cloud. Try again."
            } finally {
                working = false
            }
        }
    }

    fun clearError() {
        error = null
    }

    fun signOut() = cloud.signOut()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication
                CloudViewModel(app.cloud)
            }
        }
    }
}
