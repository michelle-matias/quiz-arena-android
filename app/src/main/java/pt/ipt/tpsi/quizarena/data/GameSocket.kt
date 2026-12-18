package pt.ipt.tpsi.quizarena.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Tudo o que pode acontecer no canal WebSocket, exposto como um Flow. */
sealed interface SocketEvent {
    data object Opened : SocketEvent
    data class Message(val event: ServerEvent) : SocketEvent
    /** Mensagem que não foi possível interpretar (é ignorada). */
    data class Malformed(val raw: String) : SocketEvent
    data class Closed(val code: Int, val reason: String) : SocketEvent
    data class Failure(val message: String) : SocketEvent
}

/**
 * Ligação ao canal ws://.../ws/player?code={CODE} (enunciado, secção 5.2).
 *
 * O OkHttp trata a rede nas suas próprias threads; os eventos são emitidos para um
 * SharedFlow que o ViewModel consome com corrotinas. Assim nada corre na main thread.
 */
class GameSocket(
    private val client: OkHttpClient,
    private val playerUrl: String,
) {
    private val _events = MutableSharedFlow<SocketEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    /** Constrói o URL com o código na query string (nunca no caminho). */
    fun buildUrl(code: String): String =
        playerUrl.replaceFirst("ws://", "http://").replaceFirst("wss://", "https://")
            .toHttpUrl().newBuilder()
            .addQueryParameter("code", code)
            .build()
            .toString()
            .replaceFirst("http://", "ws://")
            .replaceFirst("https://", "wss://")

    /**
     * Abre o socket e envia o join imediatamente após a abertura
     * (o servidor não envia welcome; secção 5.2).
     */
    fun connect(code: String, playerName: String) {
        disconnect()
        val request = Request.Builder().url(buildUrl(code)).build()
        val joinMessage = ClientMessages.join(playerName)
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(joinMessage)
                _events.tryEmit(SocketEvent.Opened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = ServerEvent.parse(text)
                _events.tryEmit(if (event != null) SocketEvent.Message(event) else SocketEvent.Malformed(text))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(NORMAL_CLOSURE, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (this@GameSocket.webSocket === webSocket) this@GameSocket.webSocket = null
                _events.tryEmit(SocketEvent.Closed(code, reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (this@GameSocket.webSocket === webSocket) this@GameSocket.webSocket = null
                // O servidor pode recusar o handshake (ex.: 4004 é enviado como fecho, mas
                // um 403/404 no upgrade chega aqui).
                val msg = when (response?.code) {
                    404 -> "Sala inexistente"
                    403 -> "Acesso recusado pelo servidor"
                    else -> t.message ?: "Falha de ligação"
                }
                _events.tryEmit(SocketEvent.Failure(msg))
            }
        })
    }

    /** Envia texto; devolve false se o socket não estiver aberto. */
    fun send(text: String): Boolean = webSocket?.send(text) ?: false

    /** Fecho voluntário com o código padrão 1000. */
    fun disconnect() {
        val ws = webSocket ?: return
        webSocket = null
        ws.close(NORMAL_CLOSURE, "bye")
    }

    val isOpen: Boolean get() = webSocket != null

    companion object {
        const val NORMAL_CLOSURE = 1000
        const val ROOM_NOT_FOUND = 4004
    }
}
