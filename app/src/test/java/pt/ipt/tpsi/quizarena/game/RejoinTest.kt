package pt.ipt.tpsi.quizarena.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reentrada a meio do jogo (issue #4) e recuperação ao voltar do segundo plano (issue #5).
 * O servidor real envia `lobby` antes de `state` quando alguém entra.
 */
class RejoinTest {

    private val h = ViewModelHarness()

    @After
    fun tearDown() = h.close()

    private val lobbyMsg = """{"t":"lobby","d":{"host":"Ana","players":[{"name":"Ana","score":0},{"name":"Rui","score":0}]}}"""
    private fun stateMsg(status: String) =
        """{"t":"state","d":{"code":"ABC12","status":"$status","host":"Ana","players":[{"name":"Ana","score":0},{"name":"Rui","score":0}]}}"""

    @Test
    fun `reentrada a meio do jogo vai para a espera e nao para o lobby`() {
        val ws = h.joinLobby()
        ws.message(h.roundStart(0))
        ws.fail()
        assertEquals(Screen.DISCONNECTED, h.ui.screen)

        h.vm.reconnect()
        val novo = h.ws
        novo.open()
        novo.message(lobbyMsg)
        novo.message(stateMsg("active"))
        assertEquals(Screen.WAITING, h.ui.screen)
        assertTrue(h.ui.waitingForNextRound)

        novo.message(h.roundStart(1))
        assertEquals(Screen.ROUND, h.ui.screen)
        assertEquals(1, h.ui.round!!.roundIdx)
    }

    @Test
    fun `entrar pelo codigo num jogo a decorrer vai para a espera`() {
        h.vm.joinExisting("ABC12", "Rui")
        val ws = h.ws
        ws.open()
        ws.message(lobbyMsg)
        ws.message(stateMsg("active"))
        assertEquals(Screen.WAITING, h.ui.screen)
        assertTrue(h.ui.waitingForNextRound)
    }

    @Test
    fun `state active mais tarde no lobby nao muda de ecra`() {
        val ws = h.joinLobby() // primeiro state: lobby
        ws.message(stateMsg("active"))
        assertEquals(Screen.LOBBY, h.ui.screen)
        ws.message(h.roundStart(0))
        assertEquals(Screen.ROUND, h.ui.screen)
    }

    @Test
    fun `voltar ao primeiro plano com a ligacao perdida volta a entrar sozinho`() {
        val ws = h.joinLobby()
        ws.message(h.roundStart(0))
        ws.fail() // a rede foi cortada em segundo plano
        val antes = h.factory.sockets.size

        h.vm.onAppForeground()
        assertEquals(antes + 1, h.factory.sockets.size)
        assertEquals(Screen.CONNECTING, h.ui.screen)
        assertEquals("ABC12", h.ui.roomCode)
        assertTrue(h.ws.request().url.toString().contains("code=ABC12"))

        h.ws.open()
        h.ws.message(lobbyMsg)
        h.ws.message(stateMsg("active"))
        assertEquals(Screen.WAITING, h.ui.screen)
    }

    @Test
    fun `voltar ao primeiro plano sem ligacao perdida nao faz nada`() {
        h.joinLobby()
        val antes = h.factory.sockets.size
        h.vm.onAppForeground()
        assertEquals(antes, h.factory.sockets.size)
        assertEquals(Screen.LOBBY, h.ui.screen)

        h.vm.leave()
        h.vm.onAppForeground()
        assertEquals(antes, h.factory.sockets.size)
        assertEquals(Screen.HOME, h.ui.screen)
    }

    @Test
    fun `reentrada que falha fica no ecra de ligacao perdida com o codigo`() {
        val ws = h.joinLobby()
        ws.fail()
        h.vm.reconnect()
        h.ws.fail("Unable to resolve host") // a rede ainda não voltou
        assertEquals(Screen.DISCONNECTED, h.ui.screen)
        assertEquals("ABC12", h.ui.roomCode)

        // tentar outra vez continua a funcionar
        h.vm.reconnect()
        h.ws.open()
        h.ws.message(stateMsg("lobby"))
        assertEquals(Screen.LOBBY, h.ui.screen)
    }

    @Test
    fun `primeira entrada que falha continua a voltar ao inicio`() {
        h.vm.joinExisting("ABC12", "Rui")
        h.ws.fail("Unable to resolve host")
        assertEquals(Screen.HOME, h.ui.screen)
    }

    @Test
    fun `reentrada num jogo que ja terminou nao volta ao inicio`() {
        val ws = h.joinLobby()
        ws.fail()
        h.vm.reconnect()
        h.ws.open()
        h.ws.message(stateMsg("finished"))
        assertEquals(Screen.DISCONNECTED, h.ui.screen)
        assertEquals("ABC12", h.ui.roomCode)
        assertTrue(h.ui.canFetchResults)
    }
}
