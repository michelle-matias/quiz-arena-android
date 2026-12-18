# Testar no emulador do Android Studio

Nenhum elemento do grupo tem um telemóvel Android, por isso todos os testes são feitos no emulador.

## 1. Criar o emulador (uma vez)

1. No Android Studio: **Tools → Device Manager → + (Create Virtual Device)**.
2. Escolher um telemóvel (ex.: **Pixel 8**) → **Next**.
3. Escolher uma imagem de sistema **API 35** (Android 15), descarregá-la se for preciso, e depois
   **Next → Finish**.

## 2. Correr a app

1. Abrir o projeto e esperar que o Gradle sincronize.
2. Selecionar o emulador na barra de cima e carregar em **Run ▶**.

## 3. Jogar uma partida de teste

1. Escrever um nome e abrir o separador **Criar sala de teste**.
2. Escolher um nível, escrever o código de criação dado pelo docente e tocar em **Criar sala e entrar**.
3. No lobby aparece o código da sala. Para ter um segundo jogador, há duas hipóteses:
   - abrir um segundo emulador (Device Manager → outro dispositivo → Run) e entrar com o código; ou
   - abrir o ecrã central (página web do docente) para ver o jogo em direto.
4. Tocar em **Começar Jogo**.

## 4. Controlar a inclinação (Circuito de Energia)

1. Na janela do emulador, clicar em **⋯ (Extended controls)** → **Virtual sensors** →
   separador **Device Pose**.
2. Arrastar o telemóvel virtual com o rato ou usar os cursores de rotação. Conforme a versão do
   emulador, chamam-se **Roll / Pitch** ou **Y-Rot / X-Rot**:
   - **Roll** (ou **Y-Rot**) inclina para a esquerda ou direita, e a esfera anda na horizontal;
   - **Pitch** (ou **X-Rot**) inclina para a frente ou para trás, e a esfera anda na vertical.
3. Levar a esfera ao nó 1 e mantê-la lá até o anel branco fechar. Depois fazer o mesmo nos nós 2 e 3
   e, por fim, na **META**.
4. Ao concluir aparece "Circuito concluído — a aguardar pelos restantes jogadores…" e, no fim da
   ronda, os pontos.

Dica: em **Device Pose**, use valores pequenos (10° a 20°). Para parar a esfera, volte a 0°.

## 5. Coisas a verificar antes da entrega

- [ ] Código errado → "Sala inexistente".
- [ ] Código de criação errado → "Código de criação inválido".
- [ ] Responder a uma pergunta → as opções ficam bloqueadas e aparece o ecrã de espera.
- [ ] Circuito: os nós só contam pela ordem certa e é preciso manter a esfera parada sobre cada um.
- [ ] Nível com perguntas e circuitos misturados até ao pódio final.
- [ ] **Sair** no pódio volta ao ecrã inicial.
