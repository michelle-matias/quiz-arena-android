# Segurança da rede: http/ws para https/wss

**Estado: bloqueador de publicação por resolver.** A app ainda fala com o servidor em texto claro
(`http://` e `ws://`), porque não foi possível confirmar que o servidor aceita `https://` e `wss://`.

## O problema

`res/xml/network_security_config.xml` permite tráfego em texto claro para `quiz-arena.pmonteiro.ovh`.
Tudo o que vai e vem do servidor pode ser lido ou alterado por quem estiver na mesma rede (Wi-Fi da
escola, por exemplo): nome do jogador, código da sala, respostas, progresso do circuito e pontuações.

## Onde estão os endpoints

Há um único sítio: `app/build.gradle.kts`, que gera `BuildConfig.API_BASE_URL` e
`BuildConfig.WS_PLAYER_URL`. O resto do código (`QuizApi`, `GameSocket`) só usa esses dois valores, e
`GameSocket.buildUrl` já suporta `wss://`.

| Uso | Atual | Seguro |
|---|---|---|
| API REST (`/api/levels`, `/api/sessions`, `/api/sessions/{code}`, `/start`, `/results`) | `http://quiz-arena.pmonteiro.ovh/api/` | `https://quiz-arena.pmonteiro.ovh/api/` |
| WebSocket do jogador | `ws://quiz-arena.pmonteiro.ovh/ws/player?code={CODE}` | `wss://quiz-arena.pmonteiro.ovh/ws/player?code={CODE}` |

Os caminhos, as mensagens JSON e o protocolo não mudam.

## Porque não mudou já

- O enunciado (secção 2.1) só indica `http://` e `ws://`.
- O ambiente onde a correção foi feita não consegue contactar o servidor, por isso não foi possível
  verificar o certificado TLS nem o *upgrade* WebSocket em `wss://`.
- Mudar para `https`/`wss` sem confirmar partiria a ligação ao jogo. Não há (nem deve haver) recurso
  automático a `http` quando o TLS falha.

## O que já está preparado

- Propriedade Gradle `quizArena.secureTransport` (em `gradle.properties`, a `false`).
- Com `true`, o build usa `https://` e `wss://` e o manifesto passa a usar
  `network_security_config_strict.xml`, que proíbe texto claro em todos os domínios. Não há exceções de
  certificados, `debug-overrides` nem confiança em certificados do utilizador.
- `NetworkSecurityConfigTest` verifica as duas configurações e que os esquemas dos dois endpoints são
  coerentes com a propriedade.

## Como verificar o servidor

Num computador com acesso ao servidor:

```bash
# 1. HTTPS e certificado válido para o nome (sem -k!)
curl -sv https://quiz-arena.pmonteiro.ovh/api/levels -o /dev/null

# 2. Upgrade WebSocket em TLS (deve responder "101 Switching Protocols")
curl -sv --http1.1 -o /dev/null \
  -H "Connection: Upgrade" -H "Upgrade: websocket" \
  -H "Sec-WebSocket-Version: 13" -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
  "https://quiz-arena.pmonteiro.ovh/ws/player?code=XXXXX"
```

Se os dois funcionarem: mudar `quizArena.secureTransport=true`, correr `./gradlew testDebugUnitTest`,
jogar uma partida completa no emulador e apagar `network_security_config.xml` (a versão com exceção).

## O que o servidor precisa (se ainda não tiver)

1. Certificado TLS válido e público (por exemplo Let's Encrypt) para `quiz-arena.pmonteiro.ovh`.
2. O *proxy* inverso (nginx, Caddy, ...) a servir `443` para `/api/` e `/ws/player`, com os cabeçalhos
   `Upgrade` e `Connection` passados ao backend para o WebSocket.
3. Idealmente, redirecionar `http` para `https` e ativar HSTS depois de os clientes migrarem.

Isto depende do docente (dono do servidor). Até lá, a exceção de texto claro mantém-se só para este
domínio e esta questão fica registada como bloqueador de publicação.
