package org.allpick.autoclicker

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LocaleHelper {

    data class AppLanguage(
        val tag: String,
        val shortLabel: String,
        val nativeName: String
    )

    val SUPPORTED_LANGUAGES: List<AppLanguage> = listOf(
        AppLanguage(tag = "en", shortLabel = "EN", nativeName = "English"),
        AppLanguage(tag = "ko", shortLabel = "KO", nativeName = "한국어"),
        AppLanguage(tag = "zh", shortLabel = "中文", nativeName = "中文 (简体)"),
        AppLanguage(tag = "ja", shortLabel = "日本語", nativeName = "日本語"),
        AppLanguage(tag = "hi", shortLabel = "हिन्दी", nativeName = "हिन्दी")
    )

    fun currentLanguage(context: Context): AppLanguage {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val activeLocale = if (!appLocales.isEmpty) {
            appLocales[0]
        } else {
            val configLocales = context.resources.configuration.locales
            if (!configLocales.isEmpty) configLocales[0] else Locale.getDefault()
        }
        val lang = activeLocale?.language?.lowercase(Locale.ROOT) ?: "en"
        return SUPPORTED_LANGUAGES.firstOrNull { it.tag == lang } ?: SUPPORTED_LANGUAGES.first()
    }

    fun currentLanguageTag(context: Context): String = currentLanguage(context).tag

    fun buttonLabel(context: Context): String = "🌐 ${currentLanguage(context).shortLabel}"

    fun applyLanguage(tag: String) {
        val validTag = SUPPORTED_LANGUAGES.firstOrNull { it.tag == tag }?.tag ?: "en"
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(validTag))
    }

    fun localizedContext(context: Context): Context {
        val tag = currentLanguageTag(context)
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    fun showLanguagePicker(activity: AppCompatActivity) {
        val current = currentLanguage(activity)
        val currentIndex = SUPPORTED_LANGUAGES.indexOfFirst { it.tag == current.tag }.coerceAtLeast(0)
        val labels = SUPPORTED_LANGUAGES.map { it.nativeName }.toTypedArray()

        AlertDialog.Builder(activity)
            .setTitle(R.string.language_dialog_title)
            .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                dialog.dismiss()
                val chosen = SUPPORTED_LANGUAGES.getOrNull(which) ?: return@setSingleChoiceItems
                if (chosen.tag != current.tag) {
                    applyLanguage(chosen.tag)
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }
}
