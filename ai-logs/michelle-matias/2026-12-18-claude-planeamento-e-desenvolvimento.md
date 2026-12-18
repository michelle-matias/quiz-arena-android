# 2026-12-18 — Claude (Anthropic): planeamento e desenvolvimento da app

- **Ferramenta:** Claude (modelo Claude Opus 5.5), numa conversa de projeto em claude.ai com
  execução de código (Claude Code).
- **Elemento:** Michelle Matias (28505)
- **Uso:** análise do enunciado, plano de trabalho, escrita do código completo da app, dos testes, do
  README e deste registo.

> Este ficheiro reproduz, por ordem, todas as mensagens da Michelle (sem alterações) e um resumo de
> cada resposta do assistente. A exportação integral da conversa deve ser acrescentada a esta pasta
> antes da entrega.

---

### 1. Michelle
> Help me work out a plan for this project. Ask me what I'm trying to accomplish and what I already have
> to work from. Then draft a short plan of two to four steps and wait for my edits before starting on
> the first step.

*(Pedido feito a partir de uma sugestão da própria ferramenta.)*

**Claude:** perguntou qual era o objetivo, que materiais já existiam e que restrições havia (prazo,
plataforma, critérios de avaliação).

### 2. Michelle
> https://politecnicotomar.sharepoint.com/:w:/r/teams/TESPTPSIMobile20262027/_layouts/15/Doc.aspx?... read
> and analise this really well and make a plan

**Claude:** explicou que não conseguia abrir o documento do SharePoint (exige autenticação) e pediu o
ficheiro .docx ou o texto.

### 3. Michelle
*(Enviou o ficheiro `Enunciado de Projeto_v1.1.docx`.)*

**Claude:** resumiu o enunciado: cliente Android nativo em Kotlin + Compose para o Quiz Arena, com
rondas de escolha múltipla e de circuito de energia. Assinalou os pontos fáceis de esquecer: o registo
obrigatório de IA, o `http`/`ws` em texto claro, a permissão INTERNET como única permissão,
`ignoreUnknownKeys`, o envio único de respostas, `progress` a 10–15 Hz, o controlo só por acelerómetro e
o código TPSI para criar salas. Propôs um plano de 4 passos (base e rede; fluxo completo com escolha
múltipla; circuito de energia; testes e entrega) e perguntou o prazo, o tamanho do grupo e o ponto de
partida.

### 4. Michelle
> its a group of 2 people, its due this monday and i didnt start anything yet so no repo yet I will want
> you to do the whole start to finish following the Enunciado as much as possible and all the rules that
> it comes with but at first i just want the plan

**Claude:** ajustou o plano ao prazo (sexta a segunda-feira) e listou o que seria preciso da equipa:
acesso ao GitHub, nomes e números, a versão Android dos telemóveis, os registos de IA e o Android Studio
para testar.

### 5. Michelle
> connected, Michelle Matias Nº 28505 / Juliana Barbosa Nº 28497. we both have iphone so we will have to
> rely on an emulator or something of the sorts

**Claude:** explicou que o emulador do Android Studio tem *Virtual sensors* para simular a inclinação e
propôs minSdk 26 com justificação. Pediu autorização para descarregar o Android SDK no seu ambiente de
trabalho e avisou que não conseguia aceder ao servidor `http`/`ws` a partir desse ambiente.

### 6. Michelle
> go

**Claude:** começou o passo 1 (SDK, projeto Gradle, manifesto, configuração de rede) e pediu à
Michelle que criasse o repositório vazio no GitHub, porque não tinha permissão para o criar.

### 7. Michelle
> done

**Claude:** ligou o projeto ao repositório e escreveu:
- a camada de rede (`Models.kt`, `Protocol.kt`, `QuizApi.kt`, `GameSocket.kt`);
- a lógica do jogo (`GameViewModel.kt`, `CircuitEngine.kt`, `Messages.kt`, `GameState.kt`);
- os ecrãs em Compose (Início, Lobby, Ronda, Circuito, Espera, Resultado, Pódio, Desconectado);
- 25 testes unitários, incluindo um servidor simulado (MockWebServer) com o contrato do enunciado;
- o README, o guia do emulador e esta pasta de registos.

Compilou a app (`assembleDebug`), correu os testes (todos passaram) e o *lint* do Android, e
corrigiu os avisos relevantes.
