package com.samur005.youtubex.core.innertube.network

enum class ProxyMode {
    NONE,
    HTTP,
    SOCKS5
}

data class ProxyConfig(
    val mode: ProxyMode = ProxyMode.NONE,
    val host: String = "",
    val port: Int = 1080
) {
    val isEnabled: Boolean
        get() = mode != ProxyMode.NONE && host.isNotBlank() && port in 1..65535
}
