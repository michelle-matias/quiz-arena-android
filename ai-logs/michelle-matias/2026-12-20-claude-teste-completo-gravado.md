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

## Caça a bugs e correção do B1 e do B3 (pedidos: "test the app again and try to find any bugs"; "cria issues para a b1 e b3 e faz-los quando acabares cria pr")

- Novo teste no emulador contra o servidor real (6 jogos): 4 bugs graves (B1, B3 na app; B2, B4 no servidor) e um médio (B5).
- Issues #4 (B1) e #5 (B3) criadas e corrigidas no branch `claude/fix-rejoin-background`:
  - B1: o primeiro `state` de cada ligação decide o ecrã; com `status:"active"` vai para "aguarda pela próxima ronda" mesmo que o `lobby` tenha chegado antes.
  - B3: ao voltar ao primeiro plano (`ON_START`) com a ligação perdida, a app volta a entrar sozinha; uma reentrada falhada fica no ecrã de ligação perdida com o código da sala; se o jogo acabou entretanto, mostra os resultados.
- 8 testes novos em `RejoinTest` (5 falham sem a correção); 85 testes passam.
