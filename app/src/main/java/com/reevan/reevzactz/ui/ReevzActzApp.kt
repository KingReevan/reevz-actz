package com.reevan.reevzactz.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzactz.R
import com.reevan.reevzactz.ui.common.AppHeader
import com.reevan.reevzactz.ui.home.HomeScreen
import com.reevan.reevzactz.ui.plan.PlanScreen
import com.reevan.reevzactz.ui.plan.PlanViewModel
import com.reevan.reevzactz.ui.settings.SettingsScreen
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.formatDay

/**
 * The app shell: header with the Settings gear, the two-tab bottom bar, and which screen shows.
 *
 * Navigation is an [AppSection] in state and a `when` — no library, as in Reevz Drip and Mealz.
 * Settings covers the whole screen (no bottom bar); back from it returns to the tab underneath,
 * back from Plan goes Home, and only Home lets back leave the app.
 */
@Composable
fun ReevzActzApp() {
    // rememberSaveable: the phone switching light/dark recreates the activity, and that must not
    // bounce you back to Home mid-use.
    var section by rememberSaveable { mutableStateOf(AppSection.HOME) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Tomorrow's boxes. Shared by Plan and Home's carry over, which must add to these boxes rather
    // than write the database behind them (the next keystroke would undo it).
    val plan: PlanViewModel = viewModel(factory = PlanViewModel.Factory)

    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = !showSettings && section != AppSection.HOME) { section = AppSection.HOME }

    if (showSettings) {
        SettingsScreen(onBack = { showSettings = false })
        return
    }

    val today by TodayClock.instance.today.collectAsStateWithLifecycle()
    // Home is about today, Plan about tomorrow: the header says which day you're looking at.
    val shownDay = today?.let { if (section == AppSection.PLAN) it.plusDays(1) else it }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            AppHeader(
                title = section.title,
                subtitle = shownDay?.let { formatDay(it) },
            ) {
                IconButton(onClick = { showSettings = true }) {
                    Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                AppSection.entries.forEach { tab ->
                    val selected = section == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { section = tab },
                        icon = {
                            Icon(
                                painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                contentDescription = null,
                            )
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        // consumeWindowInsets + imePadding: with the keyboard up, Plan is lifted only by the part
        // of the keyboard that the bottom bar doesn't already account for.
        val content = Modifier
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
        when (section) {
            AppSection.HOME -> HomeScreen(
                onPlanTomorrow = { section = AppSection.PLAN },
                onCarryOver = plan::carryOver,
                modifier = content,
            )
            AppSection.PLAN -> PlanScreen(modifier = content, viewModel = plan)
        }
    }
}
