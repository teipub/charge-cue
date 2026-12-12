package io.teipub.chargecue.i18n

import java.util.Locale

/** 시작 시 UI 언어를 정한다. */
object LanguageResolver {
    /** `CHARGECUE_LANG`(ko/en)이 있으면 그것, 없으면 OS 표시 언어(DISPLAY 로케일). Windows는 형식 로케일과 표시 언어가 다를 수 있다. */
    fun resolve(env: (String) -> String? = System::getenv, locale: () -> String = { Locale.getDefault(Locale.Category.DISPLAY).language }): String =
        env("CHARGECUE_LANG")?.takeIf { it.isNotBlank() } ?: locale()

    fun apply() {
        I18n.strings = I18n.forLanguage(resolve())
    }
}
