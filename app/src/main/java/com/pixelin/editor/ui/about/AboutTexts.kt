package com.pixelin.editor.ui.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import com.pixelin.editor.ui.i18n.LocalAppContext

/** Picks about-screen strings per locale (zh/en/ja) at composition time; no resource table involved. */
object AboutTexts {

    enum class Lang { ZH, EN, JA }

    @Composable
    @ReadOnlyComposable
    fun current(): Lang {
        val ctx = LocalAppContext.current
        val tag = (ctx?.resources?.configuration?.locales?.get(0)
            ?: LocalConfiguration.current.locales[0]).language
        return when (tag.lowercase()) {
            "zh" -> Lang.ZH
            "ja" -> Lang.JA
            else -> Lang.EN
        }
    }

    @Composable
    @ReadOnlyComposable
    fun pick(zh: String, en: String, ja: String): String = when (current()) {
        Lang.ZH -> zh
        Lang.JA -> ja
        Lang.EN -> en
    }


    @Composable
    @ReadOnlyComposable
    fun aboutTitle(): String = pick("关于", "About", "このアプリについて")

    @Composable
    @ReadOnlyComposable
    fun iconLabel(): String = pick("应用图标", "App icon", "アプリアイコン")

    @Composable
    @ReadOnlyComposable
    fun version(): String = pick(
        "版本 ${AboutContent.versionName}（${AboutContent.versionCode}）",
        "Version ${AboutContent.versionName} (${AboutContent.versionCode})",
        "バージョン ${AboutContent.versionName}（${AboutContent.versionCode}）",
    )

    @Composable
    @ReadOnlyComposable
    fun close(): String = pick("关闭", "Close", "閉じる")

    @Composable
    @ReadOnlyComposable
    fun back(): String = pick("‹ 返回", "‹ Back", "‹ 戻る")

    @Composable
    @ReadOnlyComposable
    fun licensesTitle(): String = pick("许可证", "License", "ライセンス")


    @Composable
    @ReadOnlyComposable
    fun titleOf(id: String): String = when (id) {
        AboutContent.ID_DEVELOPER -> pick("开发人员", "Developer", "開発者")
        AboutContent.ID_STATEMENT -> pick("作者声明", "Author statement", "作者の声明")
        AboutContent.ID_LICENSE -> pick("开源许可", "Open source license", "オープンソースライセンス")
        AboutContent.ID_THIRD_PARTY -> pick("第三方开源许可", "Third-party licenses", "サードパーティライセンス")
        AboutContent.ID_DONATE -> pick("捐赠", "Donate", "寄付")
        else -> id
    }


    @Composable
    @ReadOnlyComposable
    fun bodyOf(id: String): String = when (id) {
        AboutContent.ID_DEVELOPER -> {
            val mail = AboutContent.CONTACT_EMAIL
            pick(
                "Pixelin 由Glin独立设计与编写，使用 Kotlin + Jetpack Compose 实现，不依赖任何在线服务。\n" +
                    "问题反馈与功能建议请访问GitHub仓库。",
                "Pixelin is designed and written by Glin in Kotlin + Jetpack Compose, " +
                    "with no online services involved.\nFeedback and feature requests are welcome on GitHub.",
                "Pixelin はGlinが Kotlin + Jetpack Compose で設計・実装しています。オンラインサービスは使いません。\n" +
                    "フィードバックや機能リクエストは GitHub で受け付けています。",
            )
        }

        AboutContent.ID_STATEMENT -> pick(
            "Pixelin 是一个本地优先的像素画编辑器：不收集、不上传任何个人信息，也不申请联网权限；" +
                "画布、设置与调色板都保存在本机应用私有目录，卸载应用会一并删除。\n" +
                "用本应用创作的作品归你所有，可自由使用与商用，无需署名。\n" +
                "应用按「现状」提供，不附带任何明示或暗示的担保；因使用本应用产生的后果由使用者自行承担。",
            "Pixelin is a local-first pixel editor: it collects no personal data, uploads nothing and asks for " +
                "no network permission. Canvases, settings and palettes stay in the app private storage and are " +
                "removed with the app.\nArtwork you make with it is yours - use it freely, commercial use included, " +
                "no attribution required.\nThe app is provided as is, without warranty of any kind; you are " +
                "responsible for what you create with it.",
            "Pixelin はローカル優先のピクセルエディタです。個人情報を収集・送信せず、ネットワーク権限も要求しません。" +
                "キャンバス・設定・パレットはアプリ専用領域に保存され、アンインストールで削除されます。\n" +
                "作成した作品はあなたのもので、商用利用を含め自由に使えます（クレジット不要）。\n" +
                "本アプリは現状のまま提供され、いかなる保証も伴いません。利用により生じた結果は利用者の責任です。",
        )

        AboutContent.ID_LICENSE -> pick(
            "Pixelin 自身以 Apache License 2.0 发布。点开可查看完整许可文本。",
            "Pixelin itself is released under the Apache License 2.0. Open it to read the full text.",
            "Pixelin 本体は Apache License 2.0 で公開しています。開くと全文を表示します。",
        )

        AboutContent.ID_THIRD_PARTY -> pick(
            "本应用使用以下开源项目构建，点开任一条目可查看对应许可文本。",
            "Built with the open source projects below; open an entry to read its license.",
            "以下のオープンソースプロジェクトで構築しています。項目を開くとライセンス全文を表示します。",
        )

        AboutContent.ID_DONATE -> pick(
            "如果 Pixelin 对你有帮助，欢迎请作者喝杯咖啡。捐赠完全自愿，不解锁任何功能，也不影响后续更新。",
            "If Pixelin helps you, you are welcome to buy the author a coffee. Donations are optional, " +
                "unlock nothing and never affect updates.",
            "Pixelin が役に立ったら、作者にコーヒーを奢っていただけると嬉しいです。寄付は任意で、機能解放や更新への影響はありません。",
        )

        else -> ""
    }
}
