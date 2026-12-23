package com.samur005.youtubex.web

import com.samur005.youtubex.core.innertube.web.FallbackAction
import com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy
import com.samur005.youtubex.core.innertube.web.VideoFailureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import java.io.IOException

class FallbackPolicyTest {
    private val botMessage = "YouTube probably temporarily blocked anonymous watch access with this IP , got error LOGIN_REQUIRED: \"Sign in to confirm that you're not a bot\""

    @Test fun classifiesSignInConfirmNotBot() {
        assertEquals(VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT, PlaybackFallbackPolicy.classify(SignInConfirmNotBotException(botMessage)))
    }

    @Test fun classifiesWrappedException() {
        val wrapped = RuntimeException("wrapper", IOException(SignInConfirmNotBotException(botMessage)))
        assertEquals(VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT, PlaybackFallbackPolicy.classify(wrapped))
    }

    @Test fun classifiesByLoginRequiredBotMessage() {
        assertEquals(VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT, PlaybackFallbackPolicy.classify(IOException(botMessage)))
    }

    @Test fun otherErrorsStayOther() {
        assertEquals(VideoFailureKind.OTHER, PlaybackFallbackPolicy.classify(IOException("timeout")))
        assertEquals(VideoFailureKind.OTHER, PlaybackFallbackPolicy.classify(IOException("LOGIN_REQUIRED: This video is private")))
        assertEquals(VideoFailureKind.OTHER, PlaybackFallbackPolicy.classify(null))
    }

    @Test fun signedInGoesToWebPlayer() {
        assertEquals(FallbackAction.OPEN_WEB_PLAYER, PlaybackFallbackPolicy.decide(VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT, signedIn = true))
    }

    @Test fun signedOutIsAskedToSignIn() {
        assertEquals(FallbackAction.ASK_SIGN_IN, PlaybackFallbackPolicy.decide(VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT, signedIn = false))
    }

    @Test fun otherErrorsShowError() {
        assertEquals(FallbackAction.SHOW_ERROR, PlaybackFallbackPolicy.decide(VideoFailureKind.OTHER, signedIn = true))
        assertEquals(FallbackAction.SHOW_ERROR, PlaybackFallbackPolicy.decide(VideoFailureKind.OTHER, signedIn = false))
    }

    @Test fun rememberedConditionSkipsNativeOnlyForSignedInAndForAWhile() {
        val t0 = 1_000_000L
        assertTrue(PlaybackFallbackPolicy.skipNativeExtraction(true, t0, t0 + 60_000, forceNative = false))
        assertFalse(PlaybackFallbackPolicy.skipNativeExtraction(false, t0, t0 + 60_000, forceNative = false))
        assertFalse(PlaybackFallbackPolicy.skipNativeExtraction(true, t0, t0 + PlaybackFallbackPolicy.REMEMBER_MS, forceNative = false))
        assertFalse(PlaybackFallbackPolicy.skipNativeExtraction(true, 0L, t0, forceNative = false))
        // «Попробовать обычный плеер»
        assertFalse(PlaybackFallbackPolicy.skipNativeExtraction(true, t0, t0 + 60_000, forceNative = true))
    }

    @Test fun retrySameVideoAfterSignIn() {
        assertTrue(PlaybackFallbackPolicy.shouldRetryAfterSignIn("dQw4w9WgXcQ", signedInNow = true))
        assertFalse(PlaybackFallbackPolicy.shouldRetryAfterSignIn("dQw4w9WgXcQ", signedInNow = false))
        assertFalse(PlaybackFallbackPolicy.shouldRetryAfterSignIn(null, signedInNow = true))
        assertFalse(PlaybackFallbackPolicy.shouldRetryAfterSignIn("", signedInNow = true))
    }
}
