package fr.fh.rss.data.net

import org.jsoup.Jsoup
import org.jsoup.safety.Safelist

/**
 * Nettoie le HTML d'un flux avant de l'injecter dans la WebView du lecteur.
 *
 * Le HTML des flux est fourni par des tiers : il ne doit pas pouvoir rediriger
 * la WebView (`meta refresh`), ni intégrer une page distante (`iframe`), ni
 * envoyer un formulaire ou poser un pixel de suivi. Seules les balises de
 * lecture d'un article sont conservées (liste blanche jsoup), les images
 * doivent être servies en HTTPS, et les liens sont rendus absolus pour que le
 * `WebViewClient` puisse les ouvrir dans le navigateur externe.
 */
object AssainisseurHtml {

    /**
     * Liste blanche : `relaxed()` autorise le texte, les titres, les listes,
     * les tableaux, les liens et les images ; elle refuse déjà `script`,
     * `iframe`, `form`, `meta`, `object` et `embed`.
     */
    private val liste: Safelist = Safelist.relaxed()
        .addTags("figure", "figcaption")
        .addAttributes("img", "alt", "title", "width", "height")
        .addAttributes("a", "title")
        // ftp n'a aucune raison d'être ouvert depuis un article.
        .removeProtocols("a", "href", "ftp")

    /**
     * [html] : corps de l'article ; [base] : adresse de l'article, pour
     * résoudre les liens et les images relatifs. Renvoie un fragment HTML sûr.
     */
    fun nettoyer(html: String, base: String?): String {
        if (html.isBlank()) return ""
        val uriBase = base.orEmpty()
        val propre = Jsoup.clean(html, uriBase, liste)
        val doc = Jsoup.parseBodyFragment(propre, uriBase)
        doc.outputSettings().prettyPrint(false)

        // `relaxed()` autorise l'attribut style : une règle CSS peut charger une
        // ressource distante (url(...)) sans passer par la liste blanche.
        doc.select("[style]").removeAttr("style")

        doc.select("img").forEach { image ->
            val source = image.absUrl("src").ifBlank { image.attr("src") }
            if (!source.startsWith("https://", ignoreCase = true)) {
                // Image en clair, relative ou de suivi : on ne la charge pas.
                image.remove()
            } else {
                image.attr("src", source)
                // srcset/sizes peuvent désigner des variantes en HTTP.
                image.removeAttr("srcset")
                image.removeAttr("sizes")
            }
        }

        doc.select("a[href]").forEach { lien ->
            val absolu = lien.absUrl("href")
            if (absolu.startsWith("http://", ignoreCase = true) ||
                absolu.startsWith("https://", ignoreCase = true)
            ) {
                lien.attr("href", absolu)
            } else {
                // Schéma inconnu (javascript:, intent:, file:) : on garde le
                // texte, sans lien cliquable.
                lien.removeAttr("href")
            }
        }

        return doc.body().html()
    }
}
