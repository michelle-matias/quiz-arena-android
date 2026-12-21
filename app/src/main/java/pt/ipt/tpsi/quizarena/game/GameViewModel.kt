package pt.ipt.tpsi.quizarena.game

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import pt.ipt.tpsi.quizarena.BuildConfig
import pt.ipt.tpsi.quizarena.data.ApiException
import pt.ipt.tpsi.quizarena.data.ChallengeType
import pt.ipt.tpsi.quizarena.data.CircuitResultData
import pt.ipt.tpsi.quizarena.data.ClientMessages
import pt.ipt.tpsi.quizarena.data.GameSocket
import pt.ipt.tpsi.quizarena.data.Goal
import pt.ipt.tpsi.quizarena.data.PlayerScore
import pt.ipt.tpsi.quizarena.data.ProgressData
import pt.ipt.tpsi.quizarena.data.QuizApi
import pt.ipt.tpsi.quizarena.data.RoundStartData
import pt.ipt.tpsi.quizarena.data.ServerEvent
import pt.ipt.tpsi.quizarena.data.SocketEvent
import java.util.concurrent.TimeUnit

/**
 * Coordena o jogo: pedidos HTTP, canal WebSocket, estados dos ecrãs e o Circuito de Energia.
 * O servidor é a autoridade: a app nunca calcula pontuações, só mostra o que recebe.
 */
class GameViewModel(
    private val http: OkHttpClient = defaultClient(),
    private val api: QuizApi = QuizApi(http, BuildConfig.API_BASE_URL),
    private val socketFactory: () -> GameSocket = {
        // Sem timeout de leitura no WebSocket: a ligação mantém-se viva com pings.
        GameSocket(http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build(), BuildConfig.WS_PLAYER_URL)
    },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClock: () -> Long = { System.currentTimeMillis() },
    private val circuitDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _ui = MutableStateFlow(GameUiState())
    val ui: StateFlow<GameUiState> = _ui.asStateFlow()

    private val _circuit = MutableStateFlow(CircuitUiState())
    val circuit: StateFlow<CircuitUiState> = _circuit.asStateFlow()

    /** Mensagens curtas e não intrusivas (Snackbar). */
    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private var socket: GameSocket? = null
    private var socketJob: Job? = null
    private var pingJob: Job? = null
    private var circuitJob: Job? = null
    private var engine: CircuitEngine? = null
    private var joined = false
    private var leaving = false
    /** true até chegar o primeiro `state` desta ligação (diz se o jogo já está a decorrer). */
    private var awaitingFirstState = false
    /** A ligação atual é uma reentrada na mesma sala (manual ou automática). */
    private var rejoining = false

    @Volatile private var tiltX = 0.0
    @Volatile private var tiltY = 0.0

    init {
        loadLevels()
    }

    // ------------------------------------------------------------------ Ecrã inicial

    fun loadLevels() {
        _ui.update { it.copy(home = it.home.copy(levelsLoading = true, levelsError = null)) }
        viewModelScope.launch {
            try {
                val levels = api.listLevels()
                _ui.update { it.copy(home = it.home.copy(levels = levels, levelsLoading = false)) }
            } catch (e: ApiException) {
                _ui.update { it.copy(home = it.home.copy(levelsLoading = false, levelsError = e.userMessage)) }
            }
        }
    }

    fun clearHomeError() = _ui.update { it.copy(home = it.home.copy(error = null)) }

    /** Muda de separador no ecrã inicial; o erro do outro separador deixa de fazer sentido. */
    fun setHomeTab(tab: Int) = _ui.update {
        if (it.home.tab == tab) it else it.copy(home = it.home.copy(tab = tab, error = null))
    }

    fun selectLevel(levelId: String) = _ui.update { it.copy(home = it.home.copy(selectedLevelId = levelId)) }

    fun setCreationCode(raw: String) = _ui.update { it.copy(home = it.home.copy(creationCode = raw.trim().take(32))) }

    /** Entrar numa sala existente através do código. */
    fun joinExisting(rawCode: String, rawName: String) {
        val name = validateName(rawName) ?: return
        val code = normalizeCode(rawCode)
        if (!isValidCode(code)) {
            setHomeError("O código da sala tem 5 caracteres (letras e números).")
            return
        }
        _ui.update { it.copy(home = it.home.copy(busy = true, error = null)) }
        viewModelScope.launch {
            // Verificação prévia: mensagens claras para sala inexistente/terminada.
            val info = try {
                api.getSession(code)
            } catch (e: ApiException) {
                if (e.httpCode != null) {
                    setHomeError(e.userMessage); return@launch
                }
                null // sem rede para o pré-teste: tenta o WebSocket na mesma
            }
            if (info?.status == "finished") {
                setHomeError("Sessão já terminada"); return@launch
            }
            connect(code, name, isCreator = false)
        }
    }

    /** Criar uma sala de teste a partir de um nível público e entrar nela. */
    fun createAndJoin(levelId: String?, creationCode: String, rawName: String) {
        val name = validateName(rawName) ?: return
        if (levelId == null) {
            setHomeError("Escolhe um nível para criar a sala."); return
        }
        _ui.update { it.copy(home = it.home.copy(busy = true, error = null)) }
        viewModelScope.launch {
            try {
                // O código do docente é em maiúsculas ("TPSI"); o servidor distingue maiúsculas.
                val session = api.createSession(levelId, normalizeCreationCode(creationCode))
                connect(normalizeCode(session.code), name, isCreator = true)
            } catch (e: ApiException) {
                setHomeError(e.userMessage)
            }
        }
    }

    private fun validateName(raw: String): String? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> { setHomeError("Indica o teu nome ou alcunha."); null }
            name.length > MAX_NAME -> { setHomeError("O nome pode ter no máximo $MAX_NAME caracteres."); null }
            else -> name
        }
    }

    private fun setHomeError(msg: String) =
        _ui.update { it.copy(screen = Screen.HOME, home = it.home.copy(busy = false, error = msg)) }

    // ------------------------------------------------------------------ WebSocket

    private fun connect(code: String, name: String, isCreator: Boolean, rejoin: Boolean = false) {
        closeSocket()
        leaving = false
        joined = false
        awaitingFirstState = true
        rejoining = rejoin
        _ui.update {
            GameUiState(
                screen = Screen.CONNECTING,
                home = it.home.copy(busy = false, error = null),
                playerName = name,
                roomCode = code,
                isCreator = isCreator,
            )
        }
        val s = socketFactory()
        socket = s
        // Subscreve antes de ligar, para não perder o Opened. Os eventos chegam aqui de forma
        // assíncrona: cada um é validado contra o socket e a ligação atuais (ver onSocketEvent).
        socketJob = viewModelScope.launch {
            s.events.collect { onSocketEvent(s, it) }
        }
        s.connect(code, name)
        pingJob = viewModelScope.launch {
            while (isActive) {
                delay(PING_INTERVAL_MS)
                s.send(ClientMessages.ping())
            }
        }
    }

    private fun onSocketEvent(source: GameSocket, ev: SocketEvent) {
        // Eventos de um socket já substituído ou fechado de propósito nunca mexem no estado atual.
        if (source !== socket || !source.isCurrent(ev.connectionId)) return
        when (ev) {
            is SocketEvent.Opened -> Unit // o join já foi enviado pelo GameSocket
            is SocketEvent.Message -> onServerEvent(ev.event)
            is SocketEvent.Malformed -> Unit // ignorado
            is SocketEvent.Closed -> onConnectionLost(ev.code, null)
            is SocketEvent.Failure -> onConnectionLost(null, ev.message)
        }
    }

    internal fun onServerEvent(e: ServerEvent) {
        when (e) {
            is ServerEvent.State -> {
                joined = true
                val first = awaitingFirstState
                awaitingFirstState = false
                val d = e.data
                _ui.update {
                    it.copy(
                        roomCode = d.code.ifBlank { it.roomCode },
                        host = d.host ?: it.host,
                        players = d.players.ifEmpty { it.players },
                    )
                }
                when (d.status) {
                    "finished" -> if (rejoining) {
                        // O jogo acabou enquanto estava fora: mostra os resultados finais.
                        leaving = true
                        closeSocket()
                        _ui.update { it.copy(screen = Screen.DISCONNECTED, disconnectMessage = "O jogo terminou.", canFetchResults = true) }
                        fetchResults()
                    } else {
                        fatal("Sessão já terminada")
                    }
                    // O servidor envia `lobby` antes de `state`, por isso ao entrar a meio do jogo
                    // o ecrã já pode ser LOBBY: o primeiro `state` desta ligação é que decide.
                    "active" -> if (_ui.value.screen == Screen.CONNECTING ||
                        (first && _ui.value.screen == Screen.LOBBY)
                    ) {
                        _ui.update { it.copy(screen = Screen.WAITING, waitingForNextRound = true) }
                    }
                    else -> if (_ui.value.screen == Screen.CONNECTING) {
                        _ui.update { it.copy(screen = Screen.LOBBY) }
                    }
                }
            }

            is ServerEvent.Lobby -> _ui.update {
                it.copy(
                    host = e.data.host ?: it.host,
                    players = e.data.players,
                    screen = if (it.screen == Screen.CONNECTING) Screen.LOBBY else it.screen,
                )
            }

            is ServerEvent.PlayerLeft -> {
                _ui.update { s -> s.copy(players = s.players.filterNot { it.name == e.data.name }) }
                // No pódio toda a gente sai: o aviso não interessa e tapava o botão "Sair".
                if (e.data.name.isNotBlank() && _ui.value.screen != Screen.GAME_OVER) {
                    _snackbar.tryEmit("${e.data.name} saiu da sala")
                }
            }

            is ServerEvent.RoundStart -> onRoundStart(e.data)

            is ServerEvent.AnswerAck -> {
                val r = _ui.value.round ?: return
                if (e.data.round != null && e.data.round != r.roundIdx) return
                if (e.data.accepted) {
                    _ui.update { s ->
                        s.copy(
                            round = s.round?.copy(submitted = true),
                            screen = if (s.screen == Screen.ROUND) Screen.WAITING else s.screen,
                        )
                    }
                } else {
                    // Recusada pelo servidor: desbloqueia para o jogador poder escolher de novo
                    // (sem reenvio automático). Se já não puder responder, o servidor envia um
                    // error "already answered"/"round expired", tratado mais abaixo.
                    _ui.update { s ->
                        val cur = s.round
                        if (cur == null || cur.roundIdx != r.roundIdx || cur.submitted) s
                        else s.copy(round = cur.copy(selectedOptionId = null))
                    }
                    _snackbar.tryEmit("A resposta não foi aceite pelo servidor")
                }
            }

            is ServerEvent.AnswerCount -> _ui.update {
                it.copy(answered = e.data.answered, answerTotal = e.data.total)
            }

            is ServerEvent.CircuitScore -> {
                val r = _ui.value.round ?: return
                if (e.data.roundIdx != null && e.data.roundIdx != r.roundIdx) return
                _ui.update { it.copy(round = it.round?.copy(circuitPoints = e.data.points)) }
            }

            is ServerEvent.RoundEnd -> onRoundEnd(e)

            is ServerEvent.GameOver -> {
                stopCircuit()
                _ui.update {
                    it.copy(
                        screen = Screen.GAME_OVER,
                        finalScores = e.data.scores.sortedByDescending { p -> p.score },
                        round = null,
                    )
                }
            }

            is ServerEvent.Error -> {
                val msg = ErrorMessages.translate(e.data.msg)
                if (!joined && ErrorMessages.isFatalBeforeJoin(e.data.msg)) {
                    fatal(msg); return
                }
                val lower = e.data.msg.lowercase()
                val expired = lower.contains("round expired")
                if (lower.contains("already answered") || expired) {
                    // Já não é possível responder: passa para o ecrã de espera.
                    _ui.update { s ->
                        s.copy(
                            round = s.round?.copy(submitted = true),
                            screen = if (s.screen == Screen.ROUND) Screen.WAITING else s.screen,
                        )
                    }
                }
                // Num circuito, o último circuit_progress pode chegar ao servidor depois do fim da
                // ronda: o resultado já diz que o tempo acabou, por isso não se mostra o aviso.
                val circuit = _ui.value.round?.challenge?.type == ChallengeType.ENERGY_CIRCUIT
                if (!(expired && circuit)) _snackbar.tryEmit(msg)
            }

            ServerEvent.Pong -> Unit
            is ServerEvent.Unknown -> Unit // ex.: circuit_state (só para o ecrã central)
        }
    }

    private fun onRoundStart(d: RoundStartData) {
        val current = _ui.value.round
        if (current != null && current.roundIdx == d.roundIdx) return // duplicado
        stopCircuit()
        val now = clock()
        val timeS = kotlin.math.ceil(if (d.timeS > 0) d.timeS else (d.challenge.timeS ?: 0.0)).toInt()
        val round = RoundState(
            roundIdx = d.roundIdx,
            totalRounds = d.totalRounds,
            challenge = d.challenge,
            timeS = timeS,
            startedAtMs = now,
            endsAtMs = now + timeS * 1000L,
        )
        _ui.update {
            it.copy(
                screen = Screen.ROUND,
                round = round,
                answered = 0,
                // Nas rondas de circuito o servidor não envia answer_count: sem total, o ecrã
                // de espera não mostra uma contagem parada em "0 de N".
                answerTotal = if (d.challenge.type == ChallengeType.ENERGY_CIRCUIT) 0 else it.players.size,
                waitingForNextRound = false,
            )
        }
        if (d.challenge.type == ChallengeType.ENERGY_CIRCUIT) startCircuit(round)
    }

    private fun onRoundEnd(e: ServerEvent.RoundEnd) {
        val state = _ui.value
        val r = state.round
        // Descarta eventos de rondas que não são a que está a decorrer localmente.
        if (r == null || e.data.roundIdx != r.roundIdx) {
            if (r == null && state.waitingForNextRound) {
                _ui.update { it.copy(scores = e.data.scores) }
            }
            return
        }
        val local = engine
        stopCircuit()
        val me = state.playerName
        val before = state.scores.firstOrNull { it.name == me }?.score
            ?: state.players.firstOrNull { it.name == me }?.score
        val after = e.data.scores.firstOrNull { it.name == me }?.score
        val result = RoundResult(
            roundIdx = r.roundIdx,
            type = r.challenge.type,
            correct = e.data.correctOption,
            myOptionId = r.selectedOptionId,
            myOptionLabel = r.selectedOptionLabel,
            myScoreBefore = before,
            myScoreAfter = after,
            circuitPoints = r.circuitPoints,
            circuitActivated = local?.active?.size ?: r.circuitActivated,
            circuitTotal = r.challenge.params.energyPoints.size,
            circuitCompleted = local?.completed ?: r.circuitCompleted,
        )
        _ui.update {
            it.copy(
                screen = Screen.ROUND_RESULT,
                lastResult = result,
                scores = e.data.scores,
                players = mergeScores(it.players, e.data.scores),
            )
        }
    }

    private fun mergeScores(players: List<PlayerScore>, scores: List<PlayerScore>): List<PlayerScore> {
        if (players.isEmpty()) return scores
        val byName = scores.associateBy { it.name }
        return players.map { p -> byName[p.name] ?: p }
    }

    // ------------------------------------------------------------------ Escolha múltipla

    /**
     * Envia a resposta uma única vez e bloqueia novos toques.
     *
     * A opção só fica marcada (e as opções bloqueadas) se o socket aceitar a mensagem. Se o
     * envio falhar, nada fica bloqueado e o jogador pode tocar outra vez enquanto a ronda
     * estiver ativa. Pôr a mensagem na fila do socket não é confirmação do servidor: essa
     * chega com answer_ack (ver onServerEvent). Corre sempre na main thread, por isso um
     * segundo toque já encontra a opção marcada.
     */
    fun answer(optionId: String) {
        val r = _ui.value.round ?: return
        if (r.submitted || r.selectedOptionId != null || r.timedOut) return
        if (!ChallengeType.isChoice(r.challenge.type)) return
        if (r.challenge.options.none { it.id == optionId }) return
        if (clock() >= r.endsAtMs) {
            onLocalTimeout() // o prazo já passou: o servidor recusaria a resposta
            return
        }
        val sent = socket?.send(ClientMessages.answer(optionId)) ?: false
        if (!sent) {
            _snackbar.tryEmit("Não foi possível enviar a resposta (sem ligação)")
            return
        }
        _ui.update { s ->
            // Só marca a ronda em que o toque aconteceu; nunca uma pergunta mais recente.
            if (s.round?.roundIdx != r.roundIdx) s
            else s.copy(round = s.round.copy(selectedOptionId = optionId))
        }
    }

    /** Chamado pela UI quando o temporizador local chega a zero. */
    fun onLocalTimeout() {
        val r = _ui.value.round ?: return
        if (r.timedOut) return
        stopCircuit()
        _ui.update {
            it.copy(
                round = it.round?.copy(timedOut = true),
                screen = if (it.screen == Screen.ROUND) Screen.WAITING else it.screen,
            )
        }
    }

    // ------------------------------------------------------------------ Circuito de Energia

    /** Leituras do acelerómetro (eixos do dispositivo, m/s²). Processadas só localmente. */
    fun onAccelerometer(deviceX: Float, deviceY: Float) {
        // Em retrato: inclinar para a direita dá x negativo; inclinar o topo para baixo dá y negativo.
        tiltX = -deviceX.toDouble()
        tiltY = deviceY.toDouble()
    }

    fun setSensorAvailable(available: Boolean) = _circuit.update { it.copy(hasSensor = available) }

    private fun startCircuit(round: RoundState) {
        val params = round.challenge.params
        val goal = params.goal
        if (params.energyPoints.isEmpty() || goal == null) {
            _snackbar.tryEmit("Desafio de circuito sem pontos ou meta válidos")
        }
        val eng = CircuitEngine(
            points = params.energyPoints,
            goal = goal ?: Goal(0.5, 0.5, 0.0),
            holdMs = params.holdMs,
            startX = 0.5,
            startY = 0.5,
        )
        engine = eng
        tiltX = 0.0; tiltY = 0.0
        publishCircuit(eng)
        circuitJob = viewModelScope.launch(circuitDispatcher) {
            var last = clock()
            var lastSend = 0L
            while (isActive && !eng.completed) {
                delay(PHYSICS_STEP_MS)
                val now = clock()
                if (now >= round.endsAtMs) break
                val dt = now - last
                last = now
                eng.step(tiltX, tiltY, dt)
                publishCircuit(eng)
                // Pára de enviar pouco antes do fim local: o relógio local começa ao receber o
                // round_start, por isso acaba depois do servidor, que recusaria o envio.
                if (now - lastSend >= PROGRESS_INTERVAL_MS && now < round.endsAtMs - PROGRESS_END_MARGIN_MS) {
                    lastSend = now
                    sendProgress(round.roundIdx, eng, done = false)
                }
            }
            if (eng.completed) finishCircuit(round, eng)
        }
    }

    private fun publishCircuit(eng: CircuitEngine) = _circuit.update {
        it.copy(
            x = eng.x.toFloat(),
            y = eng.y.toFloat(),
            activeCount = eng.active.size,
            holdFraction = eng.holdFraction,
            onGoalPhase = eng.onGoalPhase,
            completed = eng.completed,
        )
    }

    private fun sendProgress(roundIdx: Int, eng: CircuitEngine, done: Boolean) {
        socket?.send(
            ClientMessages.progress(
                ProgressData(
                    roundIdx = roundIdx,
                    x = eng.x.round4(),
                    y = eng.y.round4(),
                    active = eng.active,
                    done = done,
                )
            )
        )
    }

    /** Envio único de circuit_result logo após concluir a meta (versão 1.1 do enunciado). */
    private fun finishCircuit(round: RoundState, eng: CircuitEngine) {
        val r = _ui.value.round
        if (r == null || r.roundIdx != round.roundIdx || r.submitted) return
        sendProgress(round.roundIdx, eng, done = true)
        val elapsed = (clock() - round.startedAtMs).coerceAtLeast(0)
        socket?.send(
            ClientMessages.circuitResult(
                CircuitResultData(
                    roundIdx = round.roundIdx,
                    activated = eng.active.size.coerceIn(0, 64),
                    completed = true,
                    elapsedMs = elapsed,
                    x = eng.x.round4(),
                    y = eng.y.round4(),
                    ts = wallClock(),
                )
            )
        )
        _ui.update {
            it.copy(
                round = it.round?.copy(
                    submitted = true,
                    circuitActivated = eng.active.size,
                    circuitCompleted = true,
                ),
                screen = if (it.screen == Screen.ROUND) Screen.WAITING else it.screen,
            )
        }
    }

    private fun stopCircuit() {
        circuitJob?.cancel()
        circuitJob = null
        engine?.let { eng ->
            _ui.update {
                it.copy(round = it.round?.copy(circuitActivated = eng.active.size, circuitCompleted = eng.completed))
            }
        }
    }

    // ------------------------------------------------------------------ Lobby

    fun startGame() {
        val s = _ui.value
        if (!s.isCreator || s.starting) return
        _ui.update { it.copy(starting = true) }
        viewModelScope.launch {
            try {
                api.startSession(s.roomCode)
            } catch (e: ApiException) {
                _snackbar.tryEmit(e.userMessage)
            } finally {
                _ui.update { it.copy(starting = false) }
            }
        }
    }

    // ------------------------------------------------------------------ Ligação perdida / saída

    private fun onConnectionLost(code: Int?, failure: String?) {
        if (leaving) return
        val s = _ui.value
        closeSocket()
        when {
            code == GameSocket.ROOM_NOT_FOUND -> fatal("Sala inexistente")
            s.screen == Screen.GAME_OVER -> Unit // o jogo já terminou; nada a fazer
            // Reentrada que falhou (ex.: a rede ainda não voltou): fica no ecrã de ligação
            // perdida, com o código da sala, para se poder tentar outra vez.
            !joined && s.screen == Screen.CONNECTING && rejoining && failure != "Sala inexistente" ->
                _ui.update {
                    it.copy(
                        screen = Screen.DISCONNECTED,
                        disconnectMessage = "Não foi possível voltar a entrar. Verifica a ligação e tenta outra vez.",
                        canFetchResults = true,
                    )
                }
            !joined && s.screen == Screen.CONNECTING ->
                fatal(failure?.takeIf { it == "Sala inexistente" } ?: "Não foi possível ligar à sala.")
            else -> {
                _ui.update {
                    it.copy(
                        screen = Screen.DISCONNECTED,
                        disconnectMessage = "Ligação ao servidor perdida.",
                        canFetchResults = true,
                    )
                }
                val r = s.round
                // Quebra no fecho da última ronda: tenta logo obter os resultados finais.
                if (r != null && r.totalRounds > 0 && r.roundIdx >= r.totalRounds - 1) fetchResults()
            }
        }
    }

    /** GET /api/sessions/{code}/results — recuperação após quebra de ligação. */
    fun fetchResults() {
        val code = _ui.value.roomCode
        viewModelScope.launch {
            try {
                val res = api.getResults(code)
                if (res.status == "finished") {
                    _ui.update {
                        it.copy(screen = Screen.GAME_OVER, finalScores = res.scores.sortedByDescending { p -> p.score })
                    }
                } else {
                    _snackbar.tryEmit("O jogo ainda não terminou.")
                }
            } catch (e: ApiException) {
                _snackbar.tryEmit(e.userMessage)
            }
        }
    }

    /** Volta a entrar na mesma sala com o mesmo nome. */
    fun reconnect() {
        val s = _ui.value
        if (s.roomCode.isBlank() || s.playerName.isBlank()) return
        connect(s.roomCode, s.playerName, s.isCreator, rejoin = true)
    }

    /**
     * A app voltou ao primeiro plano (ON_START). Em Android 15+ o sistema corta a rede às apps em
     * segundo plano e o WebSocket cai ao fim de poucos segundos; se a ligação se perdeu durante o
     * jogo, volta a entrar sozinha em vez de esperar que o jogador toque em "Voltar a entrar".
     */
    fun onAppForeground() {
        if (_ui.value.screen == Screen.DISCONNECTED) reconnect()
    }

    private fun fatal(msg: String) {
        leaving = true
        closeSocket()
        _ui.update { GameUiState(screen = Screen.HOME, home = it.home.copy(busy = false, error = msg), playerName = it.playerName) }
    }

    /** Saída limpa: fecha o WebSocket com o código 1000 e regressa ao início. */
    fun leave() {
        leaving = true
        closeSocket()
        _ui.update { GameUiState(screen = Screen.HOME, home = it.home.copy(busy = false, error = null), playerName = it.playerName) }
        if (_ui.value.home.levels.isEmpty()) loadLevels()
    }

    private fun closeSocket() {
        stopCircuit()
        engine = null
        pingJob?.cancel(); pingJob = null
        socketJob?.cancel(); socketJob = null
        socket?.disconnect()
        socket = null
    }

    override fun onCleared() {
        leaving = true
        closeSocket()
    }

    companion object {
        const val MAX_NAME = 24
        /** 80 ms ⇒ 12,5 Hz, dentro do intervalo obrigatório de 10–15 Hz. */
        const val PROGRESS_INTERVAL_MS = 80L
        const val PHYSICS_STEP_MS = 16L
        /** Margem antes do fim local da ronda em que já não se envia circuit_progress. */
        const val PROGRESS_END_MARGIN_MS = 300L
        const val PING_INTERVAL_MS = 20_000L

        fun normalizeCode(raw: String): String = raw.trim().uppercase()
        fun normalizeCreationCode(raw: String): String = raw.trim().uppercase()
        fun isValidCode(code: String): Boolean = Regex("^[A-Z0-9]{5}$").matches(code)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()

        private fun Double.round4(): Double = Math.round(this * 10_000.0) / 10_000.0
    }
}
