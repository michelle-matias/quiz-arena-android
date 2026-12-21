package pt.ipt.tpsi.quizarena.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.ipt.tpsi.quizarena.game.GameUiState
import pt.ipt.tpsi.quizarena.game.GameViewModel

/** Ecrã de entrada: nome, código de sala existente ou criação de sala de teste. */
@Composable
fun HomeScreen(state: GameUiState, vm: GameViewModel) {
    val home = state.home
    var name by rememberSaveable { mutableStateOf(state.playerName) }
    var code by rememberSaveable { mutableStateOf("") }
    // Separador, nível e código de criação vivem no ViewModel: ao sair de um jogo, o ecrã
    // inicial volta como estava (o HomeScreen sai da composição durante o jogo).
    val tab = home.tab
    val selectedLevel = home.selectedLevelId
    // O texto fica num estado local (síncrono, como o TextField precisa) e é copiado para o ViewModel.
    var creationCode by rememberSaveable { mutableStateOf(home.creationCode) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            "Quiz Arena",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        OutlinedTextField(
            value = name,
            onValueChange = { if (it.length <= GameViewModel.MAX_NAME) name = it },
            label = { Text("O teu nome ou alcunha") },
            singleLine = true,
            enabled = !home.busy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        TabRow(selectedTabIndex = tab) {
            // Mudar de separador apaga o erro do outro (ex.: "Sala inexistente").
            Tab(selected = tab == 0, onClick = { vm.setHomeTab(0) }, text = { Text("Entrar numa sala") })
            Tab(selected = tab == 1, onClick = { vm.setHomeTab(1) }, text = { Text("Criar sala de teste") })
        }

        if (tab == 0) {
            OutlinedTextField(
                value = code,
                // Não se muda o texto enquanto o teclado o compõe (perdiam-se letras ao escrever
                // depressa): as maiúsculas são só visuais e o código é normalizado ao entrar.
                onValueChange = { v -> code = sanitizeRoomCode(v) },
                visualTransformation = UppercaseTransformation,
                label = { Text("Código da sala (5 caracteres)") },
                singleLine = true,
                enabled = !home.busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.joinExisting(code, name) },
                enabled = !home.busy && code.length == 5 && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { BusyLabel(home.busy, "Entrar") }
        } else {
            Text("Escolhe um nível publicado:", style = MaterialTheme.typography.titleSmall)
            when {
                home.levelsLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("A carregar níveis…")
                }
                home.levelsError != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(home.levelsError, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = vm::loadLevels) { Text("Tentar novamente") }
                }
                home.levels.isEmpty() -> Text("Não há níveis publicados de momento.")
                else -> home.levels.forEach { level ->
                    val selected = selectedLevel == level.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected, role = Role.RadioButton) { vm.selectLevel(level.id) },
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(Modifier.size(8.dp))
                            Column {
                                Text(level.displayName, fontWeight = FontWeight.SemiBold)
                                if (!level.description.isNullOrBlank()) {
                                    Text(level.description, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${level.displayRounds} rondas", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = creationCode,
                onValueChange = { creationCode = it.trim().take(32); vm.setCreationCode(creationCode) },
                visualTransformation = UppercaseTransformation,
                label = { Text("Código de criação (fornecido pelo docente)") },
                singleLine = true,
                enabled = !home.busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.createAndJoin(selectedLevel, creationCode, name) },
                enabled = !home.busy && selectedLevel != null && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { BusyLabel(home.busy, "Criar sala e entrar") }
        }

        if (home.error != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    home.error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                )
            }
        }
    }
}

/** Só letras e números, no máximo 5; sem mudar maiúsculas (ver o campo do código). */
internal fun sanitizeRoomCode(raw: String): String {
    val clean = raw.filter { it.isLetterOrDigit() }
    return if (clean.length > 5) clean.take(5) else clean
}

/** Mostra o texto em maiúsculas sem o alterar (mesmo comprimento, posições iguais). */
private object UppercaseTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString) =
        TransformedText(AnnotatedString(text.text.uppercase()), OffsetMapping.Identity)
}

@Composable
private fun BusyLabel(busy: Boolean, label: String) {
    if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
    else Text(label)
}
