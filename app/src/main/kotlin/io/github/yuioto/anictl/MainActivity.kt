package io.github.yuioto.anictl

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import io.github.yuioto.anictl.ui.AnictlViewModel
import io.github.yuioto.anictl.ui.theme.AnictlTheme
import io.github.yuioto.anictl.util.LocaleHelper

class MainActivity : ComponentActivity() {
    private val viewModel: AnictlViewModel by viewModels {
        AnictlViewModel.factory((application as AnictlApp).container.repository)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapBaseContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        LocaleHelper.init(this)
    }

    override fun onResume() {
        super.onResume()
        // An app-specific selection can match the device's current locale
        // and therefore need not cause an effective configuration change.
        LocaleHelper.init(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocaleHelper.init(this)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.refreshWhileVisible()
            }
        }
        setContent {
            ProvideAppLanguage {
                AnictlTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        MainNavigation(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProvideAppLanguage(content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= 33) {
        content()
        return
    }
    val selectedLanguage by LocaleHelper.languageFlow.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current
    val localized = remember(baseContext, selectedLanguage, LocalConfiguration.current) {
        LocaleHelper.localizedContext(baseContext, selectedLanguage)
    }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalResources provides localized.resources,
        LocalConfiguration provides localized.resources.configuration,
        content = content,
    )
}
