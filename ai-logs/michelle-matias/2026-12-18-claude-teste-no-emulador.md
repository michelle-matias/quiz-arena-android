# 2026-12-18 — Teste no emulador contra o servidor real (Claude Code)

**Pedido (Michelle):** "test in android emulator"

**O que o Claude fez:**
- Compilou a app (`./gradlew assembleDebug`) e instalou-a no emulador "Medium_Phone" (API 37).
- Jogou contra `http://quiz-arena.pmonteiro.ovh` com o código de criação do docente, com um segundo
  jogador simulado por um pequeno script WebSocket em Python (só para teste, fora do repositório).
- Controlou a inclinação no Circuito de Energia com o comando da consola do emulador
  `adb emu sensor set acceleration x:y:z` (o mesmo que os *Virtual sensors*).

**Problemas encontrados e corrigidos:**
1. `round_start` trazia `"time_s": 20.0` (decimal). O modelo esperava `Int`, a mensagem era descartada e a
   app ficava parada no lobby. `RoundStartData.timeS` e `Challenge.timeS` passaram a `Double`.
2. O nível "Fundamentos" tem uma ronda `true_false` (com `options`), que aparecia como "Tipo não
   suportado". Passou a ser tratada como escolha múltipla (`ChallengeType.isChoice`).
3. `GET /api/levels` devolve `title` e `rounds`; a app mostrava "basics · 0 rondas". `Level` aceita os
   dois formatos (`displayName`, `displayRounds`).
- Dois testes novos em `ProtocolTest` com as mensagens reais do servidor.

**Verificado a funcionar:** "Sala inexistente", "Código de criação inválido", criar sala, entrar por
código (minúsculas convertidas), lobby em tempo real, perguntas com bloqueio após resposta, ecrã de
espera, resultado da ronda, circuito (nós por ordem, *hold*, meta, 200 pontos), pódio e **Sair**.
