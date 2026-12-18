package pt.ipt.tpsi.quizarena.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.ipt.tpsi.quizarena.data.EnergyPoint
import pt.ipt.tpsi.quizarena.data.Goal

class CircuitEngineTest {

    private val points = listOf(
        EnergyPoint("e1", 0.25, 0.30, 0.06),
        EnergyPoint("e2", 0.70, 0.45, 0.06),
        EnergyPoint("e3", 0.40, 0.75, 0.06),
    )
    private val goal = Goal(0.80, 0.85, 0.08)

    private fun engine(hold: Long = 1000) = CircuitEngine(points, goal, hold)

    private fun CircuitEngine.holdFor(ms: Long) {
        var t = 0L
        while (t < ms) { tickHold(10); t += 10 }
    }

    @Test
    fun `no so ativa depois de hold_ms continuo`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        e.holdFor(990)
        assertTrue(e.active.isEmpty())
        e.holdFor(10)
        assertEquals(listOf("e1"), e.active)
    }

    @Test
    fun `sair do raio reinicia a contagem`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        e.holdFor(800)
        e.placeAt(0.5, 0.5); e.tickHold(10)
        e.placeAt(0.25, 0.30)
        e.holdFor(800)
        assertTrue(e.active.isEmpty())
        e.holdFor(200)
        assertEquals(listOf("e1"), e.active)
    }

    @Test
    fun `nos tem de ser capturados pela ordem`() {
        val e = engine()
        e.placeAt(0.70, 0.45) // e2 antes de e1
        e.holdFor(3000)
        assertTrue(e.active.isEmpty())
        e.placeAt(0.25, 0.30); e.holdFor(1000)
        e.placeAt(0.70, 0.45); e.holdFor(1000)
        assertEquals(listOf("e1", "e2"), e.active)
    }

    @Test
    fun `meta so conta depois de todos os nos e com permanencia`() {
        val e = engine()
        e.placeAt(0.80, 0.85); e.holdFor(3000)
        assertFalse(e.completed)
        for (p in points) { e.placeAt(p.x, p.y); e.holdFor(1000) }
        assertTrue(e.onGoalPhase)
        e.placeAt(0.80, 0.85); e.holdFor(500)
        assertFalse(e.completed)
        e.holdFor(500)
        assertTrue(e.completed)
        assertEquals(3, e.active.size)
    }

    @Test
    fun `hold_ms e limitado ao intervalo 200 a 5000`() {
        assertEquals(200L, engine(10).holdMs)
        assertEquals(5000L, engine(99999).holdMs)
    }

    @Test
    fun `inclinacao move a esfera e as paredes a mantem dentro da arena`() {
        val e = engine()
        repeat(300) { e.step(9.8, 0.0, 16) } // inclinado para a direita durante ~5 s
        assertTrue(e.x > 0.9 && e.x <= 1.0)
        repeat(300) { e.step(0.0, -9.8, 16) } // inclinado para cima
        assertTrue(e.y < 0.1 && e.y >= 0.0)
    }
}
