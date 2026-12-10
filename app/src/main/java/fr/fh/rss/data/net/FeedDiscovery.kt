package fr.fh.rss.data.net

import org.jsoup.Jsoup

/** Détection du flux d'un site à partir de son HTML, puis des adresses habituelles. */
object FeedDiscovery {

    private val typesFlux = setOf(
        "application/rss+xml",
        "application/atom+xml",
        "application/feed+json",
        "application/json",
        "application/rdf+xml",
        "text/xml",
        "application/xml",
    )

    /** Liens `<link rel="alternate">` d'une page HTML, dans l'ordre du document. */
    fun fromHtml(html: String, baseUrl: String): List<String> {
        val doc = runCatching { Jsoup.parse(html, baseUrl) }.getOrNull() ?: return emptyList()
        val liens = mutableListOf<String>()
        for (link in doc.select("link[href]")) {
            val rel = link.attr("rel").lowercase()
            val type = link.attr("type").lowercase().substringBefore(';').trim()
            if (!rel.contains("alternate")) continue
            if (type.isNotEmpty() && type !in typesFlux) continue
            val href = link.attr("abs:href").ifBlank { link.attr("href") }
            if (href.startsWith("http") && href !in liens) liens += href
        }
        return liens
    }

    /** Adresses à essayer quand aucune balise n'est trouvée. */
    fun candidates(siteUrl: String): List<String> {
        val base = siteUrl.trim().trimEnd('/')
        val origine = runCatching {
            val uri = java.net.URI(base)
            "${uri.scheme}://${uri.authority}"
        }.getOrNull() ?: return emptyList()
        val chemins = listOf("/feed", "/feed/", "/rss", "/rss.xml", "/atom.xml", "/index.xml", "/feed.xml")
        return chemins.map { origine + it }
    }

    /** Vrai si le corps ressemble à un flux (et non à une page HTML). */
    fun looksLikeFeed(body: String): Boolean {
        val debut = body.trimStart().take(1200).lowercase()
        if (debut.startsWith("{")) return debut.contains("\"items\"") || debut.contains("\"version\"")
        val marqueurs = listOf("<rss", "<feed", "<rdf").map { debut.indexOf(it) }.filter { it >= 0 }
        val flux = marqueurs.minOrNull() ?: return false
        // Une page HTML qui cite un flux plus loin (lien, exemple) reste une page.
        val page = listOf("<!doctype html", "<html").map { debut.indexOf(it) }.filter { it >= 0 }.minOrNull()
        return page == null || flux < page
    }

    /**
     * Normalise une adresse de flux. N'accepte que http(s), `feed://` et
     * `rss://` : une activité exportée peut recevoir n'importe quel schéma
     * (`file:`, `intent:`, `content:`), qui ne doit jamais devenir une requête.
     * Renvoie une chaîne vide pour un schéma inconnu ou un hôte absent.
     */
    fun normalizeUrl(saisie: String): String {
        val net = saisie.trim()
        if (net.isEmpty()) return ""

        val avant = net.substringBefore(':', "")
        val apres = net.substringAfter(':', "")
        val ressembleASchema = avant.isNotEmpty() &&
            avant.matches(Regex("[a-zA-Z][a-zA-Z0-9+.-]*")) &&
            avant.none { it == '.' } &&
            apres.firstOrNull()?.isDigit() != true

        val url = when {
            net.startsWith("http://") || net.startsWith("https://") -> net
            ressembleASchema -> when (avant.lowercase()) {
                "feed", "rss" -> "https://" + apres.removePrefix("//")
                else -> return ""
            }
            else -> "https://$net"
        }
        return runCatching { java.net.URI(url) }
            .getOrNull()
            ?.takeIf { !it.host.isNullOrBlank() }
            ?.toString()
            .orEmpty()
    }
}
