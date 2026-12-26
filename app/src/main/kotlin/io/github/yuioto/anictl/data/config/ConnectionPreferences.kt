package io.github.yuioto.anictl.data.config

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

private val Context.connectionDataStore by preferencesDataStore(name = "connection_settings")

interface ConnectionStore {
    val configFlow: Flow<ConnectionConfig>
    suspend fun save(config: ConnectionConfig)
    suspend fun saveAutoRefreshSeconds(seconds: Int)
}

class ConnectionPreferences(private val context: Context) : ConnectionStore {
    private object Keys {
        val mode = stringPreferencesKey("mode")
        val sshHost = stringPreferencesKey("ssh_host")
        val sshPort = intPreferencesKey("ssh_port")
        val sshUser = stringPreferencesKey("ssh_user")
        val sshAuthMode = stringPreferencesKey("ssh_auth_mode")
        val sshPasswordEnc = stringPreferencesKey("ssh_password_enc")
        val sshPrivateKeyEnc = stringPreferencesKey("ssh_private_key_enc")
        val sshPassphraseEnc = stringPreferencesKey("ssh_passphrase_enc")
        val remoteSocketPath = stringPreferencesKey("remote_socket_path")
        val baseUrl = stringPreferencesKey("base_url")
        val bearerTokenEnc = stringPreferencesKey("bearer_token_enc")
        val autoRefreshSeconds = intPreferencesKey("auto_refresh_seconds")
    }

    override val configFlow: Flow<ConnectionConfig> = context.connectionDataStore.data.map { prefs ->
        ConnectionConfig(
            mode = prefs[Keys.mode]?.let { name ->
                ConnectionMode.entries.firstOrNull { it.name == name }
            } ?: ConnectionMode.SSH_UNIX_SOCKET,
            sshHost = prefs[Keys.sshHost].orEmpty(),
            sshPort = prefs[Keys.sshPort] ?: 22,
            sshUser = prefs[Keys.sshUser].orEmpty(),
            sshAuthMode = prefs[Keys.sshAuthMode]?.let { name ->
                SshAuthMode.entries.firstOrNull { it.name == name }
            } ?: SshAuthMode.PRIVATE_KEY,
            sshPassword = SecretCipher.decrypt(prefs[Keys.sshPasswordEnc].orEmpty()),
            sshPrivateKey = SecretCipher.decrypt(prefs[Keys.sshPrivateKeyEnc].orEmpty()),
            sshPassphrase = SecretCipher.decrypt(prefs[Keys.sshPassphraseEnc].orEmpty()),
            remoteSocketPath = prefs[Keys.remoteSocketPath].orEmpty().ifBlank { ConnectionConfig.DEFAULT_SOCKET },
            baseUrl = prefs[Keys.baseUrl].orEmpty(),
            bearerToken = SecretCipher.decrypt(prefs[Keys.bearerTokenEnc].orEmpty()),
            autoRefreshSeconds = (prefs[Keys.autoRefreshSeconds] ?: 10).coerceIn(0, 300),
        )
    }.flowOn(Dispatchers.IO)

    override suspend fun save(config: ConnectionConfig) {
        context.connectionDataStore.edit { prefs ->
            prefs[Keys.mode] = config.mode.name
            prefs[Keys.sshHost] = config.sshHost.trim()
            prefs[Keys.sshPort] = config.sshPort.coerceIn(1, 65535)
            prefs[Keys.sshUser] = config.sshUser.trim()
            prefs[Keys.sshAuthMode] = config.sshAuthMode.name
            prefs[Keys.sshPasswordEnc] = SecretCipher.encrypt(config.sshPassword)
            prefs[Keys.sshPrivateKeyEnc] = SecretCipher.encrypt(config.sshPrivateKey)
            prefs[Keys.sshPassphraseEnc] = SecretCipher.encrypt(config.sshPassphrase)
            prefs[Keys.remoteSocketPath] = config.remoteSocketPath.trim()
            prefs[Keys.baseUrl] = config.baseUrl.trim().trimEnd('/')
            prefs[Keys.bearerTokenEnc] = SecretCipher.encrypt(config.bearerToken.trim())
            prefs[Keys.autoRefreshSeconds] = config.autoRefreshSeconds.coerceIn(0, 300)
        }
    }

    override suspend fun saveAutoRefreshSeconds(seconds: Int) {
        context.connectionDataStore.edit { prefs ->
            prefs[Keys.autoRefreshSeconds] = seconds.coerceIn(0, 300)
        }
    }
}
