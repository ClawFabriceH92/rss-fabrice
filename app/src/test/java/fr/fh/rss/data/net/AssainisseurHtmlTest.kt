package fr.fh.rss.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le HTML des flux est du contenu tiers : la liste blanche doit retirer ce qui
 * peut rediriger ou espionner, et refuser les images qui ne sont pas en HTTPS.
 */
class AssainisseurHtmlTest {

    private val base = "https://exemple.fr/article"

    @Test
    fun `les balises actives sont retirees`() {
        val html = """
            <p>Bonjour</p>
            <script>alert(1)</script>
            <iframe src="https://exemple.fr/pub"></iframe>
            <form action="https://exemple.fr/vol"><input name="x"></form>
            <meta http-equiv="refresh" content="0;url=https://exemple.fr/phishing">
            <object data="x.swf"></object>
        """.trimIndent()

        val propre = AssainisseurHtml.nettoyer(html, base)

        assertTrue(propre.contains("Bonjour"))
        for (interdit in listOf("script", "iframe", "form", "meta", "object")) {
            assertFalse("$interdit doit disparaître : $propre", propre.contains("<$interdit"))
        }
    }

    @Test
    fun `un lien javascript perd son href`() {
        val propre = AssainisseurHtml.nettoyer(
            "<p><a href=\"javascript:alert(1)\">Cliquez</a></p>",
            base,
        )

        assertTrue(propre.contains("Cliquez"))
        assertFalse(propre.contains("javascript:"))
    }

    @Test
    fun `les liens relatifs deviennent absolus`() {
        val propre = AssainisseurHtml.nettoyer("<a href=\"/suite\">Suite</a>", base)

        assertTrue(propre, propre.contains("href=\"https://exemple.fr/suite\""))
    }

    @Test
    fun `une image http est supprimee et une image https conservee`() {
        val propre = AssainisseurHtml.nettoyer(
            "<img src=\"http://exemple.fr/pixel.gif\"><img src=\"https://exemple.fr/photo.jpg\">",
            base,
        )

        assertFalse(propre.contains("pixel.gif"))
        assertTrue(propre.contains("https://exemple.fr/photo.jpg"))
    }

    @Test
    fun `une image relative en https est resolue`() {
        val propre = AssainisseurHtml.nettoyer("<img src=\"/photo.jpg\">", base)

        assertTrue(propre, propre.contains("src=\"https://exemple.fr/photo.jpg\""))
    }

    @Test
    fun `le style inline ne peut pas charger de ressource distante`() {
        val propre = AssainisseurHtml.nettoyer(
            "<p style=\"background:url(http://exemple.fr/pixel)\">Texte</p>",
            base,
        )

        assertTrue(propre.contains("Texte"))
        assertFalse(propre, propre.contains("style="))
    }

    @Test
    fun `le texte enrichi courant est conserve`() {
        val propre = AssainisseurHtml.nettoyer(
            "<h2>Titre</h2><p><strong>Gras</strong> et <em>italique</em></p>" +
                "<ul><li>Un</li></ul><blockquote>Citation</blockquote><pre><code>x = 1</code></pre>",
            base,
        )

        for (attendu in listOf("<h2>", "<strong>", "<em>", "<ul>", "<li>", "<blockquote>", "<pre>")) {
            assertTrue("$attendu manquant : $propre", propre.contains(attendu))
        }
    }

    @Test
    fun `un contenu vide reste vide`() {
        assertEquals("", AssainisseurHtml.nettoyer("", base))
    }
}
