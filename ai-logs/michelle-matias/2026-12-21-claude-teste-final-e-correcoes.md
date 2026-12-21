# 2026-12-21 — Teste final gravado e correção de seis bugs da app (Claude Code)

**Pedido (Michelle):** "faz um último teste e grava, ver se há erros ou bugs meus, não do servidor. Grava o
processo." Depois: criar uma issue com a mesma estrutura das anteriores, corrigir e abrir um PR.

**O que o Claude fez:**
1. **Teste final** no emulador do Mac (AVD Medium_Phone, API 37) contra o servidor real, com o código do
   PR #6 (commit 81decd3). 14 minutos gravados em 5 vídeos, 71 capturas e relatório em português
   (`teste-final-2026-12-21/RELATORIO.md`, fora do repositório). Sem crashes. As correções de #4 e #5
   funcionam. Ficaram 6 bugs pequenos da app (B6, B7, B8, B10, B11, B13).
2. **Issue #7** com os seis bugs, na estrutura das issues anteriores.
3. **Correções:**
   - B6: deixa de enviar `circuit_progress` nos últimos 300 ms da ronda e não mostra "round expired" num circuito.
   - B7: o código de criação é enviado em maiúsculas.
   - B8: o campo do código da sala já não muda o texto enquanto o teclado o compõe; as maiúsculas são só visuais.
   - B10: "A tua resposta" usa a letra do botão (posição da opção), não o id do servidor.
   - B11: separador, nível e código de criação ficam no `HomeState` do ViewModel e sobrevivem ao jogo.
   - B13: o diálogo do lobby diz "Vais sair da sala …"; os nomes no pódio terminam em "…".
- Testes novos em `FinalTestFixesTest` (92 testes no total, todos passam).
