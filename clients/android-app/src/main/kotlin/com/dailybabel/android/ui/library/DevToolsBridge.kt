package com.dailybabel.android.ui.library

import androidx.compose.runtime.Composable

/**
 * Flavor seam for the devtools-only Library panel.
 *
 * The standard (offline-first) build never registers a panel, so the Library
 * screen renders nothing and no updater/network code exists in its APK. The
 * devtools flavor registers [DevToolsPanel] from its own source set via
 * DevToolsInitProvider.
 */
object DevToolsBridge {
    @Volatile
    var panel: (@Composable () -> Unit)? = null
}
