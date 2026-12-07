package com.reevan.reevzactz.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzactz.R
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.ui.common.DoneMark

/** Test tag on Home's box for adding something to today. */
const val HOME_ADD_FIELD_TAG = "home-add-field"

/**
 * Home: today's plan as a clean read-only list (the brief). Tapping an activity crosses it out;
 * tapping again brings it back. Holding one opens a menu with a single item, "Carry over", which
 * moves it to tomorrow's Plan (D7) — [onCarryOver]. Under the list, a box adds something for
 * today itself (D8). Nothing else can be changed here.
 */
@Composable
fun HomeScreen(
    onPlanTomorrow: () -> Unit,
    onCarryOver: (Act) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val acts by viewModel.acts.collectAsStateWithLifecycle()
    val today = acts
    if (today == null) {
        Box(modifier.fillMaxSize())
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
    ) {
        itemsIndexed(today, key = { _, act -> act.id }) { index, act ->
            // animateItem: an added activity fades in, a carried-over one fades out, and the rest
            // close the gap.
            Column(Modifier.animateItem()) {
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(start = 54.dp, end = 20.dp),
                    )
                }
                ActRow(act, onToggle = { viewModel.toggle(act) }, onCarryOver = { onCarryOver(act) })
            }
        }
        item(key = ADD_ITEM) {
            AddForToday(
                value = viewModel.newAct,
                onValueChange = viewModel::typeNewAct,
                onAdd = viewModel::addNewAct,
                listSize = today.size,
                modifier = Modifier
                    .animateItem()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp),
            )
        }
        if (today.isEmpty()) {
            item(key = EMPTY_ITEM) { NothingPlanned(onPlanTomorrow, Modifier.animateItem()) }
        }
    }
}

/**
 * The box under today's list. Enter (or its +) adds what's typed to the end of the list and leaves
 * an empty box with the cursor in it, ready for the next — like Plan, where Enter moves on to the
 * next box. Enter in an empty box puts the keyboard away.
 */
@Composable
private fun AddForToday(
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: () -> Boolean,
    listSize: Int,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    // Each add pushes the box down a row: keep it in sight above the keyboard.
    LaunchedEffect(listSize) {
        if (focused) {
            withFrameNanos { }
            bringIntoView.bringIntoView()
        }
    }
    val submit: () -> Unit = { if (!onAdd()) focusManager.clearFocus() }
    OutlinedTextField(
        value = value,
        onValueChange = { typed ->
            if ('\n' in typed) {
                // Enter from a keyboard that types a line break (a hardware one, or a soft one
                // that ignores the Done key) adds, like the Done key does.
                onValueChange(typed.split('\n').joinToString(" ") { it.trim() }.trim())
                submit()
            } else {
                onValueChange(typed)
            }
        },
        placeholder = { Text("Add something for today") },
        trailingIcon = if (value.isBlank()) null else {
            {
                IconButton(onClick = { onAdd() }) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = "Add")
                }
            }
        },
        maxLines = 3,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .onFocusChanged { focused = it.isFocused }
            .testTag(HOME_ADD_FIELD_TAG),
    )
}

private const val ADD_ITEM = "add"
private const val EMPTY_ITEM = "empty"

@Composable
private fun ActRow(act: Act, onToggle: () -> Unit, onCarryOver: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    val textColor by animateColorAsState(
        if (act.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        label = "text",
    )
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                // While its menu is open, the held row stays lit, so it's clear which one it's for.
                .background(if (menuOpen) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                // A tap crosses out (a checkbox to accessibility, as before); holding opens the
                // menu — combinedClickable gives the long-press haptic itself.
                .combinedClickable(
                    role = Role.Checkbox,
                    onLongClickLabel = CARRY_OVER,
                    onLongClick = { menuOpen = true },
                    onClick = {
                        haptics.performHapticFeedback(
                            if (act.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                        )
                        onToggle()
                    },
                )
                .semantics { toggleableState = ToggleableState(act.done) }
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            DoneMark(done = act.done)
            Spacer(Modifier.width(16.dp))
            Text(
                text = act.text,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                textDecoration = if (act.done) TextDecoration.LineThrough else TextDecoration.None,
            )
        }
        // Opens under the held row, lined up with its text. The outline keeps it visible on black.
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            offset = DpOffset(x = 42.dp, y = 0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            DropdownMenuItem(
                text = { Text(CARRY_OVER) },
                onClick = {
                    menuOpen = false
                    onCarryOver()
                },
            )
        }
    }
}

private const val CARRY_OVER = "Carry over"

/** Under the add box when nothing is planned for today. */
@Composable
private fun NothingPlanned(onPlanTomorrow: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 32.dp, top = 64.dp),
    ) {
        Text(
            text = "Nothing planned for today",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Tonight, open Plan and jot down what you'd like to do tomorrow.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onPlanTomorrow) {
            Text("Plan tomorrow")
        }
    }
}
