package pt.ipt.tpsi.quizarena.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Envio da resposta de escolha múltipla (revisão: GameViewModel.answer). */
class AnswerSubmissionTest {

    private val h = ViewModelHarness()

    @After
    fun tearDown() = h.close()

    private val noConnection = "Não foi possível enviar a resposta (sem ligação)"

    private fun inRound(idx: Int = 0) = h.joinLobby().also {
        it.message(h.roundStart(idx))
        assertEquals(Screen.ROUND, h.ui.screen)
    }

    @Test
    fun `envio com sucesso marca a opcao e bloqueia`() {
        inRound()
        h.vm.answer("B")
        assertEquals(listOf("""{"t":"answer","d":{"answer":"B"}}"""), h.answersSent())
        assertEquals("B", h.ui.round!!.selectedOptionId)

        h.ws.message("""{"t":"answer_ack","d":{"accepted":true,"round":0}}""")
        assertTrue(h.ui.round!!.submitted)
        assertEquals(Screen.WAITING, h.ui.screen)
    }

    @Test
    fun `send a devolver false nao bloqueia a interface`() {
        val ws = inRound()
        ws.sendResult = { false }
        h.vm.answer("B")
        assertNull(h.ui.round!!.selectedOptionId)
        assertFalse(h.ui.round!!.submitted)
        assertEquals(Screen.ROUND, h.ui.screen)
        assertEquals(listOf(noConnection), h.snackbar)
    }

    @Test
    fun `depois de um envio falhado o jogador pode tentar outra vez`() {
        val ws = inRound()
        ws.sendResult = { false }
        h.vm.answer("A")
        ws.sendResult = { true }
        h.vm.answer("B")
        assertEquals(listOf("""{"t":"answer","d":{"answer":"B"}}"""), h.answersSent())
        assertEquals("B", h.ui.round!!.selectedOptionId)
    }

    @Test
    fun `toques rapidos seguidos enviam uma unica resposta`() {
        inRound()
        h.vm.answer("B"); h.vm.answer("A"); h.vm.answer("B"); h.vm.answer("A")
        assertEquals(1, h.answersSent().size)
        assertEquals("B", h.ui.round!!.selectedOptionId)
    }

    @Test
    fun `desconexao durante o envio deixa o ecra de ligacao perdida e religar comeca limpo`() {
        val ws = inRound()
        ws.sendResult = { ws.fail(); false } // o socket cai a meio do envio
        h.vm.answer("B")
        assertEquals(Screen.DISCONNECTED, h.ui.screen)

        val new = h.reconnectToLobby()
        assertEquals(Screen.LOBBY, h.ui.screen)
        new.message(h.roundStart(1))
        assertNull(h.ui.round!!.selectedOptionId)
        h.vm.answer("A")
        assertEquals(1, h.answersSent(new).size)
    }

    @Test
    fun `pergunta nova durante o envio nao herda a resposta da anterior`() {
        val ws = inRound(0)
        ws.sendResult = { ws.message(h.roundStart(1)); true } // round_start chega enquanto envia
        h.vm.answer("B")
        val r = h.ui.round!!
        assertEquals(1, r.roundIdx)
        assertNull(r.selectedOptionId)
        assertFalse(r.submitted)

        ws.sendResult = { true }
        h.vm.answer("A")
        assertEquals("""{"t":"answer","d":{"answer":"A"}}""", h.answersSent().last())
        assertEquals("A", h.ui.round!!.selectedOptionId)
    }

    @Test
    fun `pergunta nova repoe o estado de envio`() {
        val ws = inRound(0)
        h.vm.answer("B")
        ws.message("""{"t":"answer_ack","d":{"accepted":true,"round":0}}""")
        ws.message(h.roundStart(1))
        val r = h.ui.round!!
        assertNull(r.selectedOptionId)
        assertFalse(r.submitted)
        assertEquals(Screen.ROUND, h.ui.screen)
    }

    @Test
    fun `resposta depois do prazo nao e enviada`() {
        inRound()
        h.now += 30_000 // o prazo de 30 s já passou, mesmo que a UI ainda não tenha reparado
        h.vm.answer("B")
        assertTrue(h.answersSent().isEmpty())
        assertTrue(h.ui.round!!.timedOut)
        assertEquals(Screen.WAITING, h.ui.screen)
    }

    @Test
    fun `resposta recusada pelo servidor desbloqueia para nova escolha`() {
        val ws = inRound()
        h.vm.answer("B")
        ws.message("""{"t":"answer_ack","d":{"accepted":false,"round":0}}""")
        assertNull(h.ui.round!!.selectedOptionId)
        assertEquals(1, h.answersSent().size) // sem reenvio automático
        h.vm.answer("A")
        assertEquals(2, h.answersSent().size)
    }

    @Test
    fun `erro already answered passa para o ecra de espera`() {
        val ws = inRound()
        h.vm.answer("B")
        ws.message("""{"t":"error","d":{"msg":"already answered"}}""")
        assertTrue(h.ui.round!!.submitted)
        assertEquals(Screen.WAITING, h.ui.screen)
        h.vm.answer("A")
        assertEquals(1, h.answersSent().size)
    }
}
