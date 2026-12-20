package pt.ipt.tpsi.quizarena.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Ciclo de vida do GameSocket: callbacks de ligações antigas nunca podem afetar a atual. */
@OptIn(ExperimentalCoroutinesApi::class)
class GameSocketTest {

    private val factory = FakeWebSocketFactory()
    private val socket = GameSocket(factory, "ws://localhost/ws/player")
    private val events = mutableListOf<SocketEvent>()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + Job())

    private val lobby = """{"t":"lobby","d":{"host":"Ana","players":[{"name":"Ana","score":0}]}}"""

    @Before
    fun collect() {
        scope.launch { socket.events.collect { events += it } }
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `abrir envia join e emite Opened da ligacao atual`() {
        val id = socket.connect("ABC12", "Ana")
        factory.last.open()
        assertEquals(listOf(SocketEvent.Opened(id)), events)
        assertEquals(listOf("""{"t":"join","d":{"name":"Ana"}}"""), factory.last.sent)
        assertTrue(socket.isCurrent(id))
    }

    @Test
    fun `socket antigo fecha depois de o novo ligar e nao afeta a nova ligacao`() {
        val first = socket.connect("ABC12", "Ana")
        val old = factory.last
        old.open()
        val second = socket.connect("ABC12", "Ana")
        val new = factory.last
        new.open()
        events.clear()

        assertEquals(listOf(GameSocket.NORMAL_CLOSURE), old.closeCodes)
        old.serverClosing()
        old.closed()

        assertTrue(events.isEmpty())
        assertFalse(socket.isCurrent(first))
        assertTrue(socket.isCurrent(second))
        assertTrue(socket.isOpen)
        assertTrue(socket.send("x"))
        assertEquals("x", new.sent.last())
        assertFalse(old.sent.contains("x"))
    }

    @Test
    fun `falha do socket antigo depois de religar e ignorada`() {
        socket.connect("ABC12", "Ana")
        val old = factory.last
        val second = socket.connect("ABC12", "Ana")
        factory.last.open()
        events.clear()

        old.fail()

        assertTrue(events.isEmpty())
        assertTrue(socket.isCurrent(second))
        assertTrue(socket.send("x"))
    }

    @Test
    fun `mensagem atrasada do socket antigo e descartada`() {
        socket.connect("ABC12", "Ana")
        val old = factory.last
        socket.connect("ABC12", "Ana")
        val new = factory.last
        events.clear()

        old.message(lobby)
        assertTrue(events.isEmpty())

        new.message(lobby)
        assertEquals(1, events.size)
        assertTrue(events.single() is SocketEvent.Message)
    }

    @Test
    fun `open atrasado do socket antigo nao envia join nem emite eventos`() {
        socket.connect("ABC12", "Ana")
        val old = factory.last
        socket.connect("ABC12", "Ana")
        events.clear()

        old.open()

        assertTrue(old.sent.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `varias religacoes seguidas deixam uma unica ligacao ativa`() {
        val ids = (1..5).map { socket.connect("ABC12", "Ana") }
        assertEquals(5, factory.sockets.size)
        assertEquals(listOf(factory.last), factory.notClosed)
        assertEquals(ids.distinct(), ids)
        assertEquals(listOf(ids.last()), ids.filter { socket.isCurrent(it) })

        // Todos os antigos acabam por fechar ou falhar, por qualquer ordem: nada é emitido.
        factory.sockets.dropLast(1).forEachIndexed { i, ws -> if (i % 2 == 0) ws.closed() else ws.fail() }
        assertTrue(events.isEmpty())
        assertTrue(socket.isOpen)
    }

    @Test
    fun `desligar de proposito nao emite Closed e religar depois funciona`() {
        val first = socket.connect("ABC12", "Ana")
        val old = factory.last
        old.open()
        events.clear()

        socket.disconnect()
        assertEquals(listOf(GameSocket.NORMAL_CLOSURE), old.closeCodes)
        assertFalse(socket.isCurrent(first))
        assertFalse(socket.isOpen)
        assertFalse(socket.send("x"))
        old.closed()
        assertTrue(events.isEmpty())

        val second = socket.connect("ABC12", "Ana")
        factory.last.open()
        assertEquals(listOf(SocketEvent.Opened(second)), events)
        assertTrue(socket.send("x"))
    }

    @Test
    fun `falha inesperada da ligacao ativa e reportada`() {
        val id = socket.connect("ABC12", "Ana")
        factory.last.open()
        events.clear()

        factory.last.fail(httpCode = 404)

        assertEquals(listOf<SocketEvent>(SocketEvent.Failure(id, "Sala inexistente")), events)
        assertFalse(socket.isOpen)
        assertFalse(socket.send("x"))
    }

    @Test
    fun `fecho pelo servidor da ligacao ativa e reportado com o codigo`() {
        val id = socket.connect("ABC12", "Ana")
        factory.last.open()
        events.clear()

        factory.last.serverClosing(GameSocket.ROOM_NOT_FOUND)
        factory.last.closed(GameSocket.ROOM_NOT_FOUND)

        assertEquals(listOf<SocketEvent>(SocketEvent.Closed(id, GameSocket.ROOM_NOT_FOUND, "")), events)
        assertFalse(socket.isOpen)
    }
}
