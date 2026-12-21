# 2026-12-20 — Correção de quatro problemas da revisão de código (Claude Code)

**Pedido (Michelle):** atuar como engenheiro Android sénior e corrigir quatro problemas encontrados numa
revisão de código, com testes de regressão: tráfego em texto claro, corrida na religação do WebSocket,
tempo em segundo plano a contar no *hold* do circuito e interface bloqueada quando o envio da resposta
falha.

**O que o Claude fez:**
1. **Texto claro (por resolver):** não conseguiu contactar o servidor para confirmar `https`/`wss`, por
   isso não mudou os endereços. Centralizou o esquema numa propriedade Gradle
   (`quizArena.secureTransport`), criou uma configuração de rede estrita para quando o servidor suportar
   TLS e documentou o bloqueador em `docs/SEGURANCA-REDE.md`.
2. **Religação:** `GameSocket` passou a ter gerações de ligação. A geração é invalidada antes do fecho
   assíncrono e os callbacks de sockets antigos são ignorados. Cada evento traz o id da ligação e o
   `GameViewModel` confirma-o antes de mexer no estado.
3. **Circuito:** `CircuitEngine.step` usa o mesmo intervalo limitado (máx. 50 ms, `MAX_STEP_MS`) para a
   física e para o *hold*.
4. **Resposta:** a opção só fica bloqueada se `send()` aceitar a mensagem; respostas fora do prazo não são
   enviadas; um `answer_ack` recusado volta a permitir escolher (sem reenvio automático).
- Testes novos: `GameSocketTest`, `ReconnectionTest`, `AnswerSubmissionTest`, `NetworkSecurityConfigTest`
  e casos novos em `CircuitEngineTest` (74 testes no total). 12 dos testes novos falham no código antigo.
