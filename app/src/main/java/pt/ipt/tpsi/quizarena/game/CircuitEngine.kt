package pt.ipt.tpsi.quizarena.game

import pt.ipt.tpsi.quizarena.data.ChallengeParams
import pt.ipt.tpsi.quizarena.data.EnergyPoint
import pt.ipt.tpsi.quizarena.data.Goal
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lógica local do Circuito de Energia (enunciado, secção 6.2).
 *
 * Tudo em coordenadas normalizadas [0, 1] com origem no canto superior esquerdo
 * (x para a direita, y para baixo). Não depende de Android, por isso é testável em JUnit.
 *
 * - A esfera é movida pela inclinação (aceleração) com atrito e ressalto nas paredes.
 * - Os nós têm de ser capturados pela ordem de energy_points.
 * - Cada nó só fica ativo depois de a esfera ficar dentro do raio durante hold_ms
 *   seguidos; sair do raio reinicia a contagem.
 * - Depois de todos os nós, a esfera tem de permanecer hold_ms na meta (goal).
 */
class CircuitEngine(
    val points: List<EnergyPoint>,
    val goal: Goal,
    holdMs: Long,
    startX: Double = 0.5,
    startY: Double = 0.5,
    /** Raio visual da esfera (normalizado); também limita a posição junto às paredes. */
    val ballRadius: Double = 0.03,
) {
    val holdMs: Long = holdMs.coerceIn(ChallengeParams.MIN_HOLD_MS, ChallengeParams.MAX_HOLD_MS)

    var x: Double = startX.coerceIn(ballRadius, 1 - ballRadius); private set
    var y: Double = startY.coerceIn(ballRadius, 1 - ballRadius); private set
    private var vx = 0.0
    private var vy = 0.0

    private val _active = mutableListOf<String>()
    /** Ids dos nós já ativados, pela ordem de ativação. */
    val active: List<String> get() = _active.toList()

    /** Índice do próximo nó a capturar (== points.size quando falta só a meta). */
    val nextIndex: Int get() = _active.size

    /** Tempo acumulado (ms) dentro do alvo atual (nó seguinte ou meta). */
    var holdProgressMs: Long = 0; private set

    var completed: Boolean = false; private set

    val onGoalPhase: Boolean get() = nextIndex >= points.size

    /** Fração 0..1 do hold atual, para desenhar o anel de progresso. */
    val holdFraction: Float get() = (holdProgressMs.toFloat() / holdMs).coerceIn(0f, 1f)

    /**
     * Avança a simulação.
     * @param tiltX aceleração no eixo do ecrã x (positivo = para a direita), em m/s².
     * @param tiltY aceleração no eixo do ecrã y (positivo = para baixo), em m/s².
     * @param dtMs  intervalo desde o passo anterior. É limitado a [MAX_STEP_MS] (ver [boundedStepMs]),
     *              tanto para a física como para a contagem do hold.
     * @return true se nesta chamada um nó foi ativado ou o circuito ficou concluído.
     */
    fun step(tiltX: Double, tiltY: Double, dtMs: Long): Boolean {
        if (completed) return false
        val stepMs = boundedStepMs(dtMs)
        if (stepMs == 0L) return false
        val dt = stepMs / 1000.0

        // Física simples: aceleração proporcional à inclinação + atrito.
        vx += tiltX * ACCEL_SCALE * dt
        vy += tiltY * ACCEL_SCALE * dt
        val damping = Math.pow(FRICTION, dt)
        vx *= damping
        vy *= damping
        vx = vx.coerceIn(-MAX_SPEED, MAX_SPEED)
        vy = vy.coerceIn(-MAX_SPEED, MAX_SPEED)
        x += vx * dt
        y += vy * dt

        // Paredes: mantém a esfera dentro da arena e ressalta com perda de energia.
        val min = ballRadius
        val max = 1 - ballRadius
        if (x < min) { x = min; vx = abs(vx) * BOUNCE }
        if (x > max) { x = max; vx = -abs(vx) * BOUNCE }
        if (y < min) { y = min; vy = abs(vy) * BOUNCE }
        if (y > max) { y = max; vy = -abs(vy) * BOUNCE }

        return updateHold(stepMs)
    }

    /** Posiciona a esfera diretamente (usado em testes). */
    fun placeAt(nx: Double, ny: Double) {
        x = nx.coerceIn(ballRadius, 1 - ballRadius)
        y = ny.coerceIn(ballRadius, 1 - ballRadius)
        vx = 0.0; vy = 0.0
    }

    /** Atualiza só a lógica de permanência, sem mexer na física (usado em testes). */
    fun tickHold(dtMs: Long): Boolean = if (completed) false else updateHold(boundedStepMs(dtMs))

    private fun updateHold(dtMs: Long): Boolean {
        val (tx, ty, tr) = if (!onGoalPhase) {
            val p = points[nextIndex]; Triple(p.x, p.y, p.radius)
        } else {
            Triple(goal.x, goal.y, goal.radius)
        }
        val inside = hypot(x - tx, y - ty) <= tr
        if (!inside) {
            holdProgressMs = 0
            return false
        }
        holdProgressMs += dtMs
        if (holdProgressMs < holdMs) return false

        holdProgressMs = 0
        if (!onGoalPhase) {
            _active += points[nextIndex].id
        } else {
            completed = true
        }
        return true
    }

    companion object {
        /**
         * Intervalo máximo (ms) que um único passo pode simular. Um tick atrasado (app em
         * segundo plano, pausa do processo) conta no máximo isto, para a física e para o hold,
         * por isso o tempo passado fora da app nunca ativa um nó ou a meta.
         */
        const val MAX_STEP_MS = 50L

        /** Intervalo usado num passo: negativos contam 0 e valores grandes ficam em [MAX_STEP_MS]. */
        fun boundedStepMs(dtMs: Long): Long = dtMs.coerceIn(0L, MAX_STEP_MS)

        /** Converte m/s² em unidades normalizadas/s². */
        const val ACCEL_SCALE = 0.35
        /** Fração de velocidade que resta ao fim de 1 s (atrito). */
        const val FRICTION = 0.25
        const val MAX_SPEED = 1.2
        const val BOUNCE = 0.35
    }
}
