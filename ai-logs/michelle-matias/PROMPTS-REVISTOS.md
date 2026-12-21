# Quiz Arena Android — Prompts revistos

PROG . MOBILE · Michelle Matias · Nº 28505

**Nota editorial:** Reformulação posterior, não uma transcrição literal. As datas referem-se às interações originais (UTC). Os pedidos incluem sugestões de validação, não evidência de testes executados. As entradas 1 e 3 mantêm o registo original.

**Total: 20 mensagens** (18 prompts escritos, 1 envio de ficheiro sem texto e 1 thread aberta a
partir de uma sugestão da aplicação).

| # | Data e hora (UTC) | Thread |
|---|---|---|
| 1–7 | 18-12-2026 19:31–19:57 | Build Quiz Arena Android app (planeamento e desenvolvimento) |
| 8–9 | 18-12-2026 20:13–20:37 | Test Quiz Arena app in emulator |
| 10 | 20-12-2026 18:56 | Fix four Quiz Arena review findings |
| 11–15 | 20-12-2026 19:09–21:39 | Test Quiz Arena app and record walkthrough |
| 16–19 | 21-12-2026 09:45–10:55 | Final app test and recording |
| 20 | 21-12-2026 11:36 | Compile all prompts for submission |

---

## 18-12-2026 — Planeamento e desenvolvimento da app

### 1. 18-12-2026 19:31:47 — thread aberta a partir de uma sugestão

Mensagem gerada pela aplicação ao clicar na sugestão "Help me work out a plan for a project":

```
Started this thread from a suggestion.
```

### 2. 18-12-2026 19:31:50

```
Review the project brief at the link below. Extract the mandatory requirements, technical constraints and submission criteria. Map each requirement to an implementation milestone and flag any ambiguities before proposing a development plan.

https://politecnicotomar.sharepoint.com/:w:/r/teams/TESPTPSIMobile20262027/_layouts/15/Doc.aspx?action=edit&sourcedoc=%7B3aeffa81-b179-4af8-91fb-a38dd8eb0560%7D&wdExp=TEAMS-TREATMENT&web=1
```

### 3. 18-12-2026 19:33:26 — envio de ficheiro (sem texto)

Anexo: `Enunciado de Projeto_v1.1.docx` (o enunciado do trabalho).

### 4. 18-12-2026 19:41:37

```
We are a two-person team with a Monday deadline. Development has not started, and we have no repository yet. I want you to handle the full implementation, from repository setup through final validation, in accordance with the project brief.

For now, deliver only the plan. Prioritise mandatory requirements, identify dependencies and reserve time for testing and submission. Do not create the repository or write code yet.
```

### 5. 18-12-2026 19:53:17

```
The connection is configured. Use the following team details:
- Michelle Matias — Nº 28505
- Juliana Barbosa — Nº 28497

Both team members use iPhones. Plan Android testing around the Android Emulator and identify any requirements that need validation on physical Android hardware.
```

### 6. 18-12-2026 19:54:55

```
Proceed with the first implementation step in the proposed plan. Flag any prerequisite that requires my intervention.
```

### 7. 18-12-2026 19:57:17

```
I’ve completed the requested setup step. Verify the prerequisite before continuing with the next task.
```

## 18-12-2026 — Teste no emulador

### 8. 18-12-2026 20:13:47

```
Build and launch Quiz Arena in the Android Emulator. Run a smoke test of the main game flow and report any failures with reproduction steps and relevant Logcat entries.
```

### 9. 18-12-2026 20:37:58

```
Merge the current pull request once the required checks pass and any merge conflicts are resolved. Confirm the target branch and merge result.
```

## 20-12-2026 — Correção das quatro falhas da revisão de código

### 10. 20-12-2026 18:56:13

Nota: o texto guardado termina a meio da frase ("Follow existing naming conventions and"). É
assim que a mensagem ficou registada. A versão revista conserva apenas a parte conhecida da última instrução.

```
Act as a Senior Android Engineer specialising in Kotlin, MVVM, WebSockets, concurrency, application security and automated testing.
Validate the four findings below against the Android codebase. Implement targeted fixes for confirmed defects and document any release blockers.
1. Investigation and scope
Before implementing any changes:

* Read the repository instructions, documentation and existing coding conventions.
* Analyse the relevant files, their dependencies and execution flows.
* Verify that each reported issue is valid before modifying code.
* Identify the root cause rather than applying superficial workarounds.
* Prepare a short implementation plan and then proceed with implementation without waiting for approval.
* Preserve the existing MVVM architecture, game behaviour, UI design and backend communication protocol.
* Prioritise minimal, maintainable and production-ready changes.

2. Issues to resolve
HIGH — Cleartext network traffic
Location: `network_security_config.xml:7`
Problem:
HTTP and WebSocket cleartext traffic is enabled for `quiz-arena.pmonteiro.ovh`, potentially exposing player names, answers, session codes and game progress.
Requirements:

* Identify all HTTP and WebSocket endpoint configurations throughout the project.
* Verify whether the existing backend supports HTTPS and WSS, including the actual API and WebSocket endpoints.
* If supported, migrate HTTP to HTTPS and WS to WSS.
* Remove unnecessary cleartext traffic exceptions.
* Ensure production builds enforce secure communication.
* Preserve endpoint paths, payloads and protocol compatibility.
* Do not disable certificate validation, hostname verification or Android security mechanisms.
* Do not introduce automatic fallback to insecure connections.

IMPORTANT: If the backend does not support HTTPS/WSS, or its support cannot be verified, do not introduce a breaking change that prevents the application from connecting. Document the dependency, propose the required backend changes and mark this finding as an unresolved release blocker.
Continue implementing the remaining fixes independently.
HIGH — WebSocket reconnection race condition
Locations:

* `GameViewModel.kt:513`
* `GameSocket.kt:70`

Problem:
`closeSocket()` closes the current socket, but its asynchronous close event can arrive after `reconnect()` has opened a new socket.
The obsolete event can trigger `onConnectionLost()` and incorrectly cancel the newly established connection.
Requirements:

* Analyse the complete WebSocket connection lifecycle.
* Ensure callbacks from obsolete socket instances cannot modify the current connection state.
* Consider socket identity checks, connection generation IDs or an equivalent robust mechanism.
* Invalidate obsolete connections before initiating asynchronous closure.
* Ensure stale open, message, closing, closed and failure callbacks are safely ignored.
* Ensure callback validation remains correct when events are dispatched asynchronously to the ViewModel.
* Differentiate intentional disconnections from unexpected connection failures.
* Prevent duplicate connections, reconnection loops and resource leaks.
* Preserve existing reconnection behaviour, session recovery and game state.
* Ensure thread safety and appropriate coroutine lifecycle management.
* Avoid arbitrary delays, sleeps or timing-dependent workarounds.

Acceptance criteria:

* Reconnecting successfully establishes a new connection.
* Closing an old socket never disconnects the new socket.
* Repeated reconnection attempts do not create conflicting active connections.
* Normal disconnection followed by reconnection works correctly.
* Unexpected connection failures are handled correctly.
* Obsolete socket messages cannot mutate the current game state.

MEDIUM — Circuit holds incorrectly count background time
Location: `CircuitEngine.kt:61`
Problem:
`step()` clamps physics movement to 50 ms but passes the full elapsed `dtMs` into `updateHold()`.
When the application is suspended or resumed, a delayed timer tick can incorrectly activate a node or goal.
Requirements:

* Apply a consistent, bounded delta time to physics and hold progression.
* Reuse the existing 50 ms maximum interval where appropriate.
* Avoid duplicating magic numbers.
* Safely handle zero, negative and unusually large elapsed intervals.
* Ensure background time cannot incorrectly complete hold requirements.
* Review pause/resume behaviour and reset timing references if necessary.
* Preserve normal gameplay speed, difficulty and legitimate hold progression.
* Do not unnecessarily modify unrelated game mechanics or countdown timers.

Acceptance criteria:

* A delayed tick of several seconds contributes no more than 50 ms to hold progression.
* Returning from the background cannot instantly activate a node or goal due to elapsed background time.
* Normal continuous gameplay remains unchanged.
* Existing hold reset behaviour remains correct.

MEDIUM — Failed answer submissions permanently lock the UI
Location: `GameViewModel.kt:358`
Problem:
`answer()` marks an option as selected before confirming whether `send()` succeeds.
If the socket rejects the message or disconnects during submission, the UI can remain permanently locked.
Requirements:

* Analyse the complete answer submission and UI state lifecycle.
* Handle the Boolean result returned by `send()`.
* If submission fails, restore a valid state that allows retrying when appropriate, or transition to the existing disconnected/waiting state.
* Ensure successful submissions retain the existing selection and locking behaviour.
* Prevent duplicate submissions caused by rapid taps.
* Handle socket disconnections during answer submission.
* Ensure failed submissions cannot overwrite a newer question or game state.
* Respect server-authoritative game state and question deadlines.
* Do not treat successful WebSocket enqueueing as confirmation of server acceptance.
* Do not introduce automatic answer resubmission unless the existing protocol explicitly supports it.
* Reuse existing error handling and UI feedback mechanisms.

Acceptance criteria:

* A failed submission does not permanently lock the UI.
* Players can retry when the question is still active and submission is permitted.
* Successful submissions continue to prevent duplicate answers.
* Disconnections during submission do not leave inconsistent UI state.
* New questions correctly reset the submission state.

3. Automated regression tests
Add or update automated tests using the project's existing testing framework and conventions.
Cover at least the following scenarios:
WebSocket lifecycle

* Old socket closes after a new socket connects.
* Old socket reports a failure after reconnection.
* Old socket receives a delayed message.
* Multiple consecutive reconnection attempts.
* Intentional disconnection followed by reconnection.
* Unexpected active socket failure.

Circuit engine

* Normal frame intervals.
* Maximum allowed frame interval.
* Large elapsed intervals simulating application suspension.
* Zero and negative elapsed intervals.
* Correct node and goal activation thresholds.
* Correct hold reset behaviour.

Answer submission

* Successful submission.
* `send()` returning false.
* Disconnection during submission.
* Retry after a failed submission.
* Rapid consecutive answer attempts.
* Question changes during submission.
* Submission after the question deadline.

Network security

* Verify secure endpoint configuration where supported.
* Verify production cleartext restrictions where applicable.

Tests must be deterministic and should not rely on real network connections, arbitrary delays or external backend availability.
Whenever practical, demonstrate that the regression tests fail before the fix and pass afterwards.
Do not weaken, remove or bypass existing tests to make the implementation pass.
4. Implementation constraints

* Follow existing Kotlin and Android best practices.
* Keep changes focused on the reported findings.
* Follow the repository’s naming conventions.
```

## 20-12-2026 — Teste completo gravado, correções de interface e testes exploratórios

### 11. 20-12-2026 19:09:51

```
Run an end-to-end test of Quiz Arena and record the screen throughout the session. Provide a timestamped walkthrough linking each action to its expected and observed result. Identify any flows you could not test.
```

### 12. 20-12-2026 20:48:51

```
Proceed with the identified fixes. First, open an issue documenting the defects and expected behaviour. Implement and verify the corrections, then open a pull request linked to the issue with a summary of changes and test results.
```

### 13. 20-12-2026 20:55:18

```
Revê a descrição da issue e do pull request para que sigam a estrutura da primeira issue e do primeiro pull request, respetivamente. Mantém os detalhes técnicos e os resultados de validação específicos desta intervenção.
```

### 14. 20-12-2026 21:02:17

```
Rerun the main game flow to check for regressions, then perform exploratory testing around reconnection, rapid input and app suspension. For each reproducible defect, document the steps, expected behaviour, actual behaviour and impact.
```

### 15. 20-12-2026 21:39:07

```
Cria uma issue para o B1 e outra para o B3. Documenta os passos de reprodução e os critérios de aceitação de cada defeito. Implementa e valida ambas as correções e abre um único pull request associado às duas issues.
```

## 21-12-2026 — Teste final, correções, merge e novo teste

### 16. 21-12-2026 09:45:09

```
Executa um último teste de ponta a ponta no emulador Android e grava toda a sessão. Concentra-te nos defeitos do cliente Android. Usa os registos do cliente e as respostas do servidor para distinguir falhas locais de problemas do backend. Quando os dados forem inconclusivos, indica que a origem está por confirmar.
```

### 17. 21-12-2026 10:09:34

```
Regista o defeito identificado numa nova issue, seguindo a estrutura das anteriores. Implementa a correção, repete o cenário que reproduzia a falha e abre um pull request associado à issue com os resultados da validação.
```

### 18. 21-12-2026 10:55:36

```
Confirma que as verificações obrigatórias passaram e que não existem conflitos. Se essas condições estiverem reunidas, faz o merge do pull request e indica o commit resultante.
```

### 19. 21-12-2026 10:55:46

```
Volta a testar a aplicação a partir da versão integrada após o merge. Repete os cenários corrigidos e o fluxo principal do jogo. Indica o que passou, o que falhou e o que ficou por validar.
```

## 21-12-2026 — Recolha dos prompts para entrega

### 20. 21-12-2026 11:36:25

```
Para a entrega do projeto, reúne todos os prompts que te enviei nas diferentes conversas, incluindo as já resolvidas. Preserva o texto original e a ordem cronológica. Identifica a data, a hora e a conversa de cada entrada e distingue os prompts escritos dos anexos sem texto e das mensagens automáticas.
```
