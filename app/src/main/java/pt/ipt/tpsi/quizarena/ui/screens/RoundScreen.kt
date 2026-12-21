package pt.ipt.tpsi.quizarena.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import pt.ipt.tpsi.quizarena.data.ChallengeType
import pt.ipt.tpsi.quizarena.game.GameUiState
import pt.ipt.tpsi.quizarena.game.GameViewModel
import pt.ipt.tpsi.quizarena.game.optionLetter
import pt.ipt.tpsi.quizarena.game.RoundState

/** Ecrã de ronda: barra superior (ronda + cronómetro) e corpo conforme o tipo de desafio. */
@Composable
fun RoundScreen(state: GameUiState, vm: GameViewModel) {
    val round = state.round ?: return
    Column(Modifier.fillMaxSize()) {
        RoundTopBar(round, onTimeout = vm::onLocalTimeout)
        when {
            ChallengeType.isChoice(round.challenge.type) -> MultipleChoiceBody(round, onAnswer = vm::answer)
            round.challenge.type == ChallengeType.ENERGY_CIRCUIT -> CircuitBody(round, vm)
            else -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Tipo não suportado nesta versão", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** "Ronda X de Y" e contagem decrescente sincronizada com time_s. */
@Composable
fun RoundTopBar(round: RoundState, onTimeout: () -> Unit) {
    var remainingMs by remember(round.roundIdx) { mutableLongStateOf(round.endsAtMs - SystemClock.elapsedRealtime()) }
    LaunchedEffect(round.roundIdx) {
        while (true) {
            remainingMs = (round.endsAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            if (remainingMs <= 0) { onTimeout(); break }
            delay(100)
        }
    }
    val total = (round.timeS * 1000L).coerceAtLeast(1)
    val secs = ((remainingMs + 999) / 1000)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val label = if (round.totalRounds > 0) "Ronda ${round.roundIdx + 1} de ${round.totalRounds}"
            else "Ronda ${round.roundIdx + 1}"
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "${secs}s",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (secs <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        LinearProgressIndicator(
            progress = { remainingMs.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

@Composable
private fun MultipleChoiceBody(round: RoundState, onAnswer: (String) -> Unit) {
    val locked = round.selectedOptionId != null || round.submitted || round.timedOut
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Todo o texto vindo da API é desenhado como texto simples (Text não interpreta HTML).
        Text(round.challenge.prompt, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        if (!round.challenge.description.isNullOrBlank()) {
            Text(round.challenge.description, style = MaterialTheme.typography.bodyMedium)
        }
        round.challenge.options.forEachIndexed { i, opt ->
            val chosen = round.selectedOptionId == opt.id
            Card(
                onClick = { onAnswer(opt.id) },
                enabled = !locked,
                colors = CardDefaults.cardColors(
                    containerColor = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    disabledContentColor = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(optionLetter(i), fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp))
                    Text(opt.text, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (round.selectedOptionId != null && !round.submitted) {
            Text("A enviar resposta…", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}
