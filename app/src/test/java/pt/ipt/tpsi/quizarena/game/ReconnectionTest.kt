package pt.ipt.tpsi.quizarena.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Corrida entre o fecho assíncrono de um socket antigo e a ligação nova (revisão: GameViewModel
 * onConnectionLost / GameSocket onClosed). Corre com uma instância de GameSocket por ligação
 * (como na app) e com uma instância partilhada (o caso em que o fecho antigo chegava ao novo Flow).
 */
@RunWith(Parameterized::class)
class ReconnectionTest(private val sharedSocket: Boolean) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "socket partilhado = {0}")
        fun params() = listOf(false, true)
    }

    private val h = ViewModelHarness(sharedSocket)

    @After
    fun tearDown() = h.close()

    /** Perde a ligação e volta a entrar; devolve (socket antigo, socket novo). */
    private fun dropAndReconnect(): Pair<pt.ipt.tpsi.quizarena.data.FakeWebSocket, pt.ipt.tpsi.quizarena.data.FakeWebSocket> {
        val old = h.joinLobby()
        old.fail()
        assertEquals(Screen.DISCONNECTED, h.ui.screen)
        return old to h.reconnectToLobby()
    }

    @Test
    fun `fecho do socket antigo depois de religar nao desliga a ligacao nova`() {
        val old = h.joinLobby()
        h.vm.reconnect() // ex.: "Voltar a entrar" enquanto o socket antigo ainda está a fechar
        val new = h.ws
        new.open()
        new.message("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[]}}""")
        assertEquals(Screen.LOBBY, h.ui.screen)

        old.serverClosing()
        old.closed()

        assertEquals(Screen.LOBBY, h.ui.screen)
        assertEquals(listOf(new), h.factory.notClosed)
        new.message(h.roundStart(0))
        assertEquals(Screen.ROUND, h.ui.screen)
    }

    @Test
    fun `falha do socket antigo depois de religar e ignorada`() {
        val (old, new) = dropAndReconnect()
        old.fail()
        assertEquals(Screen.LOBBY, h.ui.screen)
        assertEquals(listOf(new), h.factory.notClosed)
    }

    @Test
    fun `mensagem atrasada do socket antigo nao altera o estado do jogo`() {
        val (old, _) = dropAndReconnect()
        old.message(h.roundStart(0))
        old.message("""{"t":"game_over","d":{"scores":[{"name":"Ana","score":99}]}}""")
        assertEquals(Screen.LOBBY, h.ui.screen)
        assertNull(h.ui.round)
        assertTrue(h.ui.finalScores.isEmpty())
    }

    @Test
    fun `varias tentativas seguidas de religar deixam uma so ligacao`() {
        h.joinLobby().fail()
        repeat(4) { h.vm.reconnect() }
        val sockets = h.factory.sockets
        assertEquals(listOf(sockets.last()), h.factory.notClosed)
        // As antigas terminam por qualquer ordem; a última abre normalmente.
        sockets.dropLast(1).forEach { it.closed(); it.fail() }
        sockets.last().open()
        sockets.last().message("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[]}}""")
        assertEquals(Screen.LOBBY, h.ui.screen)
        assertEquals(1, sockets.last().sent.count { it.contains("\"join\"") })
    }

    @Test
    fun `sair de proposito e voltar a entrar funciona`() {
        val old = h.joinLobby()
        h.vm.leave()
        assertEquals(Screen.HOME, h.ui.screen)
        assertEquals(listOf(1000), old.closeCodes)

        h.vm.joinExisting("ABC12", "Ana")
        val new = h.ws
        old.closed() // o fecho voluntário chega já com a ligação nova a abrir
        assertEquals(Screen.CONNECTING, h.ui.screen)
        new.open()
        new.message("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[]}}""")
        assertEquals(Screen.LOBBY, h.ui.screen)
    }

    @Test
    fun `falha inesperada da ligacao ativa mostra o ecra de ligacao perdida`() {
        val ws = h.joinLobby()
        ws.message(h.roundStart(0))
        ws.fail()
        assertEquals(Screen.DISCONNECTED, h.ui.screen)
        assertTrue(h.ui.canFetchResults)
    }

    @Test
    fun `fecho 4004 da ligacao ativa mostra sala inexistente`() {
        val ws = h.joinLobby()
        ws.closed(4004)
        assertEquals(Screen.HOME, h.ui.screen)
        assertEquals("Sala inexistente", h.ui.home.error)
    }
}
