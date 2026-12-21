# 2026-12-20 — Teste completo gravado no emulador (Claude Code)

**Pedido (Michelle):** "do a full test of the product and show me a step by step recording"

**O que o Claude fez:**
- No Mac da Michelle: testou o branch `claude/project-thread-eu8hcf` (commit 50a31a9, correções do PR 1).
  74 testes unitários passaram e `assembleDebug` compilou.
- Jogou uma partida completa no emulador "Medium_Phone" contra `http://quiz-arena.pmonteiro.ovh`,
  com gravação de ecrã (`adb shell screenrecord`) e capturas numeradas.
- Segundo jogador simulado por um script WebSocket em Python (fora do repositório); inclinação com
  `adb emu sensor set acceleration x:y:z`.

**Resultado:** 15 de 16 passos PASS (sala inexistente, lista de níveis, código de criação inválido,
lobby em tempo real, circuito 1 concluído com +200, pergunta com bloqueio, resultados, pódio, Sair).
O circuito da ronda 2 ficou incompleto porque o script de inclinação não alcançou o nó 1 (encostado
à parede); a app mostrou corretamente "Circuito incompleto, +0".

**Pequenos problemas de interface encontrados (por corrigir):**
1. Depois de concluir um circuito aparece "0 de 2 jogadores já responderam" (o servidor não envia
   contagem nas rondas de circuito).
2. No pódio, o aviso "Bot saiu da sala" tapa o botão Sair durante uns segundos.
3. Com 2 jogadores o pódio mostra um 3.º lugar vazio.
4. O erro "Sala inexistente" continua visível ao mudar para o separador Criar sala.
5. A opção escolhida nunca aparece marcada, porque a app passa logo para o ecrã de espera.

## Correções (pedido: "yes fix them now create an issue do it then a pr")

- Issue #2 criada com os cinco problemas; corrigidos no branch `claude/project-thread-ekzg9n` (por cima do PR #1).
- Circuito: a app deixa de mostrar o total de respostas (o servidor não o envia nestas rondas).
- Pódio: sem aviso "saiu da sala" depois do fim do jogo; lugares sem jogador não aparecem.
- Ecrã inicial: mudar de separador apaga o erro anterior.
- A opção escolhida aparece ("A tua resposta: B · …") no ecrã de espera e no resultado.
- 3 testes novos; 77 testes passam.
