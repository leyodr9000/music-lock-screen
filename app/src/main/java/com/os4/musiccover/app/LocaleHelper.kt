/*
 * Adapted from HyperNavBar (https://github.com/HyperNavBar/HyperNavBar),
 * licensed under the Apache License, Version 2.0.
 *
 * Changes in HyperMusicCover: package renamed, project links and strings replaced,
 * and the pieces this project does not use removed.
 */
package com.os4.musiccover.app
import android.content.Context
import android.app.LocaleManager
import android.os.LocaleList

object LocaleHelper {

    private const val PREFS_NAME = "app_prefs"
    private const val KEY_LANGUAGE = "language_code"

    enum class Language(val code: String) {
        SYSTEM(""),
        ZH_CN("zh-CN"),
        EN("en")
    }

    // Android owns the per-app locale so Settings and the module agree.
    fun getSavedLanguage(context: Context): Language {
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
        if (locales == null || locales.isEmpty) return Language.SYSTEM
        return when (locales[0].language) {
            "zh" -> Language.ZH_CN
            "en" -> Language.EN
            else -> Language.SYSTEM
        }
    }

    fun setLanguage(context: Context, language: Language) {
        val manager = context.getSystemService(LocaleManager::class.java) ?: return
        val locales = LocaleList.forLanguageTags(language.code)
        if (manager.applicationLocales != locales) manager.applicationLocales = locales
    }

    fun migrate(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val code = prefs.getString(KEY_LANGUAGE, null) ?: return
        val old = Language.entries.find { it.code == code }
        if (old != null && old != Language.SYSTEM && getSavedLanguage(context) == Language.SYSTEM)
            setLanguage(context, old)
        prefs.edit().remove(KEY_LANGUAGE).apply()
    }
}
