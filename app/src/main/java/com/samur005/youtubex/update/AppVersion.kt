package com.samur005.youtubex.update

/**
 * Версия вида [v]X.Y[.Z[.W]][-суффикс]. Сравнение строго числовое по компонентам,
 * поэтому 3.0.10 > 3.0.9, а 3.1 > 3.0.99.
 */
data class AppVersion(val parts: List<Int>) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int {
        val n = maxOf(parts.size, other.parts.size)
        for (i in 0 until n) {
            val a = parts.getOrElse(i) { 0 }
            val b = other.parts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    override fun toString(): String = parts.joinToString(".")

    companion object {
        private val REGEX = Regex("^\\s*[vV]?(\\d+(?:\\.\\d+)*)(?:[-+][0-9A-Za-z.-]+)?\\s*$")

        fun parse(raw: String?): AppVersion? {
            if (raw == null) return null
            val m = REGEX.matchEntire(raw) ?: return null
            val parts = m.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
            return AppVersion(parts)
        }

        /** true, если [remote] строго новее [installed]. Нераспознанные версии не считаются новее. */
        fun isNewer(remote: String?, installed: String?): Boolean {
            val r = parse(remote) ?: return false
            val i = parse(installed) ?: return false
            return r > i
        }
    }
}
