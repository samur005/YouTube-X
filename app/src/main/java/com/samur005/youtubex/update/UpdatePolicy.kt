package com.samur005.youtubex.update

/** Когда проверять и когда показывать найденное обновление. */
object UpdatePolicy {
    const val CHECK_INTERVAL_MS: Long = 24L * 60 * 60 * 1000
    /** После неудачной фоновой проверки повторяем раньше, чем через сутки, но не чаще раза в 3 часа. */
    const val RETRY_AFTER_FAILURE_MS: Long = 3L * 60 * 60 * 1000
    const val POSTPONE_MS: Long = 24L * 60 * 60 * 1000

    fun isCheckDue(lastCheckAt: Long, lastCheckFailed: Boolean, now: Long): Boolean {
        if (lastCheckAt <= 0L) return true
        if (now < lastCheckAt) return true // часы переведены назад
        val interval = if (lastCheckFailed) RETRY_AFTER_FAILURE_MS else CHECK_INTERVAL_MS
        return now - lastCheckAt >= interval
    }

    /** Показывать ли пользователю предложение обновиться до [remote]. */
    fun shouldOffer(
        remote: AppVersion,
        installedVersionName: String,
        skippedVersion: String,
        postponedVersion: String,
        postponedUntil: Long,
        now: Long,
        manual: Boolean
    ): Boolean {
        val installed = AppVersion.parse(installedVersionName) ?: return false
        if (remote <= installed) return false
        val skipped = AppVersion.parse(skippedVersion)
        // Ручная проверка показывает даже пропущенную версию.
        if (!manual && skipped != null && remote <= skipped) return false
        if (!manual) {
            val postponed = AppVersion.parse(postponedVersion)
            if (postponed != null && remote <= postponed && now < postponedUntil) return false
        }
        return true
    }
}
