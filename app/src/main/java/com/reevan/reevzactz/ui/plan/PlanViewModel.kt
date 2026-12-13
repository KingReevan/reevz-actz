package com.reevan.reevzactz.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzactz.ReevzActzApplication
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.PlanBox
import com.reevan.reevzactz.util.TodayClock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Plan: tomorrow's activities, saved as they're typed — there is no Save button ("I just type in
 * the activity and that's it").
 *
 * The draft lives here, not in the database flow, so typing never fights a round trip (no cursor
 * jumps). It is loaded once per day planned for; when a new day starts, the plan just written
 * becomes Home's and Plan moves on to the new tomorrow with empty boxes. Changes from another
 * device, pulled by the cloud sync, are merged into it ([PlanDraft.withRemote]).
 *
 * Activity-scoped (from the shell), so the boxes survive switching tabs and Home's carry over
 * reaches the same boxes.
 */
class PlanViewModel(private val app: ReevzActzApplication) : ViewModel() {

    /** Null until the day's saved plan has been read. */
    var draft by mutableStateOf<PlanDraft?>(null)
        private set

    init {
        viewModelScope.launch {
            app.cloud.remoteChanges.collect { changes -> draft = draft?.withRemote(changes) }
        }
        viewModelScope.launch {
            TodayClock.instance.today
                .filterNotNull()
                .map { it.plusDays(1) }
                .distinctUntilChanged()
                .collectLatest { tomorrow ->
                    // Read in line with the list's writes, so a change pulled just after is merged
                    // into this draft rather than lost before it.
                    val saved = app.inListOrder { dao -> dao.getDay(tomorrow) }
                    draft = PlanDraft.of(tomorrow, saved)
                }
        }
    }

    fun setText(id: String, text: String) = update { it.withText(id, text) }

    fun clear(id: String) = update { it.cleared(id) }

    /** Adds an empty box and returns its id (to focus it). Nothing to save: it's blank. */
    fun addRow(): String? {
        val (next, id) = draft?.added() ?: return null
        draft = next
        return id
    }

    /**
     * Carry over (long-press on Home): today's [act] moves into tomorrow's boxes and off today,
     * saved together. It goes through the draft — the boxes are what Plan saves from, so a write
     * straight to the database would be undone by the next keystroke. Waits for tomorrow's draft if
     * it isn't read yet; if the day has moved on meanwhile, the act stays where it is.
     */
    fun carryOver(act: Act) {
        viewModelScope.launch {
            val tomorrow = act.day.plusDays(1)
            val current = snapshotFlow { draft }.filterNotNull().first { it.day >= tomorrow }
            if (current.day != tomorrow) return@launch
            // Saved even if tomorrow already has it (no double), so it still leaves today.
            val next = current.carriedOver(act.text)
            draft = next
            save(current, next, carriedId = act.id)
        }
    }

    private fun update(change: (PlanDraft) -> PlanDraft) {
        val current = draft ?: return
        val next = change(current)
        if (next == current) return
        draft = next
        save(current, next)
    }

    private fun save(before: PlanDraft, after: PlanDraft, carriedId: Long? = null) {
        val kept = after.rows.map { it.id }.toSet()
        val removed = before.rows.map { it.id }.filterNot { it in kept }
        app.savePlan(after.day, after.rows.map { PlanBox(it.id, it.text) }, removed, carriedId)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PlanViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ReevzActzApplication)
            }
        }
    }
}
