package pt.ipt.tpsi.quizarena.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.ipt.tpsi.quizarena.data.EnergyPoint
import pt.ipt.tpsi.quizarena.game.CircuitUiState
import pt.ipt.tpsi.quizarena.game.GameViewModel
import pt.ipt.tpsi.quizarena.game.RoundState
import pt.ipt.tpsi.quizarena.ui.theme.Energy
import pt.ipt.tpsi.quizarena.ui.theme.IndigoDark
import pt.ipt.tpsi.quizarena.ui.theme.Success

/**
 * Corpo da ronda Circuito de Energia: instruções, descrição e arena (Canvas).
 * O controlo é feito exclusivamente pelo acelerómetro (sem setas nem joystick).
 */
@Composable
fun CircuitBody(round: RoundState, vm: GameViewModel) {
    val circuit by vm.circuit.collectAsStateWithLifecycle()
    AccelerometerEffect(vm)

    val params = round.challenge.params
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(round.challenge.prompt, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (!round.challenge.description.isNullOrBlank()) {
            Text(round.challenge.description, style = MaterialTheme.typography.bodyMedium)
        }
        val status = when {
            !circuit.hasSensor -> "Este dispositivo não tem acelerómetro."
            circuit.completed -> "Circuito concluído!"
            circuit.onGoalPhase -> "Todos os nós ativos — estabiliza na meta."
            else -> "Nós ativados: ${circuit.activeCount} de ${params.energyPoints.size} · inclina o telemóvel"
        }
        Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

        // Arena quadrada: ocupa toda a largura, confortável de usar com o polegar.
        Arena(
            points = params.energyPoints,
            goalX = params.goal?.x?.toFloat() ?: 0.5f,
            goalY = params.goal?.y?.toFloat() ?: 0.5f,
            goalR = params.goal?.radius?.toFloat() ?: 0f,
            circuit = circuit,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)),
        )
    }
}

/**
 * Regista o acelerómetro só enquanto o ecrã está visível e em primeiro plano
 * (ON_RESUME/ON_PAUSE) e liberta-o ao sair, para não gastar bateria.
 */
@Composable
private fun AccelerometerEffect(vm: GameViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        vm.setSensorAvailable(sensor != null)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                vm.onAccelerometer(event.values[0], event.values[1])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        fun register() {
            if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> { sm.unregisterListener(listener); vm.onAccelerometer(0f, 0f) }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) register()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sm.unregisterListener(listener)
        }
    }
}

@Composable
private fun Arena(
    points: List<EnergyPoint>,
    goalX: Float,
    goalY: Float,
    goalR: Float,
    circuit: CircuitUiState,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        // Conversão das coordenadas normalizadas [0,1] para píxeis do Canvas.
        val w = size.width
        val h = size.height
        val unit = minOf(w, h)
        fun px(nx: Float, ny: Float) = Offset(nx * w, ny * h)

        drawRect(IndigoDark)
        // Grelha discreta
        for (i in 1 until 10) {
            val f = i / 10f
            drawLine(Color.White.copy(alpha = 0.05f), Offset(f * w, 0f), Offset(f * w, h))
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, f * h), Offset(w, f * h))
        }

        // Linhas a unir os nós pela ordem pedida, até à meta
        val route = points.map { px(it.x.toFloat(), it.y.toFloat()) } + px(goalX, goalY)
        for (i in 0 until route.size - 1) {
            drawLine(
                Color.White.copy(alpha = 0.18f), route[i], route[i + 1], strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)),
            )
        }

        // Meta
        val goalCenter = px(goalX, goalY)
        val goalActive = circuit.onGoalPhase
        drawCircle(Success.copy(alpha = if (goalActive) 0.35f else 0.12f), goalR * unit, goalCenter)
        drawCircle(Success, goalR * unit, goalCenter, style = Stroke(width = 4f))
        label(measurer, "META", goalCenter, Color.White)

        // Nós de energia
        points.forEachIndexed { i, p ->
            val c = px(p.x.toFloat(), p.y.toFloat())
            val r = p.radius.toFloat() * unit
            val done = i < circuit.activeCount
            val next = i == circuit.activeCount
            val fill = when {
                done -> Energy
                next -> Energy.copy(alpha = 0.30f)
                else -> Color.White.copy(alpha = 0.10f)
            }
            drawCircle(fill, r, c)
            drawCircle(if (done || next) Energy else Color.White.copy(alpha = 0.4f), r, c, style = Stroke(width = 4f))
            label(measurer, "${i + 1}", c, if (done) IndigoDark else Color.White)
        }

        // Anel de progresso do hold sobre o alvo atual
        if (circuit.holdFraction > 0f && !circuit.completed) {
            val (tc, tr) = if (!circuit.onGoalPhase && circuit.activeCount < points.size) {
                val p = points[circuit.activeCount]
                px(p.x.toFloat(), p.y.toFloat()) to p.radius.toFloat() * unit
            } else goalCenter to goalR * unit
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = 360f * circuit.holdFraction,
                useCenter = false,
                topLeft = Offset(tc.x - tr - 8f, tc.y - tr - 8f),
                size = androidx.compose.ui.geometry.Size((tr + 8f) * 2, (tr + 8f) * 2),
                style = Stroke(width = 6f),
            )
        }

        // Esfera
        val ball = px(circuit.x, circuit.y)
        val br = 0.03f * unit
        drawCircle(Color(0xFF60A5FA).copy(alpha = 0.35f), br * 1.6f, ball)
        drawCircle(Color(0xFF93C5FD), br, ball)
        drawCircle(Color.White, br * 0.35f, Offset(ball.x - br * 0.3f, ball.y - br * 0.3f))
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, center: Offset, color: Color) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}
