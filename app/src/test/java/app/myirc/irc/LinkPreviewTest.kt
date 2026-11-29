package app.myirc.irc

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket

class LinkPreviewTest {
    private val html = """
        <html><head><title>Fallback &amp; Title</title>
        <meta property="og:title" content="Great &quot;Page&quot; &#39;1&#39;">
        <meta property="og:description" content="A &lt;nice&gt; page &#x263A;">
        <meta property="og:image" content="/img/cover.png">
        <meta property="og:site_name" content="Example">
        </head><body>x</body></html>
    """.trimIndent()

    @Test fun prefersOpenGraphAndDecodesEntities() {
        val p = parseLinkPreview("https://example.com/a/b", html)!!
        assertEquals("Great \"Page\" '1'", p.title)
        assertEquals("A <nice> page ☺", p.description)
        assertEquals("https://example.com/img/cover.png", p.image)
        assertEquals("Example", p.site)
    }
    @Test fun fallsBackToTitleTagAndHost() {
        val p = parseLinkPreview("https://example.com/", "<title> Just a title </title>")!!
        assertEquals("Just a title", p.title); assertEquals("example.com", p.site); assertNull(p.image)
    }
    @Test fun metaTagAttributeOrderDoesNotMatter() {
        val p = parseLinkPreview("https://e.com/", """<meta content="T" property="og:title">""")!!
        assertEquals("T", p.title)
    }
    @Test fun nothingUsefulReturnsNull() { assertNull(parseLinkPreview("https://e.com/", "<html></html>")) }

    @Test fun blocksPrivateAndNonHttpTargets() {
        for (u in listOf("http://localhost/x", "http://127.0.0.1/", "http://10.1.2.3/", "http://192.168.0.5/", "http://172.20.1.1/",
            "http://169.254.169.254/latest", "http://[::1]/", "ftp://example.com/", "file:///etc/passwd", "http://printer.local/", "javascript:alert(1)"))
            assertFalse(u, isPublicHttpUrl(u))
        for (u in listOf("https://example.com/x", "http://8.8.8.8/", "https://sub.example.org:8443/p?q=1"))
            assertTrue(u, isPublicHttpUrl(u))
    }

    private var server: ServerSocket? = null
    @After fun tearDown() { server?.close() }

    @Test fun fetcherRefusesLoopbackByDefault() {
        server = ServerSocket(0)
        assertNull(LinkPreviewFetcher().fetch("http://127.0.0.1:${server!!.localPort}/"))
    }

    @Test fun fetcherDownloadsAndParsesWhenAllowed() {
        server = ServerSocket(0)
        Thread {
            val s = server!!.accept()
            s.getInputStream().bufferedReader().readLine()
            val body = "<title>Local Hello</title>"
            s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body").toByteArray())
            s.close()
        }.apply { isDaemon = true; start() }
        val p = LinkPreviewFetcher(allowPrivateHosts = true).fetch("http://127.0.0.1:${server!!.localPort}/")
        assertEquals("Local Hello", p?.title)
    }

    @Test fun fetcherRejectsNonHtml() {
        server = ServerSocket(0)
        Thread {
            val s = server!!.accept(); s.getInputStream().bufferedReader().readLine()
            s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: 3\r\nConnection: close\r\n\r\nabc".toByteArray()); s.close()
        }.apply { isDaemon = true; start() }
        assertNull(LinkPreviewFetcher(allowPrivateHosts = true).fetch("http://127.0.0.1:${server!!.localPort}/"))
    }
}
