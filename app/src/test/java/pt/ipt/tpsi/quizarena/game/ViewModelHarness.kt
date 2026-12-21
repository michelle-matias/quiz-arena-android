package pt.ipt.tpsi.quizarena.game

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import pt.ipt.tpsi.quizarena.data.FakeWebSocket
import pt.ipt.tpsi.quizarena.data.FakeWebSocketFactory
import pt.ipt.tpsi.quizarena.data.GameSocket
import pt.ipt.tpsi.quizarena.data.QuizApi
import pt.ipt.tpsi.quizarena.data.QuizJson

/**
 * GameViewModel sem rede nem threads: o HTTP responde a partir de um interceptor, o WebSocket
 * é o [FakeWebSocketFactory] e todas as corrotinas correm de imediato na thread do teste.
 * O relógio é controlado pelo teste.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelHarness(
    /** true: o ViewModel reutiliza sempre a mesma instância de GameSocket. */
    sharedSocket: Boolean = false,
) {
    private val dispatcher = UnconfinedTestDispatcher()
    val factory = FakeWebSocketFactory()
    var now = 1_000_000L
    val snackbar = mutableListOf<String>()
    /** Corpos dos pedidos HTTP POST, por caminho (ex.: "/api/sessions"). */
    val posts = mutableListOf<Pair<String, String>>()
    private val scope = CoroutineScope(dispatcher + Job())
    val vm: GameViewModel

    init {
        Dispatchers.setMain(dispatcher)
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            chain.request().body?.let { b ->
                val buf = okio.Buffer(); b.writeTo(buf); posts += path to buf.readUtf8()
            }
            val (code, body) = when {
                path.endsWith("/levels") -> 200 to "[]"
                path.endsWith("/sessions") -> 200 to """{"code":"ABC12","status":"lobby"}"""
                path.contains("/sessions/") -> 200 to """{"code":"ABC12","status":"lobby"}"""
                else -> 404 to "{}"
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val shared = GameSocket(factory, "ws://localhost/ws/player")
        vm = GameViewModel(
            http = http,
            api = QuizApi(http, "http://localhost/api/", io = dispatcher),
            socketFactory = { if (sharedSocket) shared else GameSocket(factory, "ws://localhost/ws/player") },
            clock = { now },
            wallClock = { now },
            circuitDispatcher = dispatcher,
        )
        scope.launch { vm.snackbar.collect { snackbar += it } }
    }

    val ui get() = vm.ui.value
    val ws: FakeWebSocket get() = factory.last

    /** Entra na sala ABC12 e chega ao lobby através do socket atual. */
    fun joinLobby(): FakeWebSocket {
        vm.joinExisting("ABC12", "Ana")
        val s = factory.last
        s.open()
        s.message("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[{"name":"Ana","score":0}]}}""")
        return s
    }

    fun reconnectToLobby(): FakeWebSocket {
        vm.reconnect()
        val s = factory.last
        s.open()
        s.message("""{"t":"state","d":{"code":"ABC12","status":"lobby","host":"Ana","players":[{"name":"Ana","score":0}]}}""")
        return s
    }

    fun roundStart(idx: Int, timeS: Int = 30) =
        """{"t":"round_start","d":{"round_idx":$idx,"total_rounds":3,"time_s":$timeS,"challenge":{"type":"multiple_choice",
        "prompt":"P$idx?","options":[{"id":"A","text":"a"},{"id":"B","text":"b"}],"params":{}}}}"""

    fun answersSent(ws: FakeWebSocket = this.ws) = ws.sent.filter {
        QuizJson.parseToJsonElement(it).jsonObject["t"]!!.jsonPrimitive.content == "answer"
    }

    fun close() {
        vm.leave()
        scope.cancel()
        Dispatchers.resetMain()
    }
}
