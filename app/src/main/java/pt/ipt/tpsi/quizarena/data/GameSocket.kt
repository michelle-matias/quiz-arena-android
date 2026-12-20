package pt.ipt.tpsi.quizarena.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Tudo o que pode acontecer no canal WebSocket, exposto como um Flow.
 *
 * Cada evento traz o [connectionId] da ligação que o originou, para que quem o consome
 * possa confirmar com [GameSocket.isCurrent] que não vem de uma ligação já substituída.
 */
sealed interface SocketEvent {
    val connectionId: Long

    data class Opened(override val connectionId: Long) : SocketEvent
    data class Message(override val connectionId: Long, val event: ServerEvent) : SocketEvent
    /** Mensagem que não foi possível interpretar (é ignorada). */
    data class Malformed(override val connectionId: Long, val raw: String) : SocketEvent
    data class Closed(override val connectionId: Long, val code: Int, val reason: String) : SocketEvent
    data class Failure(override val connectionId: Long, val message: String) : SocketEvent
}

/**
 * Ligação ao canal ws://.../ws/player?code={CODE} (enunciado, secção 5.2).
 *
 * O OkHttp trata a rede nas suas próprias threads; os eventos são emitidos para um
 * SharedFlow que o ViewModel consome com corrotinas. Assim nada corre na main thread.
 *
 * Cada chamada a [connect] cria uma nova geração de ligação. Antes de fechar a ligação
 * anterior, a geração é invalidada, por isso os callbacks atrasados de um socket antigo
 * (open, message, closing, closed, failure) são ignorados e nunca afetam a ligação nova.
 * Um fecho voluntário ([disconnect]) também não emite eventos: só uma quebra inesperada
 * da ligação ativa chega ao ViewModel como [SocketEvent.Closed] ou [SocketEvent.Failure].
 */
class GameSocket(
    private val factory: WebSocket.Factory,
    private val playerUrl: String,
) {
    private val _events = MutableSharedFlow<SocketEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    /** Protege [generation] e [webSocket]; os callbacks do OkHttp chegam noutras threads. */
    private val lock = Any()
    private var generation = 0L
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
     * @return o identificador desta ligação (ver [isCurrent]).
     */
    fun connect(code: String, playerName: String): Long {
        val request = Request.Builder().url(buildUrl(code)).build()
        val joinMessage = ClientMessages.join(playerName)
        synchronized(lock) {
            closeCurrentLocked()
            val id = ++generation
            // newWebSocket só agenda a ligação: nenhum callback corre antes de sair deste bloco.
            webSocket = factory.newWebSocket(request, Listener(id, joinMessage))
            return id
        }
    }

    /** true se [connectionId] identifica a ligação atual (nem substituída nem fechada de propósito). */
    fun isCurrent(connectionId: Long): Boolean = synchronized(lock) { connectionId == generation }

    /** Envia texto; devolve false se o socket não estiver aberto ou recusar a mensagem. */
    fun send(text: String): Boolean = synchronized(lock) { webSocket?.send(text) ?: false }

    /** Fecho voluntário com o código padrão 1000. Os callbacks deste socket passam a ser ignorados. */
    fun disconnect() = synchronized(lock) { closeCurrentLocked() }

    val isOpen: Boolean get() = synchronized(lock) { webSocket != null }

    /** Invalida a geração atual ANTES de pedir o fecho assíncrono. */
    private fun closeCurrentLocked() {
        generation++
        val ws = webSocket ?: return
        webSocket = null
        ws.close(NORMAL_CLOSURE, "bye")
    }

    /**
     * Executa [block] e emite o evento só se [id] ainda for a ligação atual. Tudo acontece
     * dentro do lock, por isso depois de [disconnect] ou [connect] devolverem nenhum
     * evento da ligação antiga pode ser emitido.
     */
    private inline fun ifCurrent(id: Long, block: () -> SocketEvent?) = synchronized(lock) {
        if (id == generation) block()?.let { _events.tryEmit(it) }
    }

    private inner class Listener(private val id: Long, private val joinMessage: String) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            ifCurrent(id) {
                webSocket.send(joinMessage)
                SocketEvent.Opened(id)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            ifCurrent(id) {
                val event = ServerEvent.parse(text)
                if (event != null) SocketEvent.Message(id, event) else SocketEvent.Malformed(id, text)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            // Completa sempre o handshake de fecho (também num socket antigo) para libertar recursos.
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            ifCurrent(id) {
                if (this@GameSocket.webSocket === webSocket) this@GameSocket.webSocket = null
                SocketEvent.Closed(id, code, reason)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            ifCurrent(id) {
                if (this@GameSocket.webSocket === webSocket) this@GameSocket.webSocket = null
                // O servidor pode recusar o handshake (ex.: 4004 é enviado como fecho, mas
                // um 403/404 no upgrade chega aqui).
                val msg = when (response?.code) {
                    404 -> "Sala inexistente"
                    403 -> "Acesso recusado pelo servidor"
                    else -> t.message ?: "Falha de ligação"
                }
                SocketEvent.Failure(id, msg)
            }
        }
    }

    companion object {
        const val NORMAL_CLOSURE = 1000
        const val ROOM_NOT_FOUND = 4004
    }
}
