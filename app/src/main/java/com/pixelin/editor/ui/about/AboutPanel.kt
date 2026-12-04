package com.pixelin.editor.ui.about

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelDivider
import com.pixelin.editor.ui.compose.common.consumeTaps
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Full-screen about overlay with section list and licence sub-pages; mounted at the page root. */
@Composable
fun AboutPanel(onClose: () -> Unit) {
    val accent = LocalAccent.current
    var page by remember { mutableStateOf<Page>(Page.Home) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    // Back leaves a licence page first and closes the panel only from home.
    BackHandler(enabled = true) {
        if (page == Page.Home) onClose() else page = Page.Home
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .background(PixelColors.surface, RoundedCornerShape(16.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(16.dp))
                .consumeTaps()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val current = page) {
                Page.Home -> HomePage(
                    accent = accent,
                    expandedId = expandedId,
                    onToggle = { id -> expandedId = if (expandedId == id) null else id },
                    onOpenAppLicense = { page = Page.AppLicense },
                    onOpenThirdParty = { page = Page.ThirdParty },
                    onClose = onClose,
                )

                Page.AppLicense -> TextPage(
                    title = AboutTexts.licensesTitle(),
                    body = LicenseCatalog.app.licenseText,
                    onBack = { page = Page.Home },
                )

                Page.ThirdParty -> LibraryListPage(
                    onBack = { page = Page.Home },
                    onOpen = { library -> page = Page.LicenseOf(library) },
                )

                is Page.LicenseOf -> TextPage(
                    title = current.library.name,
                    subtitle = "${current.library.version} · ${current.library.license}",
                    body = current.library.licenseText,
                    onBack = { page = Page.ThirdParty },
                )
            }
        }
    }
}

/** Navigation state of the panel; LicenseOf carries the library whose text is displayed. */
private sealed interface Page {
    data object Home : Page
    data object AppLicense : Page
    data object ThirdParty : Page
    data class LicenseOf(val library: Library) : Page
}


@Composable
private fun HomePage(
    accent: Color,
    expandedId: String?,
    onToggle: (String) -> Unit,
    onOpenAppLicense: () -> Unit,
    onOpenThirdParty: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(AboutContent.iconRes),
                contentDescription = AboutTexts.iconLabel(),
                modifier = Modifier.size(76.dp),
            )
            BasicText(stringResource(AboutContent.appNameRes), style = PixelType.title)
            BasicText(AboutTexts.version(), style = PixelType.numeric)
        }

        PixelDivider()

        AboutContent.sections.forEach { section ->
            when (section.target) {
                AboutContent.Target.EXPAND -> ExpandRow(
                    title = AboutTexts.titleOf(section.id),
                    body = AboutTexts.bodyOf(section.id),
                    expanded = expandedId == section.id,
                    onToggle = { onToggle(section.id) },
                )

                AboutContent.Target.APP_LICENSE -> LinkRow(
                    title = AboutTexts.titleOf(section.id),
                    subtitle = AboutTexts.bodyOf(section.id),
                    onClick = onOpenAppLicense,
                )

                AboutContent.Target.THIRD_PARTY -> LinkRow(
                    title = AboutTexts.titleOf(section.id),
                    subtitle = AboutTexts.bodyOf(section.id),
                    onClick = onOpenThirdParty,
                )
            }
        }

        PixelDivider()

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PixelButton(AboutTexts.close(), accent = accent, minWidth = 96.dp, onClick = onClose)
        }
    }
}


@Composable
private fun TextPage(
    title: String,
    body: String,
    onBack: () -> Unit,
    subtitle: String? = null,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader(title = title, subtitle = subtitle, onBack = onBack)
        PixelDivider()
        BasicText(
            body,
            style = PixelType.caption,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        )
    }
}

@Composable
private fun LibraryListPage(
    onBack: () -> Unit,
    onOpen: (Library) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader(title = AboutTexts.titleOf(AboutContent.ID_THIRD_PARTY), onBack = onBack)
        PixelDivider()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            LicenseCatalog.libraries.forEach { library ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(library) }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BasicText(library.name, style = PixelType.label)
                        BasicText("${library.version} · ${library.license}", style = PixelType.caption)
                    }
                    BasicText("›", style = PixelType.title)
                }
                PixelDivider()
            }
        }
    }
}

@Composable
private fun PageHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PixelButton(AboutTexts.back(), minWidth = 84.dp, onClick = onBack)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PixelType.title)
            if (subtitle != null) BasicText(subtitle, style = PixelType.caption)
        }
    }
}


@Composable
private fun ExpandRow(
    title: String,
    body: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(PixelColors.surfaceAlt, RoundedCornerShape(10.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(title, style = PixelType.label)
            BasicText(if (expanded) "−" else "+", style = PixelType.numeric)
        }
        if (expanded) {
            BasicText(
                body,
                style = PixelType.caption,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun LinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(PixelColors.surfaceAlt, RoundedCornerShape(10.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(title, style = PixelType.label)
            BasicText(subtitle, style = PixelType.caption)
        }
        BasicText("›", style = PixelType.title)
    }
}
