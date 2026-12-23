package com.samur005.youtubex.update

import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Простой локальный HTTP-сервер для имитации GitHub. */
class TinyHttpServer {
    class Req(val path: String, val headers: Map<String, String>)
    class Resp(val code: Int, val body: ByteArray, val headers: Map<String, String> = emptyMap(), val breakAfter: Int = -1)

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val base = "http://127.0.0.1:" + socket.localPort
    @Volatile private var running = true
    var handler: (Req) -> Resp = { Resp(404, ByteArray(0)) }

    init {
        thread(isDaemon = true) {
            while (running) {
                val s = try { socket.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { handle(s) }
            }
        }
    }

    private fun handle(s: Socket) {
        s.use {
            val input = it.getInputStream().bufferedReader()
            val line = input.readLine() ?: return
            val path = line.split(' ').getOrElse(1) { "/" }
            val headers = HashMap<String, String>()
            while (true) {
                val h = input.readLine() ?: break
                if (h.isEmpty()) break
                val i = h.indexOf(':')
                if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
            }
            val r = handler(Req(path, headers))
            val out = it.getOutputStream()
            val sb = StringBuilder("HTTP/1.1 " + r.code + " X\r\n")
            r.headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
            sb.append("Content-Length: ").append(r.body.size).append("\r\nConnection: close\r\n\r\n")
            out.write(sb.toString().toByteArray())
            if (r.breakAfter in 0 until r.body.size) {
                out.write(r.body, 0, r.breakAfter)
                out.flush()
            } else {
                out.write(r.body)
                out.flush()
            }
        }
    }

    fun stop() { running = false; socket.close() }
}

/** Имитация обновления с локального сервера: проверка релиза, ошибки GitHub, загрузка и докачка. */
class MockServerUpdateTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: TinyHttpServer
    private val apkBytes = ByteArray(300_000) { (it * 31 % 251).toByte() }
    private val apkSha = MessageDigest.getInstance("SHA-256").digest(apkBytes).joinToString("") { String.format("%02x", it) }
    @Volatile var latestStatus = 200
    @Volatile var latestBody = ""
    @Volatile var latestHeaders = mapOf<String, String>()
    @Volatile var breakDownloadAfter: Int = -1
    val downloadRequests = AtomicInteger()
    val rangeHeaders = java.util.Collections.synchronizedList(mutableListOf<String?>())

    private fun releaseJson(sha: String? = apkSha): String {
        val digest = if (sha != null) "\"digest\":\"sha256:" + sha + "\"," else ""
        return "{\"tag_name\":\"v3.0.1\",\"name\":\"YouTube X v3.0.1\",\"draft\":false,\"prerelease\":false,\"body\":\"notes\"," +
            "\"assets\":[{\"name\":\"YouTube-X-v3.0.1.apk\",\"state\":\"uploaded\",\"size\":" + apkBytes.size + "," + digest +
            "\"browser_download_url\":\"" + server.base + "/download/YouTube-X-v3.0.1.apk\"}]}"
    }

    @Before fun start() {
        server = TinyHttpServer()
        server.handler = { req ->
            when {
                req.path == "/repos/samur005/YouTube-X/releases/latest" ->
                    TinyHttpServer.Resp(latestStatus, latestBody.toByteArray(), latestHeaders)
                req.path.startsWith("/repos/samur005/YouTube-X/releases") ->
                    TinyHttpServer.Resp(200, "[]".toByteArray())
                req.path.startsWith("/download/") -> {
                    downloadRequests.incrementAndGet()
                    val range = req.headers["range"]
                    rangeHeaders.add(range)
                    val start = range?.removePrefix("bytes=")?.removeSuffix("-")?.toIntOrNull() ?: 0
                    val slice = apkBytes.copyOfRange(start, apkBytes.size)
                    val h = HashMap<String, String>()
                    h["Accept-Ranges"] = "bytes"
                    if (start > 0) h["Content-Range"] = "bytes " + start + "-" + (apkBytes.size - 1) + "/" + apkBytes.size
                    TinyHttpServer.Resp(if (start > 0) 206 else 200, slice, h, breakDownloadAfter)
                }
                else -> TinyHttpServer.Resp(404, ByteArray(0))
            }
        }
        latestBody = releaseJson()
    }

    @After fun stop() = server.stop()

    private fun client(baseUrl: String = server.base) =
        GitHubReleaseClient({ OkHttpClient() }, apiBase = baseUrl, allowInsecureForTests = true)

    @Test fun findsNewerReleaseAndDownloadsAndVerifies() {
        val outcome = client().checkLatest()
        assertTrue(outcome.toString(), outcome is CheckOutcome.Release)
        val release = (outcome as CheckOutcome.Release).info
        assertTrue(AppVersion.isNewer(release.version.toString(), "3.0.0"))
        assertEquals(apkSha, release.sha256)

        val part = File(tmp.root, "u.apk.part")
        val chain = client().download(release.assetUrl, part, release.assetSize) { _, _ -> }
        assertTrue(chain.isNotEmpty())
        assertArrayEquals(apkBytes, part.readBytes())
        assertEquals(apkSha, ApkVerifier.sha256Hex(part))
        assertEquals(null, ApkVerifier.checkDigest(ApkVerifier.sha256Hex(part), release.sha256))
    }

    @Test fun tamperedAssetIsRejectedByDigest() {
        latestBody = releaseJson(sha = "0".repeat(64))
        val release = (client().checkLatest() as CheckOutcome.Release).info
        val part = File(tmp.root, "t.apk.part")
        client().download(release.assetUrl, part, release.assetSize) { _, _ -> }
        val r = ApkVerifier.checkDigest(ApkVerifier.sha256Hex(part), release.sha256)
        assertEquals(VerifyResult.Reason.DIGEST_MISMATCH, r!!.reason)
    }

    @Test fun interruptedDownloadIsResumedWithRange() {
        val release = (client().checkLatest() as CheckOutcome.Release).info
        val part = File(tmp.root, "r.apk.part")
        breakDownloadAfter = 100_000
        var failed = false
        try {
            client().download(release.assetUrl, part, release.assetSize) { _, _ -> }
        } catch (e: java.io.IOException) {
            failed = true
        }
        assertTrue("обрыв должен дать ошибку", failed)
        assertTrue("частичный файл сохранён для докачки: " + part.length(), part.exists() && part.length() in 1 until apkBytes.size.toLong())
        breakDownloadAfter = -1
        client().download(release.assetUrl, part, release.assetSize) { _, _ -> }
        assertArrayEquals(apkBytes, part.readBytes())
        assertTrue(rangeHeaders.last()!!.startsWith("bytes="))
        assertEquals(2, downloadRequests.get())
    }

    @Test fun sameVersionIsNotAnUpdate() {
        latestBody = releaseJson().replace("v3.0.1", "v3.0.0")
        val release = (client().checkLatest() as CheckOutcome.Release).info
        assertTrue(!UpdatePolicy.shouldOffer(release.version, "3.0.0", "", "", 0, 0, manual = true))
    }

    @Test fun httpErrorsAreReportedClearly() {
        latestStatus = 403
        var o = client().checkLatest() as CheckOutcome.Failed
        assertEquals(FailureKind.FORBIDDEN, o.kind)
        assertTrue(o.message.contains("403"))

        latestHeaders = mapOf("X-RateLimit-Remaining" to "0")
        o = client().checkLatest() as CheckOutcome.Failed
        assertEquals(FailureKind.RATE_LIMIT, o.kind)

        latestStatus = 429
        latestHeaders = emptyMap()
        o = client().checkLatest() as CheckOutcome.Failed
        assertEquals(FailureKind.RATE_LIMIT, o.kind)

        latestStatus = 500
        o = client().checkLatest() as CheckOutcome.Failed
        assertEquals(FailureKind.HTTP, o.kind)
    }

    @Test fun noReleasesIsReported() {
        latestStatus = 404 // /releases отдаёт []
        val o = client().checkLatest()
        assertTrue(o.toString(), o is CheckOutcome.NoRelease)
    }

    @Test fun unreachableServerIsReportedQuickly() {
        val dead = client("http://127.0.0.1:1")
        val t0 = System.currentTimeMillis()
        val o = dead.checkLatest()
        assertTrue(o is CheckOutcome.Failed)
        assertEquals(FailureKind.UNREACHABLE, (o as CheckOutcome.Failed).kind)
        assertTrue(System.currentTimeMillis() - t0 < 30_000)
    }

    @Test fun nonHttpsDownloadRefusedInProductionMode() {
        val prod = GitHubReleaseClient({ OkHttpClient() }, apiBase = server.base, allowInsecureForTests = false)
        val part = File(tmp.root, "x.apk.part")
        var refused = false
        try {
            prod.download(server.base + "/download/YouTube-X-v3.0.1.apk", part, -1) { _, _ -> }
        } catch (e: GitHubReleaseClient.DownloadException) {
            refused = e.permanent
        }
        assertTrue(refused)
        assertTrue(!part.exists())
    }
}
