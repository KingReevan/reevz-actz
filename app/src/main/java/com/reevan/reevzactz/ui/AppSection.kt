package com.reevan.reevzactz.ui

import androidx.annotation.DrawableRes
import com.reevan.reevzactz.R

/**
 * The bottom bar's two tabs (the brief: "just 2 buttons"). Settings is not a tab: it opens from
 * the gear at the top right of both.
 */
enum class AppSection(
    val label: String,
    /** The header's title: what the tab is about. */
    val title: String,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
) {
    /** Today's plan, written last night. Read-only apart from crossing things out. */
    HOME("Home", "Today", R.drawable.ic_home, R.drawable.ic_home_filled),

    /** Tomorrow's plan, written tonight. */
    PLAN("Plan", "Tomorrow", R.drawable.ic_plan, R.drawable.ic_plan),
}
