package pt.ipt.tpsi.quizarena.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Erro apresentável ao utilizador (mensagem em português de Portugal). */
class ApiException(val userMessage: String, val httpCode: Int? = null) : Exception(userMessage)

/** Contexto do pedido, para escolher a mensagem certa para cada código HTTP. */
enum class ApiCall { LEVELS, CREATE, SESSION, START, RESULTS }

/**
 * Cliente dos endpoints HTTP (enunciado, secção 5.1).
 * Todas as chamadas são suspensas e executam em Dispatchers.IO (fora da main thread).
 * Não há retentativas automáticas: um erro é mostrado ao utilizador, que decide se tenta outra vez.
 */
class QuizApi(
    private val client: OkHttpClient,
    baseUrl: String,
    /** Dispatcher das chamadas bloqueantes; os testes podem trocá-lo para correrem sem threads extra. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val base: HttpUrl = baseUrl.toHttpUrl()
    private val jsonType = "application/json".toMediaType()

    suspend fun listLevels(): List<Level> =
        get(url("levels"), ListSerializer(Level.serializer()), ApiCall.LEVELS)

    suspend fun createSession(levelId: String, creationCode: String?): SessionInfo {
        val body = QuizJson.encodeToString(
            CreateSessionRequest.serializer(),
            CreateSessionRequest(levelId, creationCode?.trim()?.takeIf { it.isNotEmpty() }),
        )
        return post(url("sessions"), body, SessionInfo.serializer(), ApiCall.CREATE)
    }

    suspend fun getSession(code: String): SessionInfo =
        get(url("sessions", code), SessionInfo.serializer(), ApiCall.SESSION)

    suspend fun startSession(code: String): StartResponse =
        post(url("sessions", code, "start"), "{}", StartResponse.serializer(), ApiCall.START)

    suspend fun getResults(code: String): SessionResults =
        get(url("sessions", code, "results"), SessionResults.serializer(), ApiCall.RESULTS)

    private fun url(vararg segments: String): HttpUrl =
        base.newBuilder().apply { segments.forEach { addPathSegment(it) } }.build()

    private suspend fun <T> get(url: HttpUrl, de: DeserializationStrategy<T>, call: ApiCall): T =
        execute(
            Request.Builder().url(url).get().header("Content-Type", "application/json").build(),
            de, call,
        )

    private suspend fun <T> post(url: HttpUrl, json: String, de: DeserializationStrategy<T>, call: ApiCall): T =
        execute(Request.Builder().url(url).post(json.toRequestBody(jsonType)).build(), de, call)

    private suspend fun <T> execute(request: Request, de: DeserializationStrategy<T>, call: ApiCall): T =
        withContext(io) {
            try {
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw ApiException(messageFor(call, response.code, detailOf(text)), response.code)
                    }
                    try {
                        QuizJson.decodeFromString(de, text)
                    } catch (e: Exception) {
                        throw ApiException("Resposta inesperada do servidor.")
                    }
                }
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                throw ApiException("Sem ligação ao servidor. Verifica a tua ligação à Internet.")
            }
        }

    /** O FastAPI devolve normalmente {"detail": "..."} nos erros. */
    private fun detailOf(body: String): String = try {
        (QuizJson.parseToJsonElement(body) as? JsonObject)
            ?.jsonObject?.get("detail")
            ?.let { (it as? JsonPrimitive)?.content ?: it.toString() }
            .orEmpty()
    } catch (e: Exception) {
        ""
    }

    companion object {
        /** Mensagens amigáveis por código HTTP (enunciado, secção 5.1). */
        fun messageFor(call: ApiCall, code: Int, detail: String = ""): String {
            val d = detail.lowercase()
            return when {
                call == ApiCall.CREATE && code == 403 -> "Código de criação inválido"
                d.contains("expired") || code == 410 -> "Sessão expirada"
                d.contains("full") -> "Sala cheia"
                code == 404 && (call == ApiCall.LEVELS) -> "Lista de níveis indisponível"
                code == 404 && call == ApiCall.CREATE -> "Nível inexistente ou não publicado"
                code == 404 -> "Sala inexistente"
                code == 403 && call == ApiCall.START -> "Só o criador da sala pode começar o jogo"
                code == 403 -> "Acesso negado pelo servidor"
                code == 409 && call == ApiCall.START -> "O jogo já foi iniciado ou terminou"
                code == 409 -> "Pedido em conflito com o estado da sala"
                code == 400 || code == 422 -> "Pedido inválido"
                code == 429 -> "Demasiados pedidos. Aguarda um pouco e tenta outra vez."
                code in 500..599 -> "Erro no servidor. Tenta novamente daqui a pouco."
                else -> "Erro inesperado (HTTP $code)"
            }
        }
    }
}
