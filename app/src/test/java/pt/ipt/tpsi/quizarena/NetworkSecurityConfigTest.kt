package pt.ipt.tpsi.quizarena

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Configuração de rede (revisão: tráfego em texto claro). Os testes correm na pasta do módulo app.
 * Ver docs/SEGURANCA-REDE.md.
 */
class NetworkSecurityConfigTest {

    private val host = "quiz-arena.pmonteiro.ovh"

    private fun xml(name: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/xml/$name.xml")).documentElement

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    /** Nenhuma configuração pode enfraquecer a validação de certificados. */
    private fun assertNoTrustWeakening(root: Element) {
        assertTrue("sem debug-overrides", root.children("debug-overrides").isEmpty())
        root.children("certificates").forEach {
            assertEquals("só âncoras do sistema", "system", it.getAttribute("src"))
        }
    }

    @Test
    fun `configuracao estrita proibe texto claro em todos os dominios`() {
        val root = xml("network_security_config_strict")
        assertEquals("false", root.children("base-config").single().getAttribute("cleartextTrafficPermitted"))
        assertTrue(root.children("domain-config").none { it.getAttribute("cleartextTrafficPermitted") == "true" })
        assertNoTrustWeakening(root)
    }

    @Test
    fun `configuracao temporaria so abre excecao para o servidor do jogo`() {
        val root = xml("network_security_config")
        assertEquals("false", root.children("base-config").single().getAttribute("cleartextTrafficPermitted"))
        val exceptions = root.children("domain-config").filter { it.getAttribute("cleartextTrafficPermitted") == "true" }
        assertEquals(1, exceptions.size)
        val domain = exceptions.single().children("domain").single()
        assertEquals(host, domain.textContent.trim())
        assertEquals("false", domain.getAttribute("includeSubdomains"))
        assertNoTrustWeakening(root)
    }

    @Test
    fun `manifesto usa a configuracao escolhida pelo build e nao permite texto claro global`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:networkSecurityConfig=\"\${networkSecurityConfig}\""))
        assertFalse(manifest.contains("usesCleartextTraffic=\"true\""))
    }

    @Test
    fun `endpoints usam o mesmo servidor e esquemas coerentes com o transporte escolhido`() {
        val api = URI(BuildConfig.API_BASE_URL)
        val ws = URI(BuildConfig.WS_PLAYER_URL)
        assertEquals(host, api.host)
        assertEquals(host, ws.host)
        assertEquals("/api/", api.path)
        assertEquals("/ws/player", ws.path)
        if (BuildConfig.SECURE_TRANSPORT) {
            assertEquals("https", api.scheme)
            assertEquals("wss", ws.scheme)
        } else {
            // Só enquanto o suporte de TLS do servidor não estiver confirmado (bloqueador de publicação).
            assertEquals("http", api.scheme)
            assertEquals("ws", ws.scheme)
        }
    }
}
