package com.samur005.youtubex.web

import com.samur005.youtubex.core.innertube.web.YouTubeHosts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostMatchingTest {
    @Test fun cookiesOnlyForYouTubeHttps() {
        assertTrue(YouTubeHosts.maySendLoginCookies("https://www.youtube.com/watch?v=x"))
        assertTrue(YouTubeHosts.maySendLoginCookies("https://m.youtube.com/"))
        assertTrue(YouTubeHosts.maySendLoginCookies("https://youtube.com/"))
    }

    @Test fun lookalikeHostsRejected() {
        assertFalse(YouTubeHosts.maySendLoginCookies("https://youtube.com.evil.example/"))
        assertFalse(YouTubeHosts.maySendLoginCookies("https://notyoutube.com/"))
        assertFalse(YouTubeHosts.maySendLoginCookies("https://evil-youtube.com/"))
        assertFalse(YouTubeHosts.maySendLoginCookies("https://evil.example/?u=youtube.com"))
    }

    @Test fun noCookiesOverHttpOrToOtherHosts() {
        assertFalse(YouTubeHosts.maySendLoginCookies("http://www.youtube.com/"))
        assertFalse(YouTubeHosts.maySendLoginCookies("https://youtubei.googleapis.com/youtubei/v1/player"))
        assertFalse(YouTubeHosts.maySendLoginCookies("https://rr1---sn.googlevideo.com/videoplayback"))
        assertFalse(YouTubeHosts.maySendLoginCookies(null))
        assertFalse(YouTubeHosts.maySendLoginCookies("not a url"))
    }

    @Test fun topLevelNavigation() {
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("https://m.youtube.com/watch?v=x"))
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("https://accounts.google.com/ServiceLogin"))
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("https://www.google.com/sorry/index"))
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("https://accounts.youtube.com/accounts/SetSID"))
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("https://www.youtube-nocookie.com/embed/x"))
        assertTrue(YouTubeHosts.isAllowedTopLevelNavigation("about:blank"))

        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("http://m.youtube.com/watch?v=x"))
        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("https://youtube.com.evil.example/"))
        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("https://google.com.evil.example/"))
        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("https://example.com/"))
        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("intent://x"))
        assertFalse(YouTubeHosts.isAllowedTopLevelNavigation("javascript:alert(1)"))
    }
}
