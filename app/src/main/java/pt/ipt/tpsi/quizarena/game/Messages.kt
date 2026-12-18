package pt.ipt.tpsi.quizarena.game

/** Tradução das mensagens de erro do servidor (inglês) para português de Portugal. */
object ErrorMessages {
    fun translate(serverMsg: String): String {
        val m = serverMsg.trim().lowercase()
        return when {
            m.contains("room full") || m.contains("full") -> "Sala cheia"
            m.contains("not found") -> "Sala inexistente"
            m.contains("already answered") -> "Já respondeste a esta ronda"
            m.contains("invalid option") -> "Opção inválida"
            m.contains("round expired") -> "O tempo desta ronda já terminou"
            m.contains("answer required") -> "Resposta em falta"
            m.contains("expired") -> "Sessão expirada"
            m.contains("finished") || m.contains("game over") -> "Sessão já terminada"
            m.contains("name") && (m.contains("taken") || m.contains("exists") || m.contains("in use") || m.contains("duplicate")) ->
                "Esse nome já está a ser usado nesta sala"
            m.contains("name") -> "Nome inválido"
            m.contains("not joined") || m.contains("join first") -> "Ainda não entraste na sala"
            m.contains("started") || m.contains("not in lobby") -> "O jogo já começou"
            m.isEmpty() -> "Erro desconhecido do servidor"
            else -> "Erro do servidor: $serverMsg"
        }
    }

    /** Erros que impedem a entrada na sala (o jogador volta ao início). */
    fun isFatalBeforeJoin(serverMsg: String): Boolean {
        val m = serverMsg.lowercase()
        return m.contains("full") || m.contains("not found") || m.contains("name") ||
            m.contains("finished") || m.contains("expired")
    }
}
