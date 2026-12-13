package com.reevan.reevzactz

import com.reevan.reevzactz.data.ActDao
import com.reevan.reevzactz.data.PlanBox
import com.reevan.reevzactz.data.newActId
import java.time.LocalDate

/** Saves [texts] as [day]'s plan, each a new activity: how tests set a day up. */
suspend fun ActDao.plan(day: LocalDate, vararg texts: String) =
    savePlan(day, texts.map { PlanBox(newActId(), it) })
