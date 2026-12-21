# Quiz Arena — Cliente Android

Aplicação Android nativa (Kotlin + Jetpack Compose) que funciona como **cliente de jogador** do Quiz Arena,
desenvolvida para a UC de Programação Mobile do TESP em Tecnologias e Programação de Sistemas de Informação
(TPSI) do Instituto Politécnico de Tomar, ano letivo 2026/2027.

## Equipa

| Nome | Número de estudante |
|---|---|
| Michelle Matias | 28505 |
| Juliana Barbosa | 28497 |

## Como compilar e executar

1. Abrir a pasta do repositório no **Android Studio** (versão recente, com JDK 17 ou superior incluído).
2. Esperar pela sincronização do Gradle. Todas as dependências vêm dos repositórios públicos `google()` e
   `mavenCentral()`, e não há ficheiros locais nem passos escondidos.
3. Escolher um dispositivo (emulador ou telemóvel Android 8.0 ou superior) e carregar em **Run ▶**.

Pela linha de comandos: `./gradlew assembleDebug` (APK em `app/build/outputs/apk/debug/`) e
`./gradlew testDebugUnitTest` (testes unitários).

O guia [docs/TESTE-EMULADOR.md](docs/TESTE-EMULADOR.md) explica como testar no emulador, incluindo
o controlo por inclinação do Circuito de Energia através dos *Virtual sensors*.

## Funcionalidades implementadas

**Ecrã inicial**
- Campo para o nome ou alcunha (não pode ser vazio nem só espaços, com um máximo de 24 caracteres).
- **Entrar numa sala** com um código de 5 caracteres alfanuméricos. O código é convertido para maiúsculas
  e enviado na *query string* (`/ws/player?code=ABC12`). Antes de abrir o socket, a app consulta
  `GET /api/sessions/{code}` para dar mensagens claras ("Sala inexistente", "Sessão já terminada").
- **Criar sala de teste** a partir da lista de níveis públicos (`GET /api/levels`), com um campo opcional
  para o código de criação fornecido pelo docente (`POST /api/sessions` com `level_id` e `code`). Um erro
  HTTP 403 mostra "Código de criação inválido".

**Lobby**
- Código da sala em destaque, lista dinâmica de jogadores (eventos `state`, `lobby` e `player_left`) e
  indicação do anfitrião.
- O botão **Começar Jogo** (`POST /api/sessions/{code}/start`) só aparece se a sala foi criada nesta app.

**Ronda**
- Barra superior com "Ronda X de Y" e um cronómetro decrescente sincronizado com o `time_s` recebido.
- **Escolha múltipla:** mostra o enunciado e os cartões das opções. Ao primeiro toque envia
  `{"t":"answer","d":{"answer":"<option.id>"}}` uma única vez e desativa logo as opções. A correção
  só aparece no `round_end`.
- **Circuito de Energia:** arena quadrada em `Canvas` com a esfera, os nós numerados pela ordem pedida,
  a meta e um anel de progresso do *hold*. Ver os detalhes mais abaixo.
- **Verdadeiro/Falso** (`true_false`): mostrado e respondido como a escolha múltipla.
- **Tipos desconhecidos:** mostra "Tipo não suportado nesta versão".

**Espera, resultado e pódio**
- Ecrã de espera ("Resposta enviada — a aguardar pelos restantes jogadores...") com o contador
  `answer_count`.
- Resultado da ronda (certa ou errada com a resposta correta, ou o resumo do circuito com os nós
  ativados e os pontos de `circuit_score`) e a classificação intercalar enviada pelo servidor.
- Pódio final (`game_over`) e o botão **Sair**, que fecha o WebSocket com o código 1000 e volta ao início.

**Robustez**
- Erros do servidor (`error`) aparecem numa *Snackbar*, sem fechar o socket nem bloquear a interface.
  As mensagens são traduzidas para português de Portugal.
- O fecho com o código 4004 mostra "Sala inexistente". "room full" mostra "Sala cheia", e uma sessão
  terminada ou expirada também tem mensagem própria. Há sempre forma de voltar ao início.
- Os eventos cujo `round_idx` não coincide com o da ronda local (`round_end`, `circuit_score`,
  `answer_ack`) são descartados.
- Se a ligação cair, aparece um ecrã com **Voltar a entrar**, **Ver resultados finais**
  (`GET /api/sessions/{code}/results`) e **Voltar ao início**. Se a quebra acontecer na última ronda,
  os resultados são pedidos automaticamente.
- *Keep-alive*: `ping` aplicacional a cada 20 s, mais pings WebSocket do OkHttp. Não há retentativas
  infinitas: cada erro HTTP é mostrado uma vez e o utilizador decide se tenta outra vez.

## Circuito de Energia (pormenores)

- **Controlo:** só o acelerómetro (`TYPE_ACCELEROMETER`, `SENSOR_DELAY_GAME`), sem setas, joystick nem
  toques. As leituras são processadas **apenas localmente** numa física simples (aceleração, atrito e
  ressalto nas paredes).
- **Coordenadas:** todos os valores `x`, `y` e `radius` são normalizados em [0, 1], com a origem no canto
  superior esquerdo. A conversão para píxeis é proporcional ao tamanho do `Canvas` (quadrado, com a
  largura do ecrã).
- **Ordem e permanência:** os nós só contam pela ordem de `energy_points`. Cada nó fica ativo depois de a
  esfera ficar dentro do raio durante `hold_ms` seguidos (entre 200 e 5000 ms, 1000 por omissão), e sair
  do raio reinicia a contagem. Depois de todos os nós, é preciso permanecer `hold_ms` na meta.
- **Envio:** `progress` a **12,5 Hz** (a cada 80 ms, dentro do intervalo de 10 a 15 Hz), apenas com
  `round_idx`, `x`, `y`, `active` e `done`. Ao concluir a meta, a app envia o `progress` final com
  `done = true` e logo a seguir um **único** `circuit_result` com `completed = true`, como pede a
  versão 1.1 do enunciado. `activated` é um inteiro.
- **Tempo esgotado:** a app deixa de enviar e espera pelo `round_end`. O servidor atribui os pontos dos
  nós já validados.
- **Pontuação:** a app nunca calcula pontos, só mostra os valores de `circuit_score` e `round_end`.

## Organização do projeto

### Estrutura do repositório

| Pasta ou ficheiro | Conteúdo |
|---|---|
| `app/src/main/java/pt/ipt/tpsi/quizarena/` | Código da app, dividido em camadas MVVM: `data/` (rede: HTTP, WebSocket e protocolo), `game/` (`GameViewModel`, estado e regras do circuito) e `ui/` (ecrãs Compose e tema). Ver a secção [Arquitetura](#arquitetura). |
| `app/src/main/res/` | Recursos: textos, cores, tema, ícone e as duas configurações de segurança de rede (`xml/`). |
| `app/src/test/` | Testes unitários (JUnit, MockWebServer), um ficheiro por área. Ver a secção [Testes](#testes). |
| `app/build.gradle.kts`, `gradle/libs.versions.toml` | Configuração do Gradle: SDKs, URLs do servidor em `BuildConfig` e versões das bibliotecas num único catálogo. |
| [`docs/`](docs/) | Guias de apoio: [TESTE-EMULADOR.md](docs/TESTE-EMULADOR.md) (como testar no emulador, incluindo a inclinação) e [SEGURANCA-REDE.md](docs/SEGURANCA-REDE.md) (tráfego sem TLS e passagem para `https`/`wss`). |
| [`ai-logs/`](ai-logs/) | Registo da utilização de IA, com uma pasta por elemento do grupo. |

### Como o trabalho foi organizado

1. **Planeamento (18/12/2026).** Lemos o enunciado v1.1 e fizemos um plano com o Claude antes de escrever
   código: camadas da app, ecrãs, contrato HTTP/WebSocket, regras do circuito, minSdk e permissões.
2. **Primeira versão (18/12/2026).** A app completa foi publicada no `main` (commit `32f4df4`), com testes
   unitários contra um servidor simulado. No mesmo dia testámo-la no emulador contra o servidor oficial e
   corrigimos três diferenças em relação ao servidor simulado (commit `c52754b`).
3. **Revisão, testes e correções (20 e 21/12/2026).** Cada ronda de testes deu origem a uma *issue* no
   GitHub e cada correção a um *pull request* num *branch* próprio (`claude/...`), com testes de regressão:

   | PR | Issue | O que corrige |
   |---|---|---|
   | #1 | — | Problemas da revisão de código: corrida na religação do WebSocket, tempo do *hold* do circuito e bloqueio da resposta |
   | #3 | #2 | Cinco problemas de interface do teste completo gravado de 20/12 |
   | #6 | #4, #5 | Reentrada a meio do jogo a mostrar o lobby e desconexão em segundo plano no Android 15+ |
   | #8 | #7 | Seis bugs menores do teste final de 21/12 |
   | #9 | — | Registo dos prompts de IA e atualização deste README |

   Os PRs #3, #6 e #8 foram feitos uns por cima dos outros, por isso o merge para o `main` foi feito por
   ordem (#1, #3, #6, #8) a 21/12/2026. Depois disso, um teste completo gravado a partir do `main` passou
   sem bugs da app. Os problemas que ficaram são do servidor (ver
   [limitações conhecidas](#requisitos-por-concluir-ou-limitações-conhecidas)).
4. **Testes.** Como nenhuma de nós tem um telemóvel Android, testámos sempre no emulador do Android Studio,
   contra o servidor oficial, com a inclinação do circuito controlada pelos *Virtual sensors* e um segundo
   jogador simulado. As sessões de 20 e 21/12 foram gravadas em vídeo, com capturas e um relatório. Os testes
   unitários (`./gradlew testDebugUnitTest`) correm em cada correção e não precisam de rede.
5. **Registo de IA.** Cada tarefa feita com o Claude tem um resumo em `ai-logs/michelle-matias/`, com o
   pedido, o que foi feito e os resultados (ver [Registo de Utilização de Inteligência Artificial](#registo-de-utilização-de-inteligência-artificial)).

## Arquitetura

```
app/src/main/java/pt/ipt/tpsi/quizarena/
├── MainActivity.kt          Ponto de entrada (Compose)
├── data/
│   ├── Models.kt            DTOs do contrato HTTP/WebSocket (kotlinx.serialization)
│   ├── Protocol.kt          Json (ignoreUnknownKeys = true), envelope {t, d}, mensagens cliente/servidor
│   ├── QuizApi.kt           Endpoints HTTP (OkHttp + corrotinas em Dispatchers.IO) e mensagens de erro PT
│   └── GameSocket.kt        WebSocket OkHttp exposto como Flow de eventos; envia join ao abrir
├── game/
│   ├── GameViewModel.kt     Máquina de estados do jogo (StateFlow), temporizador, envio de mensagens
│   ├── GameState.kt         Estado da UI (ecrãs, ronda, resultados)
│   ├── CircuitEngine.kt     Física e regras do circuito (Kotlin puro, testado em JUnit)
│   └── Messages.kt          Tradução dos erros do servidor para português
└── ui/
    ├── QuizArenaApp.kt      Escolha do ecrã, Snackbar, confirmação de saída
    ├── screens/             Home, Lobby, Ronda, Circuito (Canvas + sensor), Espera, Resultados, Pódio
    └── theme/               Cores e tema Material 3
```

- **Padrão:** MVVM com um único `GameViewModel` que expõe `StateFlow`s. A interface é declarativa e
  reage ao estado.
- **Concorrência:** toda a rede corre fora da main thread. O HTTP usa `withContext(Dispatchers.IO)` e o
  WebSocket corre nas threads do OkHttp, com os eventos entregues por `SharedFlow`. A física e o envio de
  `progress` correm numa corrotina em `Dispatchers.Default`.
- **Bibliotecas:** OkHttp 4 (HTTP e WebSocket), kotlinx.serialization (com
  `ignoreUnknownKeys = true` e `coerceInputValues = true`), corrotinas, Lifecycle e Material 3.
- **Servidor:** os URLs oficiais estão em `BuildConfig` (`app/build.gradle.kts`):
  `http://quiz-arena.pmonteiro.ovh/api/` e `ws://quiz-arena.pmonteiro.ovh/ws/player`. A propriedade
  `quizArena.secureTransport` muda-os para `https`/`wss` (ver [docs/SEGURANCA-REDE.md](docs/SEGURANCA-REDE.md)).
- **Ligações WebSocket:** cada `connect` cria uma nova geração de ligação, invalidada antes de a anterior
  fechar. Os callbacks atrasados de sockets antigos são ignorados, e um fecho voluntário não emite eventos.

### Testes

`./gradlew testDebugUnitTest` corre 92 testes (resultado de 21/12/2026, no `main`), todos sem rede real:
- `ProtocolTest`: todos os exemplos JSON do enunciado, chaves e tipos desconhecidos, mensagens mal
  formadas, formato exato de `join`, `answer`, `progress`, `circuit_result` e `ping`.
- `CircuitEngineTest`: ordem dos nós, `hold_ms` contínuo, reinício ao sair do raio, meta e limites da arena,
  e o limite de 50 ms por passo (um tick atrasado depois de voltar do segundo plano não ativa nós nem a meta).
- `GameSocketTest` e `ReconnectionTest`: callbacks de sockets antigos (fecho, falha, mensagem, abertura)
  depois de religar, religações seguidas, saída voluntária seguida de nova entrada e falha da ligação ativa.
- `AnswerSubmissionTest`: envio da resposta com sucesso, `send()` a falhar, nova tentativa, toques rápidos,
  quebra de ligação e pergunta nova durante o envio, e resposta depois do prazo.
- `NetworkSecurityConfigTest`: configurações de rede e esquemas coerentes dos endpoints.
- `GameFlowTest`: fluxo completo contra um servidor simulado (MockWebServer com HTTP e WebSocket).
  Verifica o código na *query string*, o `join` imediato, uma única resposta, o descarte de `round_end`
  com `round_idx` errado, a taxa de `progress` entre 10 e 15 Hz e as mensagens de erro em português.
- `RejoinTest`: voltar a entrar a meio do jogo vai para o ecrã de espera (nunca para o lobby) e a app
  volta a ligar-se sozinha quando regressa do segundo plano.
- `GameStateTest` e `FinalTestFixesTest`: correções de interface dos testes de 20 e 21/12 (contador
  depois do circuito, pódio, código em minúsculas, letra da resposta, ecrã inicial depois de "Sair").

## minSdk e targetSdk

- **minSdk = 26 (Android 8.0 Oreo).**
  - Nenhum dos elementos do grupo tem um telemóvel Android (ambos usamos iPhone), por isso a app foi
    desenvolvida e testada no emulador do Android Studio. Escolhemos um mínimo que abrange a grande
    maioria dos equipamentos Android ainda em uso (mais de 95% segundo o gráfico de distribuição do
    Android Studio), incluindo os telemóveis dos colegas e da sala de aula.
  - O Jetpack Compose e as bibliotecas usadas suportam este nível sem problemas. O API 26 permite também
    ícones adaptativos sem imagens PNG adicionais e tem `TYPE_ACCELEROMETER` e `SENSOR_DELAY_GAME`
    disponíveis em todos os dispositivos.
  - Subir o mínimo (por exemplo, para 29) excluiria telemóveis antigos que ainda existem nas turmas e não
    traria nenhuma API de que a app precise.
- **targetSdk = compileSdk = 35 (Android 15).** Com `targetSdk` 36, o Android 16 passa a ignorar o
  bloqueio de orientação em ecrãs grandes. Como o enunciado exige o modo vertical, mantemos o
  `targetSdk` 35.

## Permissões (AndroidManifest.xml)

| Declaração | Justificação |
|---|---|
| `android.permission.INTERNET` | É a **única permissão**. Serve para comunicar por HTTP e WebSocket com o servidor do Quiz Arena. É uma permissão "normal" e não é pedida ao utilizador. |
| `<uses-feature android:name="android.hardware.sensor.accelerometer" android:required="true"/>` | Não é uma permissão. Declara que a app precisa de acelerómetro (obrigatório para o Circuito de Energia), para que a loja não a ofereça a dispositivos sem esse sensor. O acelerómetro não exige permissão. |

A app **não** pede acesso à câmara, ao microfone, aos contactos, ao armazenamento nem à localização.

Outras configurações relevantes:
- `res/xml/network_security_config.xml`: o enunciado indica o servidor oficial com `http://` e `ws://`, e
  não foi possível confirmar se também aceita `https://` e `wss://`. Por isso o tráfego sem TLS é
  permitido **apenas** para `quiz-arena.pmonteiro.ovh`. Para todos os outros domínios
  continua bloqueado. **Bloqueador de publicação:** falta confirmar o suporte de `https`/`wss` no servidor
  (ver [docs/SEGURANCA-REDE.md](docs/SEGURANCA-REDE.md)). Com `quizArena.secureTransport=true` a app usa
  `network_security_config_strict.xml`, sem qualquer exceção.
- `android:screenOrientation="portrait"`: o ecrã está bloqueado em modo vertical.
- `android:allowBackup="false"`: a app não guarda dados pessoais.

## Segurança e privacidade

- Todo o texto vindo da API (`prompt`, `description`, `name`, `options[].text`) é desenhado com o
  `Text` do Compose, que mostra **texto simples** e nunca interpreta HTML nem scripts. Não há WebView.
- O repositório não contém segredos, *tokens* nem palavras-passe. O código de criação de salas é
  escrito pelo utilizador e não está no código.
- Para o servidor só vão o nome, a opção escolhida e as coordenadas normalizadas do circuito. As leituras
  em bruto do acelerómetro nunca saem do dispositivo.

## Requisitos por concluir ou limitações conhecidas

- **Teste no servidor oficial (18/12/2026, emulador API 37):** jogadas partidas completas em
  `quiz-arena.pmonteiro.ovh` nos níveis "Fundamentos" (escolha múltipla e verdadeiro/falso) e "Sensores"
  (dois circuitos de energia e uma pergunta), da criação da sala ao pódio. O teste encontrou três
  diferenças em relação ao servidor simulado, já corrigidas: o `time_s` chega como decimal (`20.0`), o
  tipo `true_false` aparece nos níveis públicos e a lista de níveis usa `title` e `rounds`.
- **Testes de 20 e 21/12/2026 (emulador, servidor oficial, gravados):** um teste completo, uma procura de
  bugs com 6 jogos e dois testes finais, o último a partir do `main` depois do merge dos PRs #1, #3, #6 e
  #8. Sem crashes. Foram corrigidos na app: a corrida na religação do WebSocket, o *hold* do circuito a
  contar tempo em segundo plano e a interface bloqueada após falha no envio da resposta (PR #1); cinco
  problemas de interface (PR #3, issue #2); a reentrada a meio do jogo a mostrar o lobby e a desconexão
  ao ir para segundo plano no Android 15+ (PR #6, issues #4 e #5); e seis bugs menores (PR #8, issue #7).
- **Reentrada após quebra de ligação:** "Voltar a entrar" volta a fazer `join` com o mesmo nome, e a app
  faz isso sozinha quando regressa do segundo plano. Se não houver rede, o código da sala é mantido.
- **Problemas do servidor (não da app), a comunicar ao docente:** a pontuação volta a 0 quando um jogador
  volta a entrar; carregar outra vez em "Começar Jogo" a meio do jogo repete a ronda; o servidor aceita
  nomes repetidos; `GET /api/sessions/{code}/results` devolve erro 500 nas salas terminadas (por isso
  "Ver resultados finais" mostra "Erro no servidor"); e a ronda só termina quando o tempo esgota.
- **Interrupções:** se a app for para segundo plano a meio de um circuito, o sensor é libertado e a
  esfera fica parada até a app voltar. Se o tempo acabar entretanto, o servidor fecha a ronda.

## Registo de Utilização de Inteligência Artificial

Disponibilização de uma pasta dedicada no repositório: [`ai-logs/`](ai-logs/), com o registo das
interações de cada elemento do grupo com ferramentas de IA.

| Ficheiro | Conteúdo |
|---|---|
| [`ai-logs/michelle-matias/PROMPTS.md`](ai-logs/michelle-matias/PROMPTS.md) | Os 20 prompts de Michelle ao Claude, por ordem cronológica, com data, hora e conversa. É uma **reformulação posterior** em linguagem técnica, não uma transcrição literal (ver a nota editorial no início do ficheiro). |
| `ai-logs/michelle-matias/AAAA-MM-DD-*.md` | Resumo de cada tarefa: o pedido, o que o Claude fez e os resultados. |
| [`ai-logs/juliana-barbosa/`](ai-logs/juliana-barbosa/) | Registo de Juliana Barbosa. |
