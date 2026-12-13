package com.reevan.reevzactz.ui.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzactz.R

/** Test tag on each of Plan's boxes. */
const val PLAN_FIELD_TAG = "plan-field"

/**
 * Plan: tonight's list for tomorrow. At least four boxes; type an activity in each and that's it —
 * it saves as you type. The + under the boxes adds another.
 */
@Composable
fun PlanScreen(
    modifier: Modifier = Modifier,
    viewModel: PlanViewModel = viewModel(factory = PlanViewModel.Factory),
) {
    val draft = viewModel.draft
    if (draft == null) {
        Box(modifier.fillMaxSize())
        return
    }
    val focusManager = LocalFocusManager.current
    // The box just added with +, which takes the cursor once it's on screen.
    var focusNext by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = "Saves as you type, and shows on Home tomorrow.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        draft.rows.forEachIndexed { index, row ->
            key(row.id) {
                PlanField(
                    value = row.text,
                    onValueChange = { viewModel.setText(row.id, it) },
                    onClear = { viewModel.clear(row.id) },
                    isLast = index == draft.rows.lastIndex,
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    onDone = { focusManager.clearFocus() },
                    takeFocus = row.id == focusNext,
                    onFocusTaken = { focusNext = null },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        OutlinedIconButton(
            onClick = { focusNext = viewModel.addRow() },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp, bottom = 24.dp)
                .size(56.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = "Add another")
        }
    }
}

@Composable
private fun PlanField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    isLast: Boolean,
    onNext: () -> Unit,
    onDone: () -> Unit,
    takeFocus: Boolean,
    onFocusTaken: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    // A box just added with + gets the cursor (and scrolls into view), ready to type in.
    LaunchedEffect(takeFocus) {
        if (takeFocus) {
            runCatching { focusRequester.requestFocus() }
            onFocusTaken()
        }
    }
    OutlinedTextField(
        value = value,
        onValueChange = { typed ->
            if ('\n' in typed) {
                // Enter from a keyboard that types a line break (a hardware one, or a soft one that
                // ignores the Next key) moves on to the next box, like the Next key does.
                onValueChange(typed.split('\n').joinToString(" ") { it.trim() }.trim())
                if (isLast) onDone() else onNext()
            } else {
                onValueChange(typed)
            }
        },
        placeholder = { Text("Something to do") },
        trailingIcon = if (value.isEmpty()) null else {
            {
                IconButton(onClick = onClear) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear")
                }
            }
        },
        // Wraps rather than scrolls sideways; the keyboard's enter key moves on to the next box.
        maxLines = 3,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { onNext() }, onDone = { onDone() }),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag(PLAN_FIELD_TAG),
    )
}
