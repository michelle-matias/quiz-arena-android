package pt.ipt.tpsi.quizarena.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.ipt.tpsi.quizarena.game.GameViewModel
import pt.ipt.tpsi.quizarena.game.Screen
import pt.ipt.tpsi.quizarena.ui.screens.ConnectingScreen
import pt.ipt.tpsi.quizarena.ui.screens.DisconnectedScreen
import pt.ipt.tpsi.quizarena.ui.screens.GameOverScreen
import pt.ipt.tpsi.quizarena.ui.screens.HomeScreen
import pt.ipt.tpsi.quizarena.ui.screens.LobbyScreen
import pt.ipt.tpsi.quizarena.ui.screens.RoundResultScreen
import pt.ipt.tpsi.quizarena.ui.screens.RoundScreen
import pt.ipt.tpsi.quizarena.ui.screens.WaitingScreen

@Composable
fun QuizArenaApp(vm: GameViewModel = viewModel()) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    var confirmLeave by remember { mutableStateOf(false) }

    // Erros do servidor e avisos aparecem como Snackbar (não intrusivo, não fecha o socket).
    LaunchedEffect(Unit) {
        vm.snackbar.collect { snackbarHost.showSnackbar(it) }
    }

    // Ao voltar ao primeiro plano, recupera a ligação perdida em segundo plano (Android 15+).
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForeground() }

    // Voltar atrás durante o jogo pede confirmação antes de sair da sala.
    BackHandler(enabled = state.screen != Screen.HOME) {
        if (state.screen == Screen.GAME_OVER || state.screen == Screen.DISCONNECTED) vm.leave()
        else confirmLeave = true
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHost) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state.screen) {
                Screen.HOME -> HomeScreen(state, vm)
                Screen.CONNECTING -> ConnectingScreen(state.roomCode, onCancel = vm::leave)
                Screen.LOBBY -> LobbyScreen(state, onStart = vm::startGame, onLeave = { confirmLeave = true })
                Screen.ROUND -> RoundScreen(state, vm)
                Screen.WAITING -> WaitingScreen(state)
                Screen.ROUND_RESULT -> RoundResultScreen(state)
                Screen.GAME_OVER -> GameOverScreen(state, onExit = vm::leave)
                Screen.DISCONNECTED -> DisconnectedScreen(
                    state,
                    onReconnect = vm::reconnect,
                    onResults = vm::fetchResults,
                    onHome = vm::leave,
                )
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Sair da sala?") },
            text = {
                Text(
                    if (state.screen == Screen.LOBBY) "Vais sair da sala ${state.roomCode}."
                    else "Vais abandonar o jogo em curso."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.leave() }) { Text("Sair") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Cancelar") }
            },
        )
    }
}
