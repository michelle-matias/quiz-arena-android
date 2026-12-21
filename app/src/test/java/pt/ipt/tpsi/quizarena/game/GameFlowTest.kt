package pt.ipt.tpsi.quizarena.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.ipt.tpsi.quizarena.data.GameSocket
import pt.ipt.tpsi.quizarena.data.QuizApi
import pt.ipt.tpsi.quizarena.data.QuizJson
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Teste de ponta a ponta contra um servidor falso (MockWebServer) que imita o contrato
 * do enunciado: HTTP + WebSocket. Corre em tempo real.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameFlowTest {

    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private lateinit var server: MockWebServer
    private val received = CopyOnWriteArrayList<String>()
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    @Volatile private var serverSocket: WebSocket? = null
    @Volatile private var createStatus = 201

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/ws/player") -> MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) { serverSocket = webSocket }
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            received += text
                            if (text.contains("\"join\"")) {
                                webSocket.send("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[{"name":"Ana","score":0}]}}""")
                                webSocket.send("""{"t":"lobby","d":{"host":"Ana","players":[{"name":"Ana","score":0}]}}""")
                            }
                        }
                    })
                    path == "/api/levels" -> json("""[{"id":"geral_01","name":"Cultura Geral","rounds_count":5}]""")
                    path == "/api/sessions" && request.method == "POST" ->
                        if (createStatus == 201) json("""{"code":"abc12","status":"lobby","mode":"test"}""", 201)
                        else json("""{"detail":"invalid code"}""", createStatus)
                    path == "/api/sessions/ABC12" -> json("""{"code":"ABC12","status":"lobby"}""")
                    path == "/api/sessions/NOPE1" -> json("""{"detail":"not found"}""", 404)
                    path == "/api/sessions/ABC12/start" -> json("""{"ok":true,"status":"active"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { serverSocket?.close(1000, null) }
        // O MockWebServer queixa-se de sockets WebSocket ainda abertos; não é relevante aqui.
        try { server.shutdown() } catch (_: java.io.IOException) { }
        Dispatchers.resetMain()
        main.close()
    }

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun newVm(): GameViewModel {
        val http = OkHttpClient()
        val base = server.url("/").toString()
        return GameViewModel(
            http = http,
            api = QuizApi(http, "${base}api/"),
            socketFactory = { GameSocket(http, base.replace("http://", "ws://") + "ws/player") },
            clock = { System.nanoTime() / 1_000_000 },
        )
    }

    private fun waitUntil(timeoutMs: Long = 3000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond()) {
            if (System.currentTimeMillis() > end) throw AssertionError("condição não cumprida a tempo")
            Thread.sleep(10)
        }
    }

    private fun sent(type: String) = received.filter {
        QuizJson.parseToJsonElement(it).jsonObject["t"]!!.jsonPrimitive.content == type
    }

    private fun createAndEnterLobby(vm: GameViewModel) {
        waitUntil { vm.ui.value.home.levels.isNotEmpty() }
        vm.createAndJoin("geral_01", "TPSI", "  Ana  ")
        waitUntil { vm.ui.value.screen == Screen.LOBBY }
    }

    @Test
    fun `criar sala, entrar no lobby e enviar join com o codigo na query string`() {
        val vm = newVm()
        createAndEnterLobby(vm)
        val create = requests.first { it.path == "/api/sessions" }
        assertTrue(create.getHeader("Content-Type")!!.startsWith("application/json"))
        assertTrue(create.body.readUtf8().contains("\"code\":\"TPSI\""))
        val ws = requests.first { it.path!!.startsWith("/ws/player") }
        assertEquals("/ws/player?code=ABC12", ws.path)
        assertEquals("""{"t":"join","d":{"name":"Ana"}}""", received.first())
        val s = vm.ui.value
        assertTrue(s.isCreator)
        assertEquals("ABC12", s.roomCode)
        assertEquals(listOf("Ana"), s.players.map { it.name })
    }

    @Test
    fun `codigo de criacao invalido mostra mensagem amigavel`() {
        createStatus = 403
        val vm = newVm()
        waitUntil { vm.ui.value.home.levels.isNotEmpty() }
        vm.createAndJoin("geral_01", "ERRADO", "Ana")
        waitUntil { vm.ui.value.home.error != null }
        assertEquals("Código de criação inválido", vm.ui.value.home.error)
    }

    @Test
    fun `sala inexistente mostra mensagem em portugues`() {
        val vm = newVm()
        vm.joinExisting("nope1", "Ana")
        waitUntil { vm.ui.value.home.error != null }
        assertEquals("Sala inexistente", vm.ui.value.home.error)
    }

    @Test
    fun `escolha multipla envia a resposta uma unica vez e ignora round_end de outra ronda`() {
        val vm = newVm()
        createAndEnterLobby(vm)
        serverSocket!!.send(
            """{"t":"round_start","d":{"round_idx":0,"total_rounds":2,"time_s":30,"challenge":{"type":"multiple_choice",
            "prompt":"P?","options":[{"id":"A","text":"a"},{"id":"B","text":"b"}],"params":{}}}}"""
        )
        waitUntil { vm.ui.value.screen == Screen.ROUND }
        vm.answer("B"); vm.answer("A"); vm.answer("B")
        waitUntil { sent("answer").isNotEmpty() }
        Thread.sleep(200)
        assertEquals(1, sent("answer").size)
        assertEquals("""{"t":"answer","d":{"answer":"B"}}""", sent("answer").single())

        serverSocket!!.send("""{"t":"answer_ack","d":{"accepted":true,"round":0}}""")
        waitUntil { vm.ui.value.screen == Screen.WAITING }
        // O ecrã de espera mostra a opção escolhida
        assertEquals("B · b", vm.ui.value.round!!.selectedOptionLabel)
        serverSocket!!.send("""{"t":"answer_count","d":{"answered":1,"total":3}}""")
        waitUntil { vm.ui.value.answered == 1 }

        // round_end de outra ronda: descartado
        serverSocket!!.send("""{"t":"round_end","d":{"round_idx":7,"scores":[]}}""")
        Thread.sleep(200)
        assertEquals(Screen.WAITING, vm.ui.value.screen)

        serverSocket!!.send(
            """{"t":"round_end","d":{"round_idx":0,"correct_option":{"ids":["B"],"texts":["b"],"id":"B","text":"b"},
            "scores":[{"name":"Ana","score":10}]}}"""
        )
        waitUntil { vm.ui.value.screen == Screen.ROUND_RESULT }
        assertEquals("B", vm.ui.value.lastResult!!.myOptionId)
        assertEquals("B · b", vm.ui.value.lastResult!!.myOptionLabel)
        assertEquals(10, vm.ui.value.scores.single().score)

        serverSocket!!.send("""{"t":"error","d":{"msg":"already answered"}}""")
        serverSocket!!.send("""{"t":"game_over","d":{"scores":[{"name":"Ana","score":10}]}}""")
        waitUntil { vm.ui.value.screen == Screen.GAME_OVER }
        vm.leave()
        assertEquals(Screen.HOME, vm.ui.value.screen)
    }

    @Test
    fun `circuito envia progress entre 10 e 15 Hz e nunca envia leituras do sensor`() {
        val vm = newVm()
        createAndEnterLobby(vm)
        serverSocket!!.send(
            """{"t":"round_start","d":{"round_idx":1,"total_rounds":2,"time_s":45,"challenge":{"type":"energy_circuit",
            "prompt":"Ativa","params":{"energy_points":[{"id":"e1","x":0.25,"y":0.30,"radius":0.06},
            {"id":"e2","x":0.70,"y":0.45,"radius":0.06},{"id":"e3","x":0.40,"y":0.75,"radius":0.06}],
            "goal":{"x":0.80,"y":0.85,"radius":0.08},"hold_ms":1000}}}}"""
        )
        waitUntil { vm.ui.value.screen == Screen.ROUND }
        // Sem answer_count nas rondas de circuito: não há contagem "0 de N" a mostrar
        assertEquals(0, vm.ui.value.answerTotal)
        vm.onAccelerometer(-3f, 2f)
        Thread.sleep(300) // aquecimento
        val before = sent("progress").size
        Thread.sleep(2000)
        val rate = (sent("progress").size - before) / 2.0
        assertTrue("taxa de progress = $rate Hz", rate in 10.0..15.0)

        val last = QuizJson.parseToJsonElement(sent("progress").last()).jsonObject["d"]!!.jsonObject
        assertEquals(setOf("round_idx", "x", "y", "active", "done"), last.keys)
        val x = last["x"]!!.jsonPrimitive.content.toDouble()
        assertTrue(x in 0.0..1.0)
        assertTrue(sent("circuit_result").isEmpty())

        // round_end com índice errado é ignorado; o correto termina a ronda e pára o envio
        serverSocket!!.send("""{"t":"round_end","d":{"round_idx":0,"scores":[]}}""")
        Thread.sleep(200)
        assertEquals(Screen.ROUND, vm.ui.value.screen)
        serverSocket!!.send("""{"t":"round_end","d":{"round_idx":1,"correct_option":{"ids":[],"texts":[],"id":null,"text":null},"scores":[{"name":"Ana","score":20}]}}""")
        waitUntil { vm.ui.value.screen == Screen.ROUND_RESULT }
        val count = sent("progress").size
        Thread.sleep(300)
        assertEquals(count, sent("progress").size)
        vm.leave()
    }

    @Test
    fun `aviso de jogador que saiu aparece no lobby mas nao no podio`() {
        val vm = newVm()
        val avisos = CopyOnWriteArrayList<String>()
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)
        scope.launch { vm.snackbar.collect { avisos += it } }
        try {
            createAndEnterLobby(vm)
            serverSocket!!.send("""{"t":"player_left","d":{"name":"Bruno","player_count":1}}""")
            waitUntil { avisos.isNotEmpty() }
            assertEquals(listOf("Bruno saiu da sala"), avisos.toList())

            serverSocket!!.send("""{"t":"game_over","d":{"scores":[{"name":"Ana","score":10},{"name":"Rui","score":5}]}}""")
            waitUntil { vm.ui.value.screen == Screen.GAME_OVER }
            serverSocket!!.send("""{"t":"player_left","d":{"name":"Rui","player_count":1}}""")
            Thread.sleep(300)
            assertEquals(listOf("Bruno saiu da sala"), avisos.toList())
            vm.leave()
        } finally {
            scope.cancel()
        }
    }
}
