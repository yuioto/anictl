package io.github.yuioto.anictl

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.SecretCipher
import io.github.yuioto.anictl.data.config.SshDeviceKey
import io.github.yuioto.anictl.ui.TestConnectionResult
import io.github.yuioto.anictl.ui.screens.SettingsScreen
import io.github.yuioto.anictl.ui.theme.AnictlTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class SshSetupTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun generatesOneIdentityAndKeepsItsPublicKeyAfterEncryption() {
        val config = ConnectionConfig(sshHost = "example.invalid", sshUser = "guest")
        var saved: ConnectionConfig? = null
        compose.setContent {
            AnictlTheme {
                SettingsScreen(
                    savedConfig = config,
                    testResult = TestConnectionResult.Idle,
                    onTest = {},
                    onSave = { saved = it },
                    onUpdateAutoRefresh = {},
                    onClearKnownHosts = {},
                    onResetTest = {},
                )
            }
        }
        val generate = context.getString(R.string.settings_generate_key)
        val copy = context.getString(R.string.settings_copy_public_key)
        val save = context.getString(R.string.action_save)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(generate))
        compose.onNodeWithText(generate).performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(copy).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(copy).assertIsEnabled()
        compose.onNodeWithText(generate).assertDoesNotExist()
        list.performScrollToNode(hasText(save))
        compose.onNodeWithText(save).performScrollTo().assertIsEnabled().performClick()
        val pem = compose.runOnIdle { requireNotNull(saved).sshPrivateKey }
        val publicKey = SshDeviceKey.publicKey(pem)
        assertNotNull(publicKey)
        assertEquals(publicKey, SshDeviceKey.publicKey(SecretCipher.decrypt(SecretCipher.encrypt(pem))))
    }
}
