package pt.ipt.tpsi.quizarena.data

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifica o contrato de mensagens com os exemplos JSON do enunciado (secções 5 e 6). */
class ProtocolTest {

    private fun obj(text: String) = QuizJson.parseToJsonElement(text).jsonObject

    @Test
    fun `join tem envelope t e d com name`() {
        val o = obj(ClientMessages.join("Ana"))
        assertEquals("join", o["t"]!!.jsonPrimitive.content)
        assertEquals("Ana", o["d"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `answer usa o campo answer com o id da opcao e nunca option_id`() {
        val d = obj(ClientMessages.answer("opt_2"))["d"]!!.jsonObject
        assertEquals("opt_2", d["answer"]!!.jsonPrimitive.content)
        assertFalse(d.containsKey("option_id"))
        assertEquals(setOf("answer"), d.keys)
    }

    @Test
    fun `progress tem todos os campos obrigatorios`() {
        val d = obj(ClientMessages.progress(ProgressData(2, 0.42, 0.61, listOf("e1"), false)))["d"]!!.jsonObject
        assertEquals(setOf("round_idx", "x", "y", "active", "done"), d.keys)
        assertEquals(2, d["round_idx"]!!.jsonPrimitive.int)
        assertEquals("e1", d["active"]!!.jsonArray[0].jsonPrimitive.content)
    }

    @Test
    fun `circuit_result envia activated como inteiro`() {
        val d = obj(
            ClientMessages.circuitResult(CircuitResultData(2, 3, true, 17400, 0.81, 0.79, 1730000017400))
        )["d"]!!.jsonObject
        assertEquals(3, d["activated"]!!.jsonPrimitive.int)
        assertEquals("true", d["completed"]!!.jsonPrimitive.content)
        assertEquals("17400", d["elapsed_ms"]!!.jsonPrimitive.content)
    }

    @Test
    fun `ping tem d vazio`() {
        val o = obj(ClientMessages.ping())
        assertEquals("ping", o["t"]!!.jsonPrimitive.content)
        assertTrue(o["d"]!!.jsonObject.isEmpty())
    }

    @Test
    fun `round_start de escolha multipla do enunciado`() {
        val e = ServerEvent.parse(
            """{"t":"round_start","d":{"round_idx":0,"total_rounds":3,"time_s":30,"challenge":{"id":"q1",
            "type":"multiple_choice","prompt":"Quem foi o primeiro rei de Portugal?","description":null,"media":null,
            "time_s":30,"options":[{"id":"A","text":"D. Afonso Henriques"},{"id":"B","text":"D. Sancho I"},
            {"id":"C","text":"D. Dinis"},{"id":"D","text":"D. João I"}],"params":{},"fallback":null}}}"""
        ) as ServerEvent.RoundStart
        assertEquals(0, e.data.roundIdx)
        assertEquals(3, e.data.totalRounds)
        assertEquals("multiple_choice", e.data.challenge.type)
        assertEquals(4, e.data.challenge.options.size)
        assertEquals("A", e.data.challenge.options[0].id)
    }

    @Test
    fun `round_start de circuito de energia do enunciado`() {
        val e = ServerEvent.parse(
            """{"t":"round_start","d":{"round_idx":1,"total_rounds":3,"time_s":45,"challenge":{"id":"ec1",
            "type":"energy_circuit","prompt":"Ativa os nós de energia pela ordem indicada",
            "description":"Inclina o telemóvel","media":null,"time_s":45,"options":[],
            "params":{"energy_points":[{"id":"e1","x":0.25,"y":0.30,"radius":0.06},
            {"id":"e2","x":0.70,"y":0.45,"radius":0.06},{"id":"e3","x":0.40,"y":0.75,"radius":0.06}],
            "goal":{"x":0.80,"y":0.85,"radius":0.08},"hold_ms":1000},"fallback":null}}}"""
        ) as ServerEvent.RoundStart
        val p = e.data.challenge.params
        assertEquals(3, p.energyPoints.size)
        assertEquals("e2", p.energyPoints[1].id)
        assertEquals(0.08, p.goal!!.radius, 1e-9)
        assertEquals(1000L, p.holdMs)
    }

    @Test
    fun `hold_ms em falta usa 1000 por omissao`() {
        val e = ServerEvent.parse(
            """{"t":"round_start","d":{"round_idx":1,"challenge":{"type":"energy_circuit",
            "params":{"energy_points":[],"goal":{"x":0.5,"y":0.5,"radius":0.1}}}}}"""
        ) as ServerEvent.RoundStart
        assertEquals(1000L, e.data.challenge.params.holdMs)
    }

    @Test
    fun `chaves desconhecidas sao ignoradas`() {
        val e = ServerEvent.parse(
            """{"t":"answer_count","d":{"answered":3,"total":8,"novo_campo":{"a":1}},"extra":true}"""
        ) as ServerEvent.AnswerCount
        assertEquals(3, e.data.answered)
        assertEquals(8, e.data.total)
    }

    @Test
    fun `tipos desconhecidos tornam-se Unknown`() {
        val e = ServerEvent.parse("""{"t":"circuit_state","d":{"players":[]}}""")
        assertTrue(e is ServerEvent.Unknown)
    }

    @Test
    fun `mensagens mal formadas nao lancam excecao`() {
        assertNull(ServerEvent.parse("isto não é json"))
        assertNull(ServerEvent.parse("""{"d":{}}"""))
    }

    @Test
    fun `round_end de circuito com correct_option vazio`() {
        val e = ServerEvent.parse(
            """{"t":"round_end","d":{"round_idx":1,"correct_option":{"ids":[],"texts":[],"id":null,"text":null},
            "scores":[{"name":"Ana","score":130}]}}"""
        ) as ServerEvent.RoundEnd
        assertTrue(e.data.correctOption!!.ids.isEmpty())
        assertNull(e.data.correctOption!!.id)
        assertEquals(130, e.data.scores[0].score)
    }

    @Test
    fun `restantes eventos do servidor do enunciado`() {
        assertTrue(ServerEvent.parse("""{"t":"lobby","d":{"host":"Ana","players":[{"name":"Ana","score":0}]}}""") is ServerEvent.Lobby)
        val st = ServerEvent.parse(
            """{"t":"state","d":{"code":"ABC12","level_id":"geral_01","mode":"test","status":"lobby","player_count":2,
            "max_players":30,"current_round":0,"host":"Ana","players":[{"name":"Ana","score":0},{"name":"Bruno","score":0}]}}"""
        ) as ServerEvent.State
        assertEquals("ABC12", st.data.code)
        assertEquals(2, st.data.players.size)
        assertTrue((ServerEvent.parse("""{"t":"answer_ack","d":{"accepted":true,"round":0}}""") as ServerEvent.AnswerAck).data.accepted)
        assertEquals(130, (ServerEvent.parse("""{"t":"circuit_score","d":{"round_idx":1,"points":130}}""") as ServerEvent.CircuitScore).data.points)
        assertEquals(2, (ServerEvent.parse("""{"t":"game_over","d":{"scores":[{"name":"Ana","score":140},{"name":"Bruno","score":90}]}}""") as ServerEvent.GameOver).data.scores.size)
        assertEquals("Bruno", (ServerEvent.parse("""{"t":"player_left","d":{"name":"Bruno","player_count":1}}""") as ServerEvent.PlayerLeft).data.name)
        assertEquals("already answered", (ServerEvent.parse("""{"t":"error","d":{"msg":"already answered"}}""") as ServerEvent.Error).data.msg)
        assertEquals(ServerEvent.Pong, ServerEvent.parse("""{"t":"pong","d":{}}"""))
    }

    @Test
    fun `texto com html fica intacto como texto simples`() {
        val e = ServerEvent.parse("""{"t":"lobby","d":{"players":[{"name":"<script>alert(1)</script>","score":0}]}}""") as ServerEvent.Lobby
        assertEquals("<script>alert(1)</script>", e.data.players[0].name)
    }

    @Test
    fun `round_start do servidor real com time_s decimal e true_false`() {
        // Mensagem copiada do servidor quiz-arena.pmonteiro.ovh (time_s chega como 15.0).
        val e = ServerEvent.parse(
            """{"t":"round_start","d":{"round_idx":2,"total_rounds":3,"time_s":15.0,"challenge":{"id":"basics-3",
            "type":"true_false","prompt":"A água ferve a 100 °C ao nível do mar.","media":null,"time_s":15,
            "options":[{"id":"true","text":"Verdadeiro"},{"id":"false","text":"Falso"}],"params":{},"fallback":null,
            "description":null}}}"""
        ) as ServerEvent.RoundStart
        assertEquals(15.0, e.data.timeS, 0.0)
        assertTrue(ChallengeType.isChoice(e.data.challenge.type))
        assertEquals(2, e.data.challenge.options.size)
    }

    @Test
    fun `nivel do servidor real usa title e rounds`() {
        val l = QuizJson.decodeFromString(
            Level.serializer(),
            """{"id":"basics","title":"Fundamentos","kind":"normal","status":"published","rounds":3,"tags":[]}""",
        )
        assertEquals("Fundamentos", l.displayName)
        assertEquals(3, l.displayRounds)
    }
}
