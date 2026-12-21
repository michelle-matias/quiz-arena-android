package pt.ipt.tpsi.quizarena.data

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.IOException

/**
 * WebSocket falso, controlado pelo teste: nada vai para a rede e cada callback do OkHttp
 * (open, message, closing, closed, failure) é disparado à mão, na ordem que o teste quiser.
 */
class FakeWebSocket(
    private val request: Request,
    val listener: WebSocketListener,
) : WebSocket {
    val sent = mutableListOf<String>()
    val closeCodes = mutableListOf<Int>()

    /** Resultado de send(); por omissão aceita tudo, como um socket aberto. */
    var sendResult: (String) -> Boolean = { true }

    override fun request(): Request = request
    override fun queueSize(): Long = 0
    override fun send(text: String): Boolean = sendResult(text).also { if (it) sent += text }
    override fun send(bytes: ByteString): Boolean = false
    override fun close(code: Int, reason: String?): Boolean { closeCodes += code; return true }
    override fun cancel() = Unit

    val closeRequested: Boolean get() = closeCodes.isNotEmpty()

    /** true depois de o OkHttp reportar o fim do socket (onClosed ou onFailure). */
    var terminated = false; private set

    private fun response(code: Int = 101) = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("").build()

    fun open() = listener.onOpen(this, response())
    fun message(text: String) = listener.onMessage(this, text)
    fun serverClosing(code: Int = 1000) = listener.onClosing(this, code, "")
    fun closed(code: Int = 1000) { terminated = true; listener.onClosed(this, code, "") }
    fun fail(message: String = "Connection reset", httpCode: Int? = null) {
        terminated = true
        listener.onFailure(this, IOException(message), httpCode?.let { response(it) })
    }
}

/** Fábrica falsa: guarda todos os sockets criados, pela ordem. */
class FakeWebSocketFactory : WebSocket.Factory {
    val sockets = mutableListOf<FakeWebSocket>()
    val last: FakeWebSocket get() = sockets.last()

    /** Sockets que ninguém mandou fechar e que ainda não terminaram (deve haver no máximo um). */
    val notClosed: List<FakeWebSocket> get() = sockets.filterNot { it.closeRequested || it.terminated }

    override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket =
        FakeWebSocket(request, listener).also { sockets += it }
}
