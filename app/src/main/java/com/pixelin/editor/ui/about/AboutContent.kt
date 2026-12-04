package com.pixelin.editor.ui.about

import com.pixelin.editor.BuildConfig
import com.pixelin.editor.R

/** Static about metadata: app identity from BuildConfig plus the section list the panel renders. */
object AboutContent {

    val appNameRes: Int = R.string.app_name
    val iconRes: Int = R.drawable.ic_launcher
    val versionName: String = BuildConfig.VERSION_NAME
    val versionCode: Int = BuildConfig.VERSION_CODE
    const val CONTACT_EMAIL: String = "feedback@example.com"
    const val ID_DEVELOPER = "developer"
    const val ID_STATEMENT = "statement"
    const val ID_LICENSE = "license"
    const val ID_THIRD_PARTY = "third_party"
    const val ID_DONATE = "donate"

    /** What a section does when tapped: expand inline or push a licence page. */
    enum class Target {
        EXPAND,

        APP_LICENSE,

        THIRD_PARTY,
    }

    data class Section(val id: String, val target: Target)

    val sections: List<Section> = listOf(
        Section(ID_DEVELOPER, Target.EXPAND),
        Section(ID_STATEMENT, Target.EXPAND),
        Section(ID_LICENSE, Target.APP_LICENSE),
        Section(ID_THIRD_PARTY, Target.THIRD_PARTY),
        Section(ID_DONATE, Target.EXPAND),
    )
}
