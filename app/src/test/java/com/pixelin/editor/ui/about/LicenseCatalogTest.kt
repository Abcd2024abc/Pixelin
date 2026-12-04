package com.pixelin.editor.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the about-screen license list complete, unique and self-consistent. */
class LicenseCatalogTest {

    private val libraries = LicenseCatalog.libraries

    @Test
    fun catalogIsNotEmpty() {
        assertTrue("许可清单为空，关于页会显示空白", libraries.isNotEmpty())
    }

    @Test
    fun namesAreUnique() {
        val names = libraries.map { it.name }
        assertEquals("依赖名重复会让清单出现两行同名条目", names.size, names.distinct().size)
    }

    // Blank fields would render as empty rows on the about screen.
    @Test
    fun everyEntryHasVersionAndLicenseText() {
        libraries.forEach { library ->
            assertTrue("${library.name} 缺少版本号", library.version.isNotBlank())
            assertTrue("${library.name} 缺少许可名", library.license.isNotBlank())
            assertTrue("${library.name} 的许可全文为空", library.licenseText.isNotBlank())
        }
    }

    @Test
    fun versionsLookLikeVersions() {
        val pattern = Regex("""^\d+(\.\d+)*(-[A-Za-z0-9.]+)?$""")
        libraries.forEach { library ->
            assertTrue(
                "${library.name} 的版本号格式可疑：${library.version}",
                pattern.matches(library.version),
            )
        }
    }

    @Test
    fun composeFamilySharesOneVersion() {
        val versions = libraries
            .filter { it.name.startsWith("Compose") }
            .map { it.version }
            .distinct()
        assertEquals("Compose 系列版本不一致：$versions", 1, versions.size)
    }

    @Test
    fun lifecycleFamilySharesOneVersion() {
        val versions = libraries
            .filter { it.name.startsWith("AndroidX Lifecycle") }
            .map { it.version }
            .distinct()
        assertEquals("Lifecycle 系列版本不一致：$versions", 1, versions.size)
    }
}
