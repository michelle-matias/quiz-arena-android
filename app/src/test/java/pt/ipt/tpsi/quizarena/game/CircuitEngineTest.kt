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

    // ------------------------------------------------------------ Intervalo de tempo limitado

    private fun CircuitEngine.stepFor(totalMs: Long, frameMs: Long) {
        var t = 0L
        while (t < totalMs) { step(0.0, 0.0, frameMs); t += frameMs }
    }

    @Test
    fun `intervalo limitado ao maximo e nunca negativo`() {
        assertEquals(0L, CircuitEngine.boundedStepMs(-100))
        assertEquals(0L, CircuitEngine.boundedStepMs(0))
        assertEquals(16L, CircuitEngine.boundedStepMs(16))
        assertEquals(CircuitEngine.MAX_STEP_MS, CircuitEngine.boundedStepMs(CircuitEngine.MAX_STEP_MS))
        assertEquals(CircuitEngine.MAX_STEP_MS, CircuitEngine.boundedStepMs(Long.MAX_VALUE))
    }

    @Test
    fun `frames normais de 16 ms ativam o no exatamente ao fim de hold_ms`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        repeat(62) { e.step(0.0, 0.0, 16) } // 992 ms
        assertTrue(e.active.isEmpty())
        assertEquals(992L, e.holdProgressMs)
        assertTrue(e.step(0.0, 0.0, 16)) // 1008 ms
        assertEquals(listOf("e1"), e.active)
    }

    @Test
    fun `frames no limite de 50 ms contam por inteiro`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        repeat(19) { e.step(0.0, 0.0, CircuitEngine.MAX_STEP_MS) } // 950 ms
        assertTrue(e.active.isEmpty())
        e.step(0.0, 0.0, CircuitEngine.MAX_STEP_MS) // 1000 ms
        assertEquals(listOf("e1"), e.active)
    }

    @Test
    fun `tick atrasado de varios segundos conta no maximo 50 ms para o hold`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        assertFalse(e.step(0.0, 0.0, 5_000)) // app suspensa e retomada
        assertTrue(e.active.isEmpty())
        assertEquals(CircuitEngine.MAX_STEP_MS, e.holdProgressMs)
        e.step(0.0, 0.0, 60_000)
        assertEquals(2 * CircuitEngine.MAX_STEP_MS, e.holdProgressMs)
        assertTrue(e.active.isEmpty())
    }

    @Test
    fun `voltar do segundo plano nao conclui a meta de imediato`() {
        val e = engine()
        for (p in points) { e.placeAt(p.x, p.y); e.holdFor(1000) }
        assertTrue(e.onGoalPhase)
        e.placeAt(0.80, 0.85)
        e.holdFor(900)
        e.step(0.0, 0.0, 30_000)
        assertFalse(e.completed)
        assertEquals(950L, e.holdProgressMs)
        e.step(0.0, 0.0, 50)
        assertTrue(e.completed)
    }

    @Test
    fun `tickHold tambem limita o intervalo`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        e.tickHold(10_000)
        assertTrue(e.active.isEmpty())
        assertEquals(CircuitEngine.MAX_STEP_MS, e.holdProgressMs)
    }

    @Test
    fun `intervalos zero e negativos nao mexem na esfera nem no hold`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        e.step(0.0, 0.0, 100)
        val (x, y, hold) = Triple(e.x, e.y, e.holdProgressMs)
        assertFalse(e.step(9.8, 9.8, 0))
        assertFalse(e.step(9.8, 9.8, -500))
        assertEquals(x, e.x, 0.0)
        assertEquals(y, e.y, 0.0)
        assertEquals(hold, e.holdProgressMs)
    }

    @Test
    fun `fisica de um tick enorme e igual a um passo de 50 ms`() {
        val a = engine(); val b = engine()
        a.step(9.8, -4.0, 50)
        b.step(9.8, -4.0, 10_000)
        assertEquals(a.x, b.x, 1e-12)
        assertEquals(a.y, b.y, 1e-12)
    }

    @Test
    fun `sair do raio reinicia o hold mesmo com intervalos grandes`() {
        val e = engine()
        e.placeAt(0.25, 0.30)
        e.stepFor(900, 16)
        e.placeAt(0.5, 0.5)
        e.step(0.0, 0.0, 5_000)
        assertEquals(0L, e.holdProgressMs)
        e.placeAt(0.25, 0.30)
        e.stepFor(992, 16)
        assertTrue(e.active.isEmpty())
        e.step(0.0, 0.0, 16)
        assertEquals(listOf("e1"), e.active)
    }

    @Test
    fun `jogo continuo normal ativa todos os nos e a meta`() {
        val e = engine(hold = 500)
        for (p in points) { e.placeAt(p.x, p.y); e.stepFor(500, 16) }
        assertEquals(listOf("e1", "e2", "e3"), e.active)
        e.placeAt(0.80, 0.85); e.stepFor(500, 16)
        assertTrue(e.completed)
    }
}
