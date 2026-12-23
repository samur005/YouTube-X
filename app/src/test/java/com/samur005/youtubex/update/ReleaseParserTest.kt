package com.samur005.youtubex.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseParserTest {
    private fun release(
        tag: String = "v3.0.1",
        draft: Boolean = false,
        pre: Boolean = false,
        assets: String = """[{"name":"YouTube-X-v3.0.1.apk","state":"uploaded","size":123,"digest":"sha256:ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef0123456789","browser_download_url":"https://github.com/samur005/YouTube-X/releases/download/v3.0.1/YouTube-X-v3.0.1.apk"}]"""
    ) = """{"tag_name":"$tag","name":"YouTube X $tag","draft":$draft,"prerelease":$pre,"body":"Заметки","assets":$assets}"""

    @Test fun parsesNormalFutureRelease() {
        val r = ReleaseParser.parseLatest(release())
        assertTrue(r.toString(), r is ReleaseParseResult.Ok)
        val info = (r as ReleaseParseResult.Ok).release
        assertEquals("v3.0.1", info.tagName)
        assertEquals(AppVersion.parse("3.0.1"), info.version)
        assertEquals("YouTube-X-v3.0.1.apk", info.assetName)
        assertEquals("abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", info.sha256)
        assertEquals(123L, info.assetSize)
        assertEquals("Заметки", info.notes)
        assertTrue(AppVersion.isNewer(info.version.toString(), "3.0.0"))
    }

    @Test fun realPublishedV300ResponseIsParsed() {
        val body = javaClass.classLoader!!.getResource("latest_v3.0.0.json")!!.readText()
        val r = ReleaseParser.parseLatest(body) as ReleaseParseResult.Ok
        assertEquals("YouTube-X-v3.0.0.apk", r.release.assetName)
        assertEquals("cfc26bbf30ff10589a3211c1cca3ae642f1bce9bf11bfabaa6a655f1ef47f71d", r.release.sha256)
        // Для установленной 3.0.1 это не обновление
        assertTrue(!AppVersion.isNewer(r.release.version.toString(), "3.0.1"))
        assertTrue(!AppVersion.isNewer(r.release.version.toString(), "3.0.0"))
    }

    @Test fun draftAndPrereleaseIgnored() {
        assertTrue(ReleaseParser.parseLatest(release(draft = true)) is ReleaseParseResult.NoRelease)
        assertTrue(ReleaseParser.parseLatest(release(pre = true)) is ReleaseParseResult.NoRelease)
    }

    @Test fun listSkipsDraftsPrereleasesAndReleasesWithoutApk() {
        val list = "[" + release(tag = "v3.2.0", draft = true) + "," + release(tag = "v3.1.0", pre = true) + "," +
            release(tag = "v3.0.5", assets = """[{"name":"notes.txt","browser_download_url":"https://x/notes.txt"}]""") + "," +
            release(tag = "v3.0.2") + "]"
        val r = ReleaseParser.parseList(list) as ReleaseParseResult.Ok
        assertEquals("v3.0.2", r.release.tagName)
        assertTrue(ReleaseParser.parseList("[]") is ReleaseParseResult.NoRelease)
    }

    @Test fun missingApkAsset() {
        val r = ReleaseParser.parseLatest(release(assets = """[{"name":"source.zip","browser_download_url":"https://x/s.zip"}]"""))
        assertTrue(r is ReleaseParseResult.NoRelease)
    }

    @Test fun missingDigestIsAllowed() {
        val r = ReleaseParser.parseLatest(
            release(assets = """[{"name":"YouTube-X-v3.0.1.apk","size":5,"browser_download_url":"https://github.com/a.apk"}]""")
        ) as ReleaseParseResult.Ok
        assertNull(r.release.sha256)
    }

    @Test fun invalidJson() {
        assertTrue(ReleaseParser.parseLatest("<html>blocked</html>") is ReleaseParseResult.Invalid)
        assertTrue(ReleaseParser.parseLatest("""{"message":"Not Found"}""") is ReleaseParseResult.Invalid)
    }

    @Test fun tagWithoutVAndTwoComponents() {
        val r = ReleaseParser.parseLatest(release(tag = "3.1", assets = """[{"name":"YouTube-X-v3.1.apk","browser_download_url":"https://github.com/a.apk"}]""")) as ReleaseParseResult.Ok
        assertTrue(AppVersion.isNewer(r.release.version.toString(), "3.0.1"))
    }
}
