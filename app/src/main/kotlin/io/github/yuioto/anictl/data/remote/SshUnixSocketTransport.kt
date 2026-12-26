package io.github.yuioto.anictl.data.remote

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.SshAuthMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.runInterruptible
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties

/**
 * Connects to the remote host over SSH (Ed25519 / RSA-SHA2 / password or private key)
 * and forwards HTTP requests to aniflow's local Unix Domain Socket using `curl --unix-socket`.
 *
 * Host keys use Trust-On-First-Use (TOFU) stored in `knownHostsFile` so host key changes are rejected.
 */
class SshUnixSocketTransport(
    private val config: ConnectionConfig,
    private val knownHostsFile: File,
) : AniflowTransport {
    private val mutex = Mutex()
    @Volatile private var session: Session? = null
    @Volatile private var closed = false

    override suspend fun execute(method: String, pathAndQuery: String, jsonBody: String?): HttpResult =
        mutex.withLock {
            runInterruptible(Dispatchers.IO) {
                val cached = session?.isConnected == true
                val activeSession = ensureConnectedLocked()
                try {
                    execCurlLocked(activeSession, method, pathAndQuery, jsonBody)
                } catch (first: Exception) {
                    // A timed-out POST/PATCH may already have been applied.
                    // Only replay a read when an existing SSH session dropped.
                    if (closed || !cached || method != "GET" || first is InterruptedException ||
                        (activeSession.isConnected && first !is com.jcraft.jsch.JSchException)
                    ) throw first
                    disconnectLocked()
                    execCurlLocked(ensureConnectedLocked(), method, pathAndQuery, jsonBody)
                }
            }
        }

    override fun close() {
        closed = true
        disconnectLocked()
    }

    private fun disconnectLocked() {
        runCatching { session?.disconnect() }
        session = null
    }

    private fun ensureConnectedLocked(): Session {
        check(!closed) { "SSH connection closed" }
        val current = session
        if (current != null && current.isConnected) return current

        val jsch = JSch()
        // Android's runtime does not expose JSch's Java 15+ EdDSA JCE classes from META-INF/versions/15,
        // so explicitly route Ed25519/Ed448 through JSch's BouncyCastle lightweight backend.
        JSch.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        JSch.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        JSch.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
        JSch.setConfig("ssh-ed448", "com.jcraft.jsch.bc.SignatureEd448")

        jsch.hostKeyRepository = TrustedHostKeys(knownHostsFile)

        when (config.sshAuthMode) {
            SshAuthMode.PRIVATE_KEY -> {
                val normalizedKey = config.sshPrivateKey
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .trim() + "\n"
                val keyBytes = normalizedKey.toByteArray(Charsets.UTF_8)
                val passBytes = if (config.sshPassphrase.isNotEmpty()) {
                    config.sshPassphrase.toByteArray(Charsets.UTF_8)
                } else {
                    null
                }
                jsch.addIdentity("anictl-key", keyBytes, null, passBytes)
            }
            SshAuthMode.PASSWORD -> Unit
        }

        val newSession = jsch.getSession(config.sshUser.trim(), config.sshHost.trim(), config.sshPort)
        if (config.sshAuthMode == SshAuthMode.PASSWORD) {
            newSession.setPassword(config.sshPassword.toByteArray(Charsets.UTF_8))
        }

        val props = Properties().apply {
            put("StrictHostKeyChecking", "yes")
            put("PreferredAuthentications", if (config.sshAuthMode == SshAuthMode.PRIVATE_KEY) "publickey" else "password,keyboard-interactive")
        }
        newSession.setConfig(props)
        newSession.serverAliveInterval = 30_000
        session = newSession
        try {
            check(!closed) { "SSH connection closed" }
            newSession.connect(15_000)
            check(!closed) { "SSH connection closed" }
            return newSession
        } catch (e: Exception) {
            newSession.disconnect()
            session = null
            throw e
        }
    }

    private fun execCurlLocked(
        activeSession: Session,
        method: String,
        pathAndQuery: String,
        jsonBody: String?,
    ): HttpResult {
        val normalizedPath = if (pathAndQuery.startsWith("/")) pathAndQuery else "/$pathAndQuery"
        val url = "http://unix$normalizedPath"
        val isLongRunning = normalizedPath in setOf("/api/feeds/refresh", "/api/plan/feed", "/api/guard/refresh")
        val curlMaxTimeSec = if (isLongRunning) 90 else 15
        val channelDeadlineMs = if (isLongRunning) 95_000L else 20_000L
        val cmd = buildString {
            append("curl -q -sS --max-time $curlMaxTimeSec --unix-socket ")
            append(shellQuote(config.remoteSocketPath.trim()))
            append(" -X ")
            append(shellQuote(method.uppercase()))
            if (jsonBody != null) {
                append(" -H ")
                append(shellQuote("Content-Type: application/json"))
                append(" --data-binary @-")
            }
            append(" -w ")
            append(shellQuote("\n%{http_code}"))
            append(" ")
            append(shellQuote(url))
        }

        val channel = activeSession.openChannel("exec") as ChannelExec
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        try {
            channel.setCommand(cmd)
            channel.setOutputStream(stdout)
            channel.setErrStream(stderr)
            val stdin = if (jsonBody != null) channel.outputStream else null
            channel.connect(15_000)

            if (stdin != null && jsonBody != null) {
                stdin.write(jsonBody.toByteArray(Charsets.UTF_8))
                stdin.flush()
                stdin.close()
            }

            val deadline = System.currentTimeMillis() + channelDeadlineMs
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
            if (!channel.isClosed) {
                throw IllegalStateException("SSH command timed out")
            }

            val exitCode = channel.exitStatus
            val errText = stderr.toString(Charsets.UTF_8.name()).trim()
            if (exitCode != 0) {
                throw IllegalStateException(
                    errText.ifBlank { "curl exited with status $exitCode (is curl installed and socket accessible?)" }
                )
            }

            val raw = stdout.toString(Charsets.UTF_8.name())
            val splitIdx = raw.lastIndexOf('\n')
            if (splitIdx < 0) {
                throw IllegalStateException("Unexpected API response format over SSH")
            }
            val body = raw.substring(0, splitIdx)
            val statusCode = raw.substring(splitIdx + 1).trim().toIntOrNull()
                ?: throw IllegalStateException("Invalid HTTP status returned over SSH")
            return HttpResult(code = statusCode, body = body)
        } finally {
            runCatching { channel.disconnect() }
        }
    }

    companion object {
        internal fun shellQuote(value: String): String =
            "'" + value.replace("'", "'\"'\"'") + "'"

        fun clearKnownHosts(file: File): Boolean = TrustedHostKeys.clear(file)
    }
}
