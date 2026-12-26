package io.github.yuioto.anictl.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    SIMPLIFIED_CHINESE("zh-CN"),
}

/** Android 13+ shares one language selection with Settings. Android 12L uses local resources. */
object LocaleHelper {
    private const val PREFS_NAME = "anictl_locale"
    private const val KEY_LANG_TAG = "language_tag"

    private val _languageFlow = MutableStateFlow(AppLanguage.SYSTEM)
    val languageFlow: StateFlow<AppLanguage> = _languageFlow.asStateFlow()

    fun init(context: Context) {
        if (Build.VERSION.SDK_INT < 33) {
            _languageFlow.value = readSavedLanguage(context)
            return
        }
        val manager = checkNotNull(context.getSystemService(LocaleManager::class.java))
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Migrate an existing in-app choice once. Never restore it after the
        // user subsequently chooses "System" from the OS language picker.
        if (prefs.contains(KEY_LANG_TAG)) {
            val saved = readSavedLanguage(context)
            if (manager.applicationLocales.isEmpty && saved != AppLanguage.SYSTEM) {
                manager.applicationLocales = LocaleList.forLanguageTags(saved.tag)
            }
            prefs.edit { remove(KEY_LANG_TAG) }
        }
        _languageFlow.value = when (manager.applicationLocales[0]?.language) {
            "zh" -> AppLanguage.SIMPLIFIED_CHINESE
            "en" -> AppLanguage.ENGLISH
            else -> AppLanguage.SYSTEM
        }
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = checkNotNull(context.getSystemService(LocaleManager::class.java))
            manager.applicationLocales = LocaleList.forLanguageTags(language.tag)
            _languageFlow.value = language
            return
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_LANG_TAG, language.tag)
        }
        val targetLocale = resolveLocale(language)
        Locale.setDefault(targetLocale)
        _languageFlow.value = language
    }

    fun wrapBaseContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val language = readSavedLanguage(base)
        if (language == AppLanguage.SYSTEM) return base
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /**
     * Returns a ContextWrapper preserving the underlying Activity chain while exposing
     * localized Resources/Configuration so Compose `stringResource(...)` updates immediately.
     */
    fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = resolveLocale(language)
        val config = Configuration(base.resources.configuration).apply {
            setLocales(LocaleList(locale))
        }
        val configContext = base.createConfigurationContext(config)
        val localizedResources: Resources = configContext.resources
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localizedResources
        }
    }

    private fun readSavedLanguage(context: Context): AppLanguage {
        val tag = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG_TAG, "")
            .orEmpty()
        return when {
            tag.isBlank() -> AppLanguage.SYSTEM
            tag.startsWith("zh", ignoreCase = true) -> AppLanguage.SIMPLIFIED_CHINESE
            else -> AppLanguage.ENGLISH
        }
    }

    private fun resolveLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.SYSTEM -> Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
        AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
        AppLanguage.SIMPLIFIED_CHINESE -> Locale.forLanguageTag("zh-CN")
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
