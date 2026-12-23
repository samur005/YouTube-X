package com.samur005.youtubex.web

import com.samur005.youtubex.core.innertube.web.OpenSource
import com.samur005.youtubex.core.innertube.web.PlayerMode
import com.samur005.youtubex.core.innertube.web.ShortsRouting
import com.samur005.youtubex.core.innertube.web.ViewerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsRoutingTest {
    private val r = ShortsRouting

    @Test fun parsesShortsAndWatchLinks() {
        val s = r.parseLink("https://m.youtube.com/shorts/0SV9XFtqNAo?feature=share")!!
        assertEquals("0SV9XFtqNAo", s.videoId)
        assertTrue(s.isShortsUrl)
        val w = r.parseLink("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=3")!!
        assertEquals("dQw4w9WgXcQ", w.videoId)
        assertFalse(w.isShortsUrl)
        assertEquals("dQw4w9WgXcQ", r.parseLink("https://youtu.be/dQw4w9WgXcQ")!!.videoId)
        assertEquals(null, r.parseLink("https://m.youtube.com/feed/history"))
        assertEquals(null, r.parseLink(null))
    }

    @Test fun shortsTabAlwaysShort() {
        assertTrue(r.isShort(OpenSource.SHORTS_TAB, itemIsShort = false))
    }

    @Test fun itemFlagAndShortsUrlAreReliable() {
        assertTrue(r.isShort(OpenSource.HOME, itemIsShort = true))
        assertTrue(r.isShort(OpenSource.SHARED_LINK, itemIsShort = false, linkIsShortsUrl = true))
        assertTrue(r.isShort(OpenSource.HISTORY, itemIsShort = false, detailsShortForm = true))
    }

    @Test fun regularVideosFromEveryEntryPointStayOnWatchPage() {
        for (src in listOf(OpenSource.HOME, OpenSource.FEED, OpenSource.SUBSCRIPTIONS, OpenSource.SEARCH,
            OpenSource.HISTORY, OpenSource.RELATED, OpenSource.SHARED_LINK, OpenSource.OTHER)) {
            assertFalse(src.name, r.isShort(src, itemIsShort = false))
            assertEquals(ViewerKind.WATCH_PAGE, r.viewerFor(r.isShort(src, itemIsShort = false)))
        }
    }

    @Test fun detailsNotShortFormDoesNotMakeShort() {
        assertFalse(r.isShort(OpenSource.SEARCH, itemIsShort = false, detailsShortForm = false))
    }

    @Test fun flaggedShortsFromFeedsGoToViewer() {
        for (src in listOf(OpenSource.HOME, OpenSource.FEED, OpenSource.SUBSCRIPTIONS, OpenSource.SEARCH, OpenSource.RELATED)) {
            assertEquals(src.name, ViewerKind.SHORTS_VIEWER, r.viewerFor(r.isShort(src, itemIsShort = true)))
        }
    }

    @Test fun playerModeFollowsRememberedBotCheck() {
        assertEquals(PlayerMode.WEB, r.playerMode(nativeBotCheckActive = true))
        assertEquals(PlayerMode.NATIVE, r.playerMode(nativeBotCheckActive = false))
    }

    @Test fun queueStartsWithTappedShortWithoutDuplicates() {
        val a = "aaaaaaaaaaa"; val b = "bbbbbbbbbbb"; val c = "ccccccccccc"; val d = "ddddddddddd"; val x = "xxxxxxxxxxx"
        val q = r.buildShortsQueue(c, listOf(a, b, c, c, d, "bad"))
        assertEquals(listOf(c, d, a, b), q)
        assertEquals(listOf(x, a, b), r.buildShortsQueue(x, listOf(a, b)))
        assertEquals(listOf(a), r.buildShortsQueue(a, emptyList()))
    }

    @Test fun loadsMoreNearEnd() {
        assertFalse(r.shouldLoadMore(0, 10))
        assertTrue(r.shouldLoadMore(6, 10))
        assertTrue(r.shouldLoadMore(9, 10))
        assertFalse(r.shouldLoadMore(0, 0))
    }

    @Test fun backLeavesViewerImmediately() {
        assertTrue(r.backLeavesViewer())
    }
}
