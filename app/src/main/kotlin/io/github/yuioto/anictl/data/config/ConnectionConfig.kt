package io.github.yuioto.anictl.data.config

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class ConnectionMode {
    SSH_UNIX_SOCKET,
    DIRECT_HTTP,
}

enum class SshAuthMode {
    PASSWORD,
    PRIVATE_KEY,
}

data class ConnectionConfig(
    val mode: ConnectionMode = ConnectionMode.SSH_UNIX_SOCKET,
    // SSH Unix socket settings
    val sshHost: String = "",
    val sshPort: Int = 22,
    val sshUser: String = "",
    val sshAuthMode: SshAuthMode = SshAuthMode.PRIVATE_KEY,
    val sshPassword: String = "",
    val sshPrivateKey: String = "",
    val sshPassphrase: String = "",
    val remoteSocketPath: String = DEFAULT_SOCKET,
    // Direct HTTP/HTTPS settings
    val baseUrl: String = "",
    val bearerToken: String = "",
    // Polling
    val autoRefreshSeconds: Int = 10,
) {
    companion object {
        const val DEFAULT_SOCKET = "/run/user/1000/aniflow.sock"
    }

    val validUrl: Boolean
        get() {
            val raw = baseUrl.trim()
            if (!raw.startsWith("http://", true) && !raw.startsWith("https://", true)) return false
            if (raw.substringAfter("://").startsWith('/') || raw.any { it.isWhitespace() || it == '\\' || it.isISOControl() }) return false
            val url = raw.toHttpUrlOrNull() ?: return false
            return url.username.isEmpty() && url.password.isEmpty() &&
                url.query == null && url.fragment == null
        }

    val isConfigured: Boolean
        get() = when (mode) {
            ConnectionMode.SSH_UNIX_SOCKET ->
                sshHost.isNotBlank() && sshHost.trim().none { it.isWhitespace() || it in ",/@*?!|#" } &&
                    sshPort in 1..65535 && sshUser.isNotBlank() && remoteSocketPath.trim().startsWith("/") &&
                    when (sshAuthMode) {
                        SshAuthMode.PASSWORD -> sshPassword.isNotEmpty()
                        SshAuthMode.PRIVATE_KEY -> sshPrivateKey.isNotBlank()
                    }
            ConnectionMode.DIRECT_HTTP -> validUrl
        }

    val endpointSummary: String
        get() = when (mode) {
            ConnectionMode.SSH_UNIX_SOCKET ->
                if (sshHost.isBlank()) "SSH (unconfigured)" else {
                    val host = if (':' in sshHost && !sshHost.startsWith('[')) "[$sshHost]" else sshHost
                    "ssh://$sshUser@$host:$sshPort"
                }
            ConnectionMode.DIRECT_HTTP ->
                if (validUrl) baseUrl else "HTTP (unconfigured)"
        }

    fun sameTransport(other: ConnectionConfig): Boolean =
        copy(autoRefreshSeconds = 0) == other.copy(autoRefreshSeconds = 0)
}
