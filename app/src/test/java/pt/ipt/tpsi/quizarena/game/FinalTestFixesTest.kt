package pt.ipt.tpsi.quizarena.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.ipt.tpsi.quizarena.data.Challenge
import pt.ipt.tpsi.quizarena.data.Option
import pt.ipt.tpsi.quizarena.ui.screens.sanitizeRoomCode

/** Bugs da app encontrados no teste final gravado (issue #7). */
class FinalTestFixesTest {

    private val h = ViewModelHarness()

    @After
    fun tearDown() = h.close()

    private val circuitStart =
        """{"t":"round_start","d":{"round_idx":0,"total_rounds":2,"time_s":30,"challenge":{"type":"energy_circuit",
        "prompt":"Ativa","params":{"energy_points":[{"id":"e1","x":0.25,"y":0.30,"radius":0.06}],
        "goal":{"x":0.80,"y":0.85,"radius":0.08},"hold_ms":1000}}}}"""

    @Test
    fun `B6 round expired num circuito nao mostra snackbar`() {
        val ws = h.joinLobby()
        ws.message(circuitStart)
        ws.message("""{"t":"round_end","d":{"round_idx":0,"scores":[{"name":"Ana","score":0}]}}""")
        assertEquals(Screen.ROUND_RESULT, h.ui.screen)
        ws.message("""{"t":"error","d":{"msg":"round expired"}}""")
        assertEquals(emptyList<String>(), h.snackbar)
        assertEquals(Screen.ROUND_RESULT, h.ui.screen)
    }

    @Test
    fun `B6 round expired na escolha multipla continua a avisar`() {
        val ws = h.joinLobby()
        ws.message(h.roundStart(0))
        ws.message("""{"t":"error","d":{"msg":"round expired"}}""")
        assertEquals(1, h.snackbar.size)
        assertEquals(Screen.WAITING, h.ui.screen)
    }

    @Test
    fun `B7 codigo de criacao em minusculas vai em maiusculas`() {
        h.vm.createAndJoin("lvl1", " tpsi ", "Ana")
        val body = h.posts.single { it.first.endsWith("/sessions") }.second
        assertTrue(body, body.contains("\"TPSI\""))
        assertEquals("ABC12", h.ui.roomCode)
    }

    @Test
    fun `B8 o campo do codigo filtra mas nao muda maiusculas`() {
        assertEquals("qwxyz", sanitizeRoomCode("qwxyz"))
        assertEquals("ab12c", sanitizeRoomCode("a b-12c9"))
        assertEquals("ABC12", GameViewModel.normalizeCode("abc12"))
    }

    @Test
    fun `B10 a tua resposta usa a letra do botao e nao o id`() {
        val c = Challenge(
            type = "multiple_choice",
            options = listOf(Option("a", "3"), Option("b", "4"), Option("c", "")),
        )
        assertEquals("B · 4", optionLabel(c, "b"))
        assertEquals("C", optionLabel(c, "c"))
        assertNull(optionLabel(c, "B"))
        assertEquals("A", optionLetter(0))
        assertEquals("27", optionLetter(26))
    }

    @Test
    fun `B11 separador nivel e codigo sobrevivem a um jogo`() {
        h.vm.setHomeTab(1)
        h.vm.selectLevel("lvl1")
        h.vm.setCreationCode(" TPSI ")
        val ws = h.joinLobby()
        ws.message(h.roundStart(0))
        ws.message("""{"t":"game_over","d":{"scores":[{"name":"Ana","score":10}]}}""")
        h.vm.leave()
        assertEquals(Screen.HOME, h.ui.screen)
        assertEquals(1, h.ui.home.tab)
        assertEquals("lvl1", h.ui.home.selectedLevelId)
        assertEquals("TPSI", h.ui.home.creationCode)
    }

    @Test
    fun `mudar de separador apaga o erro so quando muda`() {
        h.vm.joinExisting("ZZ", "Ana") // código inválido
        assertTrue(h.ui.home.error != null)
        h.vm.setHomeTab(0)
        assertTrue(h.ui.home.error != null)
        h.vm.setHomeTab(1)
        assertNull(h.ui.home.error)
    }
}
