package com.mikmy.emberdepth.core

import com.mikmy.emberdepth.core.engine.BattleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class BattleEngineLockTest {
    @Test
    fun initWaitsWhileAFrameHoldsTheLock() {
        val engine = BattleEngine()
        lateinit var restart: Thread
        synchronized(engine.lock) {
            restart = thread { engine.init(emptyList(), { emptyList() }, startFloor = 7) }
            restart.join(200)
            assertTrue(restart.isAlive)
            assertEquals(1, engine.currentFloor)
        }
        restart.join(5_000)
        assertEquals(7, engine.currentFloor)
    }

    @Test
    fun restartDoesNotWaitForAFrameBeingDrawn() {
        val engine = BattleEngine()
        engine.init(emptyList(), { emptyList() }, startFloor = 3)
        val drawing = CountDownLatch(1)
        val finishDrawing = CountDownLatch(1)
        var drawnFloor = 0
        val render = thread {
            engine.frame(0.016f, {}) { snapshot ->
                drawing.countDown()
                finishDrawing.await(30, TimeUnit.SECONDS)
                drawnFloor = snapshot.floor
            }
        }
        try {
            assertTrue(drawing.await(5, TimeUnit.SECONDS))
            val restart = thread { engine.init(emptyList(), { emptyList() }, startFloor = 7) }
            restart.join(5_000)
            assertFalse(restart.isAlive)
            assertEquals(7, engine.currentFloor)
        } finally {
            finishDrawing.countDown()
            render.join(5_000)
        }
        // The frame in flight still draws the state it started with.
        assertEquals(3, drawnFloor)
    }
}
