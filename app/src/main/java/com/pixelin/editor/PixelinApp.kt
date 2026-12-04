package com.pixelin.editor

import android.app.Application
import com.pixelin.editor.data.PaletteRepository
import com.pixelin.editor.ui.theme.ThemeCatalog

/** Application entry point that warms the theme and palette caches off the main thread. */
class PixelinApp : Application() {

    /** Preloads catalogs on a low-priority daemon thread so first use does not block. */
    override fun onCreate() {
        super.onCreate()
        Thread({
            runCatching { ThemeCatalog.themes(this) }
            runCatching { PaletteRepository(this).palettes() }
        }, "pixel-warmup").apply {
            priority = Thread.MIN_PRIORITY
            isDaemon = true
            start()
        }
    }
}
