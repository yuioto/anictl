package io.github.yuioto.anictl.data.remote

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import java.io.File
import java.io.IOException

/**
 * JSch uses yes/ask/no for StrictHostKeyChecking. Keep it at "yes" and
 * implement first contact here. Test connections and polling share the file.
 */
internal class TrustedHostKeys(
    private val file: File,
    private val initial: HostKeyRepository = load(file),
) : HostKeyRepository by initial {
    override fun check(host: String, key: ByteArray): Int = synchronized(lock) {
        // Re-read under the same lock that serializes saving and resetting keys.
        val known = load(file)
        require(host.isNotBlank() && host.none { it.isWhitespace() || it in ",*?!|#@" })
        val offered = HostKey(host, key)
        // KnownHosts.check("[host]:port", ...) falls back to the default
        // port. Each endpoint in the app's private file has its own pin.
        val pins = known.hostKey.filter { it.host.equals(host, ignoreCase = true) }
        if (pins.isNotEmpty()) {
            return@synchronized if (pins.any { it.key == offered.key && it.marker != "@revoked" }) {
                HostKeyRepository.OK
            } else {
                HostKeyRepository.CHANGED
            }
        }
        known.add(offered, null)
        // KnownHosts.add can swallow I/O errors. Never start authentication
        // if this first key did not actually reach the trust store.
        if (load(file).hostKey.none { it.host.equals(host, ignoreCase = true) && it.key == offered.key }) {
            throw IOException("Cannot save SSH host key")
        }
        HostKeyRepository.OK
    }

    companion object {
        private val lock = Any()

        private fun load(file: File): HostKeyRepository = synchronized(lock) {
            file.parentFile?.mkdirs()
            if (!file.exists()) file.createNewFile()
            require(file.isFile && file.canRead()) { "Cannot read SSH host keys" }
            JSch().apply { setKnownHosts(file.absolutePath) }.hostKeyRepository
        }

        fun clear(file: File): Boolean = synchronized(lock) { !file.exists() || file.delete() }
    }
}
