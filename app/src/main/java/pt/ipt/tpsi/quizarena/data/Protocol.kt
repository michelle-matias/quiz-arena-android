package pt.ipt.tpsi.quizarena.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

/**
 * Configuração JSON única da aplicação.
 * - ignoreUnknownKeys = true: obrigatório pelo enunciado (secção 3.1), garante compatibilidade
 *   futura quando o servidor acrescentar campos.
 * - coerceInputValues = true: um null num campo não-nulo usa o valor por omissão em vez de falhar.
 * - explicitNulls = false: campos opcionais a null não são enviados.
 */
val QuizJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = false
}

/** Envelope base de todas as mensagens WebSocket: {"t": "...", "d": {...}}. */
@Serializable
data class Envelope(
    val t: String,
    val d: JsonElement = JsonObject(emptyMap()),
)

// ---------- Cliente → Servidor (secção 5.2.1) ----------

@Serializable
data class JoinData(val name: String)

@Serializable
data class AnswerData(
    /** Identificador da opção (options[].id) — nunca o índice nem o texto. */
    val answer: String,
)

@Serializable
data class ProgressData(
    @SerialName("round_idx") val roundIdx: Int,
    val x: Double,
    val y: Double,
    val active: List<String>,
    val done: Boolean,
)

@Serializable
data class CircuitResultData(
    @SerialName("round_idx") val roundIdx: Int,
    /** Número de nós ativados (inteiro 0..64, nunca uma lista). */
    val activated: Int,
    val completed: Boolean,
    @SerialName("elapsed_ms") val elapsedMs: Long,
    val x: Double? = null,
    val y: Double? = null,
    val ts: Long? = null,
)

object ClientMessages {
    private fun <T> envelope(type: String, serializer: KSerializer<T>, data: T): String =
        QuizJson.encodeToString(
            Envelope.serializer(),
            Envelope(type, QuizJson.encodeToJsonElement(serializer, data)),
        )

    fun join(name: String): String = envelope("join", JoinData.serializer(), JoinData(name))

    fun answer(optionId: String): String =
        envelope("answer", AnswerData.serializer(), AnswerData(optionId))

    fun progress(data: ProgressData): String =
        envelope("progress", ProgressData.serializer(), data)

    fun circuitResult(data: CircuitResultData): String =
        envelope("circuit_result", CircuitResultData.serializer(), data)

    fun ping(): String = QuizJson.encodeToString(
        Envelope.serializer(),
        Envelope("ping", buildJsonObject { }),
    )
}

// ---------- Servidor → Cliente (secção 5.2.2) ----------

@Serializable
data class LobbyData(
    val host: String? = null,
    val players: List<PlayerScore> = emptyList(),
)

@Serializable
data class RoundStartData(
    @SerialName("round_idx") val roundIdx: Int,
    @SerialName("total_rounds") val totalRounds: Int = 0,
    /** O servidor envia decimais (ex.: 20.0), por isso é Double. */
    @SerialName("time_s") val timeS: Double = 0.0,
    val challenge: Challenge = Challenge(),
)

@Serializable
data class AnswerAckData(
    val accepted: Boolean = false,
    val round: Int? = null,
)

@Serializable
data class AnswerCountData(
    val answered: Int = 0,
    val total: Int = 0,
)

@Serializable
data class CircuitScoreData(
    @SerialName("round_idx") val roundIdx: Int? = null,
    val points: Int = 0,
)

@Serializable
data class RoundEndData(
    @SerialName("round_idx") val roundIdx: Int,
    @SerialName("correct_option") val correctOption: CorrectOption? = null,
    val scores: List<PlayerScore> = emptyList(),
)

@Serializable
data class GameOverData(
    val scores: List<PlayerScore> = emptyList(),
)

@Serializable
data class PlayerLeftData(
    val name: String = "",
    @SerialName("player_count") val playerCount: Int = 0,
)

@Serializable
data class ErrorData(
    val msg: String = "",
)

/** Eventos que a app reconhece. Tipos desconhecidos tornam-se [Unknown] e são ignorados. */
sealed interface ServerEvent {
    data class Lobby(val data: LobbyData) : ServerEvent
    data class State(val data: SessionInfo) : ServerEvent
    data class RoundStart(val data: RoundStartData) : ServerEvent
    data class AnswerAck(val data: AnswerAckData) : ServerEvent
    data class AnswerCount(val data: AnswerCountData) : ServerEvent
    data class CircuitScore(val data: CircuitScoreData) : ServerEvent
    data class RoundEnd(val data: RoundEndData) : ServerEvent
    data class GameOver(val data: GameOverData) : ServerEvent
    data class PlayerLeft(val data: PlayerLeftData) : ServerEvent
    data class Error(val data: ErrorData) : ServerEvent
    data object Pong : ServerEvent
    /** circuit_state e outros tipos não usados pela app móvel. */
    data class Unknown(val type: String) : ServerEvent

    companion object {
        /**
         * Converte o texto recebido num evento. Devolve null se a mensagem estiver
         * mal formada (nunca lança exceções para não derrubar a ligação).
         */
        fun parse(text: String): ServerEvent? = try {
            val env = QuizJson.decodeFromString(Envelope.serializer(), text)
            val d = env.d
            when (env.t) {
                "lobby" -> Lobby(QuizJson.decodeFromJsonElement(LobbyData.serializer(), d))
                "state" -> State(QuizJson.decodeFromJsonElement(SessionInfo.serializer(), d))
                "round_start" -> RoundStart(QuizJson.decodeFromJsonElement(RoundStartData.serializer(), d))
                "answer_ack" -> AnswerAck(QuizJson.decodeFromJsonElement(AnswerAckData.serializer(), d))
                "answer_count" -> AnswerCount(QuizJson.decodeFromJsonElement(AnswerCountData.serializer(), d))
                "circuit_score" -> CircuitScore(QuizJson.decodeFromJsonElement(CircuitScoreData.serializer(), d))
                "round_end" -> RoundEnd(QuizJson.decodeFromJsonElement(RoundEndData.serializer(), d))
                "game_over" -> GameOver(QuizJson.decodeFromJsonElement(GameOverData.serializer(), d))
                "player_left" -> PlayerLeft(QuizJson.decodeFromJsonElement(PlayerLeftData.serializer(), d))
                "error" -> Error(QuizJson.decodeFromJsonElement(ErrorData.serializer(), d))
                "pong" -> Pong
                else -> Unknown(env.t)
            }
        } catch (e: Exception) {
            null
        }
    }
}
