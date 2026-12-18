package pt.ipt.tpsi.quizarena.game

import pt.ipt.tpsi.quizarena.data.Challenge
import pt.ipt.tpsi.quizarena.data.CorrectOption
import pt.ipt.tpsi.quizarena.data.Level
import pt.ipt.tpsi.quizarena.data.PlayerScore

enum class Screen { HOME, CONNECTING, LOBBY, ROUND, WAITING, ROUND_RESULT, GAME_OVER, DISCONNECTED }

data class HomeState(
    val levels: List<Level> = emptyList(),
    val levelsLoading: Boolean = false,
    val levelsError: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
)

data class RoundState(
    val roundIdx: Int,
    val totalRounds: Int,
    val challenge: Challenge,
    val timeS: Int,
    /** Instante (relógio monotónico, ms) em que a ronda termina localmente. */
    val endsAtMs: Long,
    val startedAtMs: Long,
    /** Opção escolhida em escolha múltipla (id), se houver. */
    val selectedOptionId: String? = null,
    /** true depois de enviar answer / circuit_result (envio único). */
    val submitted: Boolean = false,
    val timedOut: Boolean = false,
    /** Pontos atribuídos no circuito (circuit_score). */
    val circuitPoints: Int? = null,
    /** Nós ativados localmente no circuito (para o resumo). */
    val circuitActivated: Int = 0,
    val circuitCompleted: Boolean = false,
)

data class RoundResult(
    val roundIdx: Int,
    val type: String,
    val correct: CorrectOption?,
    val myOptionId: String?,
    val myScoreBefore: Int?,
    val myScoreAfter: Int?,
    val circuitPoints: Int?,
    val circuitActivated: Int,
    val circuitTotal: Int,
    val circuitCompleted: Boolean,
)

data class GameUiState(
    val screen: Screen = Screen.HOME,
    val home: HomeState = HomeState(),
    val playerName: String = "",
    val roomCode: String = "",
    /** A sessão foi criada nesta app (só então aparece "Começar Jogo"). */
    val isCreator: Boolean = false,
    val host: String? = null,
    val players: List<PlayerScore> = emptyList(),
    val starting: Boolean = false,
    val round: RoundState? = null,
    val answered: Int = 0,
    val answerTotal: Int = 0,
    val lastResult: RoundResult? = null,
    val scores: List<PlayerScore> = emptyList(),
    val finalScores: List<PlayerScore> = emptyList(),
    /** Mensagem do ecrã de desconexão/erro. */
    val disconnectMessage: String? = null,
    val canFetchResults: Boolean = false,
    val waitingForNextRound: Boolean = false,
)

/** Estado do circuito para desenho (atualizado ~60 vezes por segundo). */
data class CircuitUiState(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val activeCount: Int = 0,
    val holdFraction: Float = 0f,
    val onGoalPhase: Boolean = false,
    val completed: Boolean = false,
    val hasSensor: Boolean = true,
)
