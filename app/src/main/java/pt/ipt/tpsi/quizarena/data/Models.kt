package pt.ipt.tpsi.quizarena.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Modelos de dados do contrato HTTP e WebSocket (enunciado, secção 5).
 * Todos os campos que não sejam estritamente necessários têm valor por omissão,
 * para que a app continue a funcionar se o servidor omitir ou acrescentar campos.
 */

// ---------- HTTP ----------

@Serializable
data class Level(
    val id: String,
    val name: String = "",
    /** O servidor real usa "title" e "rounds"; "name" e "rounds_count" ficam por compatibilidade. */
    val title: String = "",
    val description: String? = null,
    @SerialName("rounds_count") val roundsCount: Int = 0,
    val rounds: Int = 0,
) {
    val displayName: String get() = title.ifBlank { name }.ifBlank { id }
    val displayRounds: Int get() = if (rounds > 0) rounds else roundsCount
}

@Serializable
data class CreateSessionRequest(
    @SerialName("level_id") val levelId: String,
    /** Código de criação fornecido pelo docente (opcional). */
    val code: String? = null,
)

@Serializable
data class PlayerScore(
    val name: String = "",
    val score: Int = 0,
)

@Serializable
data class SessionInfo(
    val code: String = "",
    @SerialName("level_id") val levelId: String? = null,
    val mode: String? = null,
    val status: String = "",
    @SerialName("player_count") val playerCount: Int = 0,
    @SerialName("max_players") val maxPlayers: Int = 0,
    @SerialName("current_round") val currentRound: Int = 0,
    val host: String? = null,
    val players: List<PlayerScore> = emptyList(),
)

@Serializable
data class StartResponse(
    val ok: Boolean = false,
    val status: String? = null,
)

@Serializable
data class SessionResults(
    val code: String = "",
    val status: String = "",
    val scores: List<PlayerScore> = emptyList(),
)

// ---------- Desafios (round_start.challenge) ----------

object ChallengeType {
    const val MULTIPLE_CHOICE = "multiple_choice"
    const val ENERGY_CIRCUIT = "energy_circuit"
    /** Verdadeiro/Falso: chega com options[] e responde-se como a escolha múltipla. */
    const val TRUE_FALSE = "true_false"

    fun isChoice(type: String): Boolean = type == MULTIPLE_CHOICE || type == TRUE_FALSE
}

@Serializable
data class Option(
    val id: String,
    val text: String = "",
)

@Serializable
data class EnergyPoint(
    val id: String,
    val x: Double,
    val y: Double,
    val radius: Double,
)

@Serializable
data class Goal(
    val x: Double,
    val y: Double,
    val radius: Double,
)

/**
 * Apenas os parâmetros do Circuito de Energia são lidos. Em escolha múltipla
 * o atributo params é ignorado (secção 6.1), por isso todos os campos são opcionais.
 */
@Serializable
data class ChallengeParams(
    @SerialName("energy_points") val energyPoints: List<EnergyPoint> = emptyList(),
    val goal: Goal? = null,
    @SerialName("hold_ms") val holdMs: Long = DEFAULT_HOLD_MS,
) {
    companion object {
        const val DEFAULT_HOLD_MS = 1000L
        const val MIN_HOLD_MS = 200L
        const val MAX_HOLD_MS = 5000L
    }
}

@Serializable
data class Challenge(
    val id: String = "",
    val type: String = "",
    val prompt: String = "",
    val description: String? = null,
    @SerialName("time_s") val timeS: Double? = null,
    val options: List<Option> = emptyList(),
    val params: ChallengeParams = ChallengeParams(),
)

@Serializable
data class CorrectOption(
    val ids: List<String> = emptyList(),
    val texts: List<String> = emptyList(),
    val id: String? = null,
    val text: String? = null,
)
