package pt.ipt.tpsi.quizarena.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.ipt.tpsi.quizarena.data.Challenge
import pt.ipt.tpsi.quizarena.data.Option

class GameStateTest {

    private val challenge = Challenge(
        type = "multiple_choice",
        options = listOf(Option("A", "Afonso Henriques"), Option("B", "Abreu da Cunha"), Option("C", "")),
    )

    @Test
    fun `podio so desenha lugares com jogador`() {
        assertEquals(emptyList<Int>(), podiumPlaces(0))
        assertEquals(listOf(1), podiumPlaces(1))
        assertEquals(listOf(1, 2), podiumPlaces(2))
        assertEquals(listOf(1, 2, 3), podiumPlaces(3))
        assertEquals(listOf(1, 2, 3), podiumPlaces(8))
    }

    @Test
    fun `texto da opcao escolhida`() {
        assertEquals("A · Afonso Henriques", optionLabel(challenge, "A"))
        assertEquals("C", optionLabel(challenge, "C"))
        assertNull(optionLabel(challenge, "Z"))
        assertNull(optionLabel(challenge, null))
    }
}
