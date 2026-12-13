package com.reevan.reevzactz.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.reevan.reevzactz.sync.CloudState
import com.reevan.reevzactz.sync.SyncStatus
import java.util.Date

/** Settings > Cloud backup: an offer to sign in, or the account and how syncing is going. */
@Composable
internal fun CloudRow(state: CloudState, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    when (state) {
        is CloudState.SignedOut -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSignIn, role = Role.Button, onClickLabel = "Sign in")
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Back up and sync", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = state.note ?: "Sign in to keep every day in the cloud, in sync with your other devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(16.dp))
            Text("Sign in", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }

        is CloudState.SignedIn -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(state.email, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = statusText(state.status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
    }
}

@Composable
private fun statusText(status: SyncStatus): String = when (status) {
    SyncStatus.Syncing -> "Syncing…"
    is SyncStatus.Synced -> "Synced at " + DateFormat.getTimeFormat(LocalContext.current).format(Date.from(status.at))
    SyncStatus.Offline -> "Offline. Changes sync when you're back online."
    is SyncStatus.Failed -> "Couldn't sync: ${status.reason}"
}

/**
 * Signing in to the cloud with an email and password, or creating the account. The password is
 * never kept — not even across a rotation.
 */
@Composable
internal fun SignInDialog(
    initialEmail: String,
    working: Boolean,
    error: String?,
    onSubmit: (email: String, password: String, newAccount: Boolean) -> Unit,
    onModeChange: () -> Unit,
    onDismiss: () -> Unit,
) {
    var newAccount by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    val ready = email.isNotBlank() && password.isNotEmpty() && !working
    val submit = { if (ready) onSubmit(email, password, newAccount) }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(if (newAccount) "Create an account" else "Sign in") },
        text = {
            Column {
                Text(
                    text = "Every day you plan is kept in the cloud and synced with your other devices. " +
                        "What's on this phone goes up too.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    enabled = !working,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    supportingText = if (newAccount) ({ Text("At least 8 characters") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                TextButton(
                    onClick = {
                        newAccount = !newAccount
                        onModeChange()
                    },
                    enabled = !working,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(if (newAccount) "I already have an account" else "New here? Create an account")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = ready) {
                if (working) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(if (newAccount) "Create account" else "Sign in")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !working) { Text("Cancel") }
        },
    )
}
