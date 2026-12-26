package io.github.yuioto.anictl.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.asString
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.config.SshAuthMode
import io.github.yuioto.anictl.data.config.SshDeviceKey
import io.github.yuioto.anictl.ui.TestConnectionResult
import io.github.yuioto.anictl.util.AppLanguage
import io.github.yuioto.anictl.util.LocaleHelper
import io.github.yuioto.anictl.util.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    savedConfig: ConnectionConfig,
    testResult: TestConnectionResult,
    onTest: (ConnectionConfig) -> Unit,
    onSave: (ConnectionConfig) -> Unit,
    onUpdateAutoRefresh: (Int) -> Unit,
    onClearKnownHosts: () -> Unit,
    onResetTest: () -> Unit,
) {
    val context = LocalContext.current
    val currentLanguage by LocaleHelper.languageFlow.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(savedConfig.mode) }
    var sshHost by remember { mutableStateOf(savedConfig.sshHost) }
    var sshPort by remember { mutableStateOf(savedConfig.sshPort.toString()) }
    var sshUser by remember { mutableStateOf(savedConfig.sshUser) }
    var sshAuthMode by remember { mutableStateOf(savedConfig.sshAuthMode) }
    var sshPassword by remember { mutableStateOf(savedConfig.sshPassword) }
    var sshPrivateKey by remember { mutableStateOf(savedConfig.sshPrivateKey) }
    var sshPassphrase by remember { mutableStateOf(savedConfig.sshPassphrase) }
    var remoteSocketPath by remember { mutableStateOf(savedConfig.remoteSocketPath) }
    var baseUrl by remember { mutableStateOf(savedConfig.baseUrl) }
    var bearerToken by remember { mutableStateOf(savedConfig.bearerToken) }
    var autoRefresh by remember { mutableStateOf(savedConfig.autoRefreshSeconds.toString()) }
    var revealKey by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    // Unsaved credentials are local to this screen. Their test results must be too.
    DisposableEffect(Unit) { onDispose { onResetTest() } }
    val validPort = sshPort.toIntOrNull() in 1..65535
    val validInterval = autoRefresh.toIntOrNull() in 0..300

    val connectionIdentity = remember(savedConfig) { savedConfig.copy(autoRefreshSeconds = 0) }
    LaunchedEffect(connectionIdentity) {
        mode = savedConfig.mode
        sshHost = savedConfig.sshHost
        sshPort = savedConfig.sshPort.toString()
        sshUser = savedConfig.sshUser
        sshAuthMode = savedConfig.sshAuthMode
        sshPassword = savedConfig.sshPassword
        sshPrivateKey = savedConfig.sshPrivateKey
        sshPassphrase = savedConfig.sshPassphrase
        remoteSocketPath = savedConfig.remoteSocketPath
        baseUrl = savedConfig.baseUrl
        bearerToken = savedConfig.bearerToken
    }

    LaunchedEffect(savedConfig.autoRefreshSeconds) {
        if (autoRefresh.toIntOrNull() != savedConfig.autoRefreshSeconds) {
            autoRefresh = savedConfig.autoRefreshSeconds.toString()
        }
    }

    fun buildDraft(): ConnectionConfig = ConnectionConfig(
        mode = mode,
        sshHost = sshHost,
        sshPort = sshPort.toIntOrNull()?.takeIf { it in 1..65535 } ?: savedConfig.sshPort,
        sshUser = sshUser,
        sshAuthMode = sshAuthMode,
        sshPassword = sshPassword,
        sshPrivateKey = sshPrivateKey,
        sshPassphrase = sshPassphrase,
        remoteSocketPath = remoteSocketPath,
        baseUrl = baseUrl,
        bearerToken = bearerToken,
        autoRefreshSeconds = autoRefresh.toIntOrNull() ?: savedConfig.autoRefreshSeconds,
    )

    val draft = buildDraft()
    val canSubmit = draft.isConfigured && validInterval && (mode != ConnectionMode.SSH_UNIX_SOCKET || validPort)

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_reset_host_keys)) },
            text = { Text(stringResource(R.string.settings_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; onClearKnownHosts() }) {
                    Text(stringResource(R.string.action_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.settings_encryption_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Language selector
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_language_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppLanguage.entries.forEachIndexed { index, lang ->
                            val labelRes = when (lang) {
                                AppLanguage.SYSTEM -> R.string.language_system
                                AppLanguage.ENGLISH -> R.string.language_en
                                AppLanguage.SIMPLIFIED_CHINESE -> R.string.language_zh_cn
                            }
                            SegmentedButton(
                                selected = currentLanguage == lang,
                                onClick = { LocaleHelper.setLanguage(context, lang) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AppLanguage.entries.size,
                                ),
                            ) {
                                Text(stringResource(labelRes), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == ConnectionMode.SSH_UNIX_SOCKET,
                    onClick = {
                        mode = ConnectionMode.SSH_UNIX_SOCKET
                        onResetTest()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(stringResource(R.string.settings_mode_ssh))
                }
                SegmentedButton(
                    selected = mode == ConnectionMode.DIRECT_HTTP,
                    onClick = {
                        mode = ConnectionMode.DIRECT_HTTP
                        revealKey = false
                        onResetTest()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(stringResource(R.string.settings_mode_http))
                }
            }
        }

        item(key = "connection_mode_card") {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn() + slideInVertically { it / 16 }) togetherWith
                        (fadeOut() + slideOutVertically { -it / 16 }) using
                        SizeTransform(clip = false)
                },
                label = "connection_mode_form",
            ) { activeMode ->
                if (activeMode == ConnectionMode.SSH_UNIX_SOCKET) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_ssh_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = sshHost,
                                    onValueChange = { sshHost = it; onResetTest() },
                                    label = { Text(stringResource(R.string.settings_ssh_host)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = sshPort,
                                    onValueChange = { sshPort = it.filter(Char::isDigit); onResetTest() },
                                    label = { Text(stringResource(R.string.settings_ssh_port)) },
                                    isError = !validPort,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(96.dp),
                                )
                            }
                            if (!validPort) ErrorNotice(stringResource(R.string.settings_port_invalid))
                            OutlinedTextField(
                                value = sshUser,
                                onValueChange = { sshUser = it; onResetTest() },
                                label = { Text(stringResource(R.string.settings_ssh_user)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = remoteSocketPath,
                                onValueChange = { remoteSocketPath = it; onResetTest() },
                                label = { Text(stringResource(R.string.settings_ssh_socket_path)) },
                                placeholder = { Text(ConnectionConfig.DEFAULT_SOCKET) },
                                supportingText = { Text(stringResource(R.string.settings_socket_help)) },
                                isError = !remoteSocketPath.trim().startsWith("/"),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            )

                            Text(
                                text = stringResource(R.string.settings_auth_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = sshAuthMode == SshAuthMode.PRIVATE_KEY,
                                    onClick = { sshAuthMode = SshAuthMode.PRIVATE_KEY; onResetTest() },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                ) {
                                    Text(stringResource(R.string.settings_auth_private_key))
                                }
                                SegmentedButton(
                                    selected = sshAuthMode == SshAuthMode.PASSWORD,
                                    onClick = { revealKey = false; sshAuthMode = SshAuthMode.PASSWORD; onResetTest() },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                ) {
                                    Text(stringResource(R.string.settings_auth_password))
                                }
                            }

                            AnimatedContent(
                                targetState = sshAuthMode,
                                transitionSpec = {
                                    fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
                                },
                                label = "ssh_auth_mode_fields",
                            ) { activeAuth ->
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (activeAuth == SshAuthMode.PRIVATE_KEY) {
                                        SshKeyActions(sshPrivateKey, sshPassphrase) { generated ->
                                            if (sshPrivateKey.isBlank() && sshPassphrase.isEmpty() &&
                                                sshAuthMode == SshAuthMode.PRIVATE_KEY && mode == ConnectionMode.SSH_UNIX_SOCKET
                                            ) {
                                                revealKey = false
                                                sshPrivateKey = generated
                                                onResetTest()
                                            }
                                        }
                                        OutlinedTextField(
                                            value = sshPrivateKey,
                                            onValueChange = { sshPrivateKey = it; onResetTest() },
                                            label = { Text(stringResource(R.string.settings_private_key_label)) },
                                            placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                                            visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            trailingIcon = {
                                                IconButton(onClick = { revealKey = !revealKey }) {
                                                    Icon(
                                                        if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        stringResource(if (revealKey) R.string.settings_hide_key else R.string.settings_show_key),
                                                    )
                                                }
                                            },
                                            minLines = 4,
                                            maxLines = 8,
                                            modifier = Modifier.fillMaxWidth(),
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        )
                                        OutlinedTextField(
                                            value = sshPassphrase,
                                            onValueChange = { sshPassphrase = it; onResetTest() },
                                            label = { Text(stringResource(R.string.settings_passphrase_label)) },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    } else {
                                        OutlinedTextField(
                                            value = sshPassword,
                                            onValueChange = { sshPassword = it; onResetTest() },
                                            label = { Text(stringResource(R.string.settings_password_label)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { confirmReset = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_reset_host_keys))
                            }
                        }
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_http_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it; onResetTest() },
                                label = { Text(stringResource(R.string.settings_base_url)) },
                                placeholder = { Text("https://aniflow.example.com") },
                                isError = baseUrl.isNotBlank() && !draft.validUrl,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (baseUrl.isNotBlank() && !draft.validUrl) {
                                ErrorNotice(stringResource(R.string.settings_url_invalid))
                            }
                            OutlinedTextField(
                                value = bearerToken,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                onValueChange = { bearerToken = it; onResetTest() },
                                label = { Text(stringResource(R.string.settings_bearer_token)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = stringResource(R.string.settings_http_security_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= 37) {
            item(key = "local_permission") {
                val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
                var granted by remember {
                    mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
                }
                var needsSettings by rememberSaveable { mutableStateOf(false) }
                LifecycleResumeEffect(context) {
                    val allowed = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                    if (granted != allowed) onResetTest()
                    granted = allowed
                    if (allowed) needsSettings = false
                    onPauseOrDispose { }
                }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    granted = it
                    needsSettings = !it && context.findActivity()?.shouldShowRequestPermissionRationale(permission) == false
                    onResetTest()
                }
                if (!granted) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(if (needsSettings) R.string.local_access_settings_hint else R.string.local_access_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = {
                            if (needsSettings) {
                                val uri = Uri.fromParts("package", context.packageName, null)
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                            } else {
                                launcher.launch(permission)
                            }
                        }) {
                            Text(stringResource(if (needsSettings) R.string.local_access_settings else R.string.local_access_grant))
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = autoRefresh,
                onValueChange = { input ->
                    autoRefresh = input.filter(Char::isDigit)
                    autoRefresh.toIntOrNull()?.takeIf { it in 0..300 }?.let(onUpdateAutoRefresh)
                },
                isError = !validInterval,
                label = { Text(stringResource(R.string.settings_auto_refresh)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!validInterval) ErrorNotice(stringResource(R.string.settings_interval_invalid))
        }

        item(key = "test_result") {
            AnimatedContent(
                targetState = testResult,
                transitionSpec = {
                    fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
                },
                label = "test_result_card",
            ) { result ->
                when (result) {
                    TestConnectionResult.Idle -> Unit
                    TestConnectionResult.Testing -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                                Text(stringResource(R.string.settings_testing))
                            }
                        }
                    }
                    is TestConnectionResult.Success -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(result.message.asString(), color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    is TestConnectionResult.Failure -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Text(result.message.asString(), color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = { onTest(draft) },
                    enabled = canSubmit && testResult !is TestConnectionResult.Testing,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_test))
                }
                Button(
                    onClick = { onSave(draft); revealKey = false },
                    enabled = canSubmit,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
private fun SshKeyActions(privateKey: String, passphrase: String, onGenerated: (String) -> Unit) {
    if (passphrase.isNotEmpty()) return
    val context = LocalContext.current
    if (privateKey.isBlank()) {
        val scope = rememberCoroutineScope()
        var generating by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        FilledTonalButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = !generating,
            onClick = {
                generating = true
                failed = false
                scope.launch {
                    val key = withContext(Dispatchers.Default) {
                        runCatching { SshDeviceKey.generate() }.getOrNull()
                    }
                    generating = false
                    if (key == null) failed = true else onGenerated(key)
                }
            },
        ) {
            Text(stringResource(R.string.settings_generate_key))
        }
        if (failed) ErrorNotice(stringResource(R.string.settings_key_failed))
        return
    }

    var publicKey by remember(privateKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(privateKey) {
        publicKey = withContext(Dispatchers.Default) { SshDeviceKey.publicKey(privateKey) }
    }
    publicKey?.let { key ->
        FilledTonalButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText("Anictl SSH public key", key))
                if (Build.VERSION.SDK_INT < 33) {
                    Toast.makeText(context, R.string.settings_public_key_copied, Toast.LENGTH_SHORT).show()
                }
            },
        ) {
            Text(stringResource(R.string.settings_copy_public_key))
        }
        Text(
            stringResource(R.string.settings_key_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
