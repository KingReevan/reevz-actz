package com.reevan.reevzactz.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzactz.R
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.ui.common.AppHeader
import com.reevan.reevzactz.ui.common.DoneMark
import com.reevan.reevzactz.ui.theme.DotMatrixFont
import com.reevan.reevzactz.util.DAYS_KEPT
import com.reevan.reevzactz.util.DAY_START_HOURS
import com.reevan.reevzactz.util.DEFAULT_DAY_START_HOUR
import com.reevan.reevzactz.util.formatDay
import com.reevan.reevzactz.util.formatHour

/**
 * Settings (the gear, top right): when a new day starts, cloud backup (D9), and the past seven
 * days — everything planned each day, the ones crossed out marked done.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    preferences: PreferencesViewModel = viewModel(factory = PreferencesViewModel.Factory),
    history: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory),
    cloud: CloudViewModel = viewModel(factory = CloudViewModel.Factory),
) {
    val settings by preferences.settings.collectAsStateWithLifecycle()
    val days by history.days.collectAsStateWithLifecycle()
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val dayStartHour = settings?.dayStartHour ?: DEFAULT_DAY_START_HOUR
    var choosingHour by rememberSaveable { mutableStateOf(false) }
    val cloudState by cloud.state.collectAsStateWithLifecycle()
    var signingIn by rememberSaveable { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxSize()) {
        Column {
            AppHeader(
                title = "Settings",
                navigation = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
            )
            LazyColumn(
                contentPadding = PaddingValues(
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { SectionLabel("Day") }
                item {
                    DayStartRow(
                        time = formatHour(dayStartHour, is24Hour),
                        onClick = { choosingHour = true },
                    )
                }
                item { SectionLabel("Cloud backup") }
                item {
                    CloudRow(
                        state = cloudState,
                        onSignIn = {
                            cloud.clearError()
                            signingIn = true
                        },
                        onSignOut = cloud::signOut,
                    )
                }
                item { SectionLabel("Past $DAYS_KEPT days") }
                val past = days.orEmpty()
                if (days != null && past.isEmpty()) {
                    item {
                        Text(
                            text = "Nothing yet. Each day you plan stays here for a week.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                past.forEach { day ->
                    item(key = "day-${day.day}") { DayHeader(day) }
                    items(day.acts, key = { it.id }) { act -> HistoryRow(act) }
                }
            }
        }
    }

    if (choosingHour) {
        DayStartDialog(
            selected = dayStartHour,
            is24Hour = is24Hour,
            onChoose = { hour ->
                preferences.setDayStartHour(hour)
                choosingHour = false
            },
            onDismiss = { choosingHour = false },
        )
    }

    if (signingIn) {
        SignInDialog(
            initialEmail = cloud.lastEmail,
            working = cloud.working,
            error = cloud.error,
            onSubmit = { email, password, newAccount ->
                cloud.signIn(email, password, newAccount, onSignedIn = { signingIn = false })
            },
            onModeChange = cloud::clearError,
            onDismiss = { signingIn = false },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontFamily = DotMatrixFont,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun DayStartRow(time: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = "Change")
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("New day starts at", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Until then, Home still shows the day that's ending, and Plan is for the day you'll wake up to.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Text(time, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun DayHeader(day: HistoryDay) {
    Column(Modifier.padding(top = 12.dp)) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            Text(
                text = formatDay(day.day),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${day.doneCount} of ${day.acts.size} done",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A past activity: done ones in full with the red dot, the rest faded (decision D2). */
@Composable
private fun HistoryRow(act: Act) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clearAndSetSemantics {
                contentDescription = "${act.text}, ${if (act.done) "done" else "not done"}"
            },
    ) {
        DoneMark(done = act.done, size = 14.dp)
        Spacer(Modifier.width(14.dp))
        Text(
            text = act.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (act.done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayStartDialog(
    selected: Int,
    is24Hour: Boolean,
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New day starts at") },
        text = {
            Column(Modifier.selectableGroup()) {
                DAY_START_HOURS.forEach { hour ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = hour == selected,
                                role = Role.RadioButton,
                                onClick = { onChoose(hour) },
                            ),
                    ) {
                        RadioButton(selected = hour == selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(formatHour(hour, is24Hour), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
