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
    /** Separador, nível e código de criação escolhidos: ficam no ViewModel para sobreviverem ao jogo. */
    val tab: Int = 0,
    val selectedLevelId: String? = null,
    val creationCode: String = "",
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
) {
    /** Texto da opção escolhida (para o jogador ver o que respondeu), ou null. */
    val selectedOptionLabel: String?
        get() = optionLabel(challenge, selectedOptionId)
}

/**
 * "B · Abreu da Cunha" para a opção [optionId] do desafio, ou null se não existir.
 * A letra é a da posição da opção, a mesma que o botão mostra, e não o id do servidor
 * (que pode vir em minúsculas, ex.: "b").
 */
fun optionLabel(challenge: Challenge, optionId: String?): String? {
    if (optionId == null) return null
    val index = challenge.options.indexOfFirst { it.id == optionId }
    if (index < 0) return null
    val letter = optionLetter(index)
    val text = challenge.options[index].text
    return if (text.isBlank()) letter else "$letter · $text"
}

/** Letra mostrada no botão da opção na posição [index]: A, B, C… (ou o número, depois do Z). */
fun optionLetter(index: Int): String = if (index < 26) ('A' + index).toString() else "${index + 1}"

/** Lugares do pódio a desenhar: só os que têm jogador (no máximo 3). */
fun podiumPlaces(playerCount: Int): List<Int> = (1..minOf(3, playerCount)).toList()

data class RoundResult(
    val roundIdx: Int,
    val type: String,
    val correct: CorrectOption?,
    val myOptionId: String?,
    /** Texto da opção escolhida, para o mostrar no resultado. */
    val myOptionLabel: String? = null,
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
