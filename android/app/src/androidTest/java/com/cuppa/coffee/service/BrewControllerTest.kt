package com.cuppa.coffee.service

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.CuppaApplication
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.core.timer.TimerStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewControllerTest {
    @Test fun staleNotificationCannotFinishReplacementAndPauseSurvivesHandoff() = runBlocking {
        withTimeout(15000) {
            val app = ApplicationProvider.getApplicationContext<CuppaApplication>().container
            val brew = app.brew
            val recipe = (app.catalog.catalog() as Result.Ok).value.recipes.first().toDomain()
            brew.prepare(recipe, 150)
            brew.state.first { it.recipe == recipe }
            brew.action("Start", null)
            val first = brew.state.first { it.active }.timer.sessionId!!
            brew.action("Reset", first)
            brew.action("Start", null)
            val second = brew.state.first { it.active && it.timer.sessionId != first }.timer.sessionId!!
            brew.action("Finish", first)
            brew.serviceLive(true)
            brew.action("Pause", second)
            val paused = brew.state.first { it.timer.status == TimerStatus.PAUSED }
            brew.visibility(true)
            brew.serviceLive(false)
            brew.action("Finish", second)
            val finished = brew.state.first { it.timer.status == TimerStatus.FINISHED }
            assertEquals(paused.timer.elapsedMs, finished.timer.elapsedMs)
            brew.action("Reset", second)
            brew.state.first { it.timer.status == TimerStatus.IDLE }
            brew.visibility(false)
            Unit
        }
    }
}
