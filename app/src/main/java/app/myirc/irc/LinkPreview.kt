package app.myirc.irc

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.Collections

data class LinkPreview(val url: String, val title: String, val description: String?, val image: String?, val site: String)

private val MetaTag = Regex("""<meta\s+[^>]*>""", RegexOption.IGNORE_CASE)
private val Attr = Regex("""([a-zA-Z][\w:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
private val TitleTag = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val Entity = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")

private fun decodeEntities(s: String): String = Entity.replace(s) { m ->
    val e = m.groupValues[1]
    when {
        e.startsWith("#x") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
        e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
        else -> when (e) { "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "; else -> m.value }
    }
}

/** Extracts title/description/image from a page's HTML (Open Graph first, then Twitter cards, then `<title>`). */
fun parseLinkPreview(url: String, html: String): LinkPreview? {
    val meta = HashMap<String, String>()
    for (tag in MetaTag.findAll(html)) {
        val attrs = Attr.findAll(tag.value).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }
        val k = (attrs["property"] ?: attrs["name"])?.lowercase() ?: continue
        val v = attrs["content"] ?: continue
        meta.putIfAbsent(k, decodeEntities(v).trim())
    }
    fun pick(vararg keys: String) = keys.firstNotNullOfOrNull { meta[it]?.takeIf { v -> v.isNotBlank() } }
    val title = pick("og:title", "twitter:title")
        ?: TitleTag.find(html)?.groupValues?.get(1)?.let { decodeEntities(it).trim().replace(Regex("\\s+"), " ") }?.takeIf { it.isNotBlank() }
        ?: return null
    val desc = pick("og:description", "twitter:description", "description")
    val image = pick("og:image", "twitter:image")?.let { runCatching { URI(url).resolve(it).toString() }.getOrNull() }
    val site = pick("og:site_name") ?: runCatching { URI(url).host }.getOrNull() ?: url
    return LinkPreview(url, title.take(200), desc?.take(300), image, site)
}

private fun isPublicAddress(a: InetAddress): Boolean {
    if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
    val b = a.address
    if (b.size == 4 && (b[0].toInt() and 0xff) == 100 && (b[1].toInt() and 0xc0) == 64) return false      // CGNAT 100.64/10
    if (b.size == 16 && (b[0].toInt() and 0xfe) == 0xfc) return false                                   // IPv6 unique-local
    return true
}

private val Ipv4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

/** Syntactic check: http(s) only, and never a literal private/loopback address or an obviously local name. */
fun isPublicHttpUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    if (uri.scheme?.lowercase() !in listOf("http", "https")) return false
    val host = uri.host?.trim('[', ']')?.lowercase() ?: return false
    if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") ||
        host.endsWith(".localdomain") || host.endsWith(".lan") || host.endsWith(".home.arpa")) return false
    if (Ipv4.matches(host) || host.contains(':')) {
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false   // literals only, no DNS lookup
        return isPublicAddress(addr)
    }
    return true
}

/** Fetches and caches link previews. Requests to private networks are refused unless [allowPrivateHosts] (tests only). */
class LinkPreviewFetcher(private val allowPrivateHosts: Boolean = false) {
    private val cache: MutableMap<String, LinkPreview?> =
        Collections.synchronizedMap(object : LinkedHashMap<String, LinkPreview?>(64, 0.75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, LinkPreview?>) = size > 200
        })

    private fun allowed(url: String): Boolean {
        if (allowPrivateHosts) return runCatching { URI(url).scheme?.lowercase() in listOf("http", "https") }.getOrDefault(false)
        if (!isPublicHttpUrl(url)) return false
        val host = runCatching { URI(url).host }.getOrNull() ?: return false
        return runCatching { InetAddress.getAllByName(host).all { isPublicAddress(it) } }.getOrDefault(false)
    }

    /** Opens [start], following up to 3 redirects and re-validating every hop. */
    private fun open(start: String, accept: String): HttpURLConnection? {
        var url = start
        repeat(4) {
            if (!allowed(url)) return null
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 6000; c.readTimeout = 6000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; MyIRC link preview)")
            c.setRequestProperty("Accept", accept)
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: return null
                c.disconnect()
                url = runCatching { URI(url).resolve(loc).toString() }.getOrNull() ?: return null
            } else return if (code == 200) c else { c.disconnect(); null }
        }
        return null
    }

    fun fetch(url: String): LinkPreview? {
        synchronized(cache) { if (cache.containsKey(url)) return cache[url] }
        val result = runCatching {
            val c = open(url, "text/html,application/xhtml+xml") ?: return@runCatching null
            try {
                val type = c.contentType?.lowercase() ?: ""
                if (!type.contains("html")) return@runCatching null
                val charset = Regex("charset=([\\w-]+)").find(type)?.groupValues?.get(1)
                    ?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
                val buf = ByteArray(256 * 1024)
                var n = 0
                c.inputStream.use { ins ->
                    while (n < buf.size) { val r = ins.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                }
                parseLinkPreview(url, String(buf, 0, n, charset))
            } finally { c.disconnect() }
        }.getOrNull()
        cache[url] = result
        return result
    }

    /** Downloads a preview image (max 1.5 MB). */
    fun fetchImage(url: String): ByteArray? = runCatching {
        val c = open(url, "image/*") ?: return null
        try {
            if (c.contentType?.startsWith("image/") != true) return null
            val max = 1_500_000
            val out = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(16 * 1024)
            c.inputStream.use { ins ->
                while (out.size() < max) { val r = ins.read(tmp); if (r < 0) break; out.write(tmp, 0, r) }
            }
            if (out.size() >= max) null else out.toByteArray()
        } finally { c.disconnect() }
    }.getOrNull()
}

/** App-wide fetcher so previews are cached across messages. */
val SharedLinkFetcher = LinkPreviewFetcher()

/** First previewable URL in a message, or null. */
fun firstPreviewUrl(text: String): String? =
    UrlRegex.find(stripFormatting(text))?.value?.let { if (it.startsWith("www.", true)) "https://$it" else it }?.takeIf { isPublicHttpUrl(it) }
