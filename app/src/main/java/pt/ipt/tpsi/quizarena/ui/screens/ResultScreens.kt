package pt.ipt.tpsi.quizarena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.ipt.tpsi.quizarena.data.ChallengeType
import pt.ipt.tpsi.quizarena.data.PlayerScore
import pt.ipt.tpsi.quizarena.game.GameUiState
import pt.ipt.tpsi.quizarena.game.podiumPlaces
import pt.ipt.tpsi.quizarena.ui.theme.Danger
import pt.ipt.tpsi.quizarena.ui.theme.Success

/** Ecrã de espera após submeter (ou após o tempo terminar), com answer_count. */
@Composable
fun WaitingScreen(state: GameUiState) {
    val r = state.round
    val title = when {
        state.waitingForNextRound -> "O jogo já está a decorrer — aguarda pela próxima ronda…"
        r?.challenge?.type == ChallengeType.ENERGY_CIRCUIT && r.circuitCompleted ->
            "Circuito concluído — a aguardar pelos restantes jogadores…"
        r?.submitted == true -> "Resposta enviada — a aguardar pelos restantes jogadores..."
        r?.timedOut == true -> "Tempo esgotado — a aguardar pelo fim da ronda…"
        else -> "A aguardar…"
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        r?.selectedOptionLabel?.let { chosen ->
            Spacer(Modifier.height(16.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    "A tua resposta: $chosen",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (state.answerTotal > 0) {
            Spacer(Modifier.height(20.dp))
            Text("${state.answered} de ${state.answerTotal} jogadores já responderam")
            LinearProgressIndicator(
                progress = { state.answered.toFloat() / state.answerTotal },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
        if (r?.circuitPoints != null) {
            Spacer(Modifier.height(16.dp))
            Text("Pontos no circuito: ${r.circuitPoints}", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Correção da ronda e classificação intercalar. */
@Composable
fun RoundResultScreen(state: GameUiState) {
    val res = state.lastResult ?: return
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Fim da ronda ${res.roundIdx + 1}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        if (res.type == ChallengeType.ENERGY_CIRCUIT) {
            val gained = if (res.myScoreAfter != null && res.myScoreBefore != null) res.myScoreAfter - res.myScoreBefore else null
            val points = res.circuitPoints ?: gained
            ResultBanner(
                ok = res.circuitCompleted,
                title = if (res.circuitCompleted) "Circuito concluído!" else "Circuito incompleto",
                subtitle = buildString {
                    append("Nós ativados: ${res.circuitActivated} de ${res.circuitTotal}")
                    if (points != null) append(" · +$points pontos")
                },
            )
        } else {
            val correctIds = res.correct?.ids.orEmpty().ifEmpty { listOfNotNull(res.correct?.id) }
            val correctTexts = res.correct?.texts.orEmpty().ifEmpty { listOfNotNull(res.correct?.text) }
            val right = res.myOptionId != null && res.myOptionId in correctIds
            ResultBanner(
                ok = right,
                title = when {
                    res.myOptionId == null -> "Não respondeste"
                    right -> "Resposta certa!"
                    else -> "Resposta errada"
                },
                subtitle = buildString {
                    if (res.myOptionLabel != null) append("A tua resposta: ${res.myOptionLabel}")
                    if (correctTexts.isNotEmpty()) {
                        if (isNotEmpty()) append("\n")
                        append("Resposta correta: ${correctTexts.joinToString(", ")}")
                    }
                },
            )
        }

        Text("Classificação", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        ScoreTable(state.scores, me = state.playerName, modifier = Modifier.weight(1f))
        Text(
            "A aguardar pela próxima ronda…",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ResultBanner(ok: Boolean, title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (ok) Success else Danger, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle.isNotEmpty()) Text(subtitle)
        }
    }
}

@Composable
fun ScoreTable(scores: List<PlayerScore>, me: String, modifier: Modifier = Modifier) {
    // A ordem é a que o servidor envia (já ordenada); a app não recalcula pontuações.
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(scores) { i, p ->
            val mine = p.name == me
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", Modifier.width(36.dp), fontWeight = FontWeight.Bold)
                    Text(p.name, Modifier.weight(1f), fontWeight = if (mine) FontWeight.Bold else null)
                    Text("${p.score}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Pódio final (game_over) e saída limpa (fecho do WebSocket com 1000). */
@Composable
fun GameOverScreen(state: GameUiState, onExit: () -> Unit) {
    val s = state.finalScores
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Fim do jogo", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().height(200.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Ordem visual 2-1-3; um lugar sem jogador não é desenhado.
            val places = podiumPlaces(s.size)
            if (2 in places) PodiumColumn(s[1], 2, 120.dp, Color(0xFF9CA3AF))
            if (1 in places) PodiumColumn(s[0], 1, 160.dp, Color(0xFFEAB308))
            if (3 in places) PodiumColumn(s[2], 3, 90.dp, Color(0xFFB45309))
        }
        ScoreTable(s, me = state.playerName, modifier = Modifier.weight(1f))
        Button(onClick = onExit, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Sair") }
    }
}

@Composable
private fun PodiumColumn(p: PlayerScore, place: Int, height: androidx.compose.ui.unit.Dp, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(100.dp)) {
        Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(p.score.toString(), style = MaterialTheme.typography.bodySmall)
        Box(
            Modifier.fillMaxWidth().height(height).background(color, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("$place", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = Color.White)
        }
    }
}

/** Ligação perdida: ações claras de regresso. */
@Composable
fun DisconnectedScreen(state: GameUiState, onReconnect: () -> Unit, onResults: () -> Unit, onHome: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(state.disconnectMessage ?: "Ligação perdida.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Button(onClick = onReconnect, modifier = Modifier.fillMaxWidth()) { Text("Voltar a entrar na sala ${state.roomCode}") }
        if (state.canFetchResults) {
            OutlinedButton(onClick = onResults, modifier = Modifier.fillMaxWidth()) { Text("Ver resultados finais") }
        }
        OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("Voltar ao início") }
    }
}
