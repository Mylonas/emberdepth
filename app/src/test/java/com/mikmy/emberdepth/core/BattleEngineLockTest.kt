package com.mikmy.emberdepth.core

import com.mikmy.emberdepth.core.engine.BattleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
}
