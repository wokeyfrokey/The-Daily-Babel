package com.dailybabel.android.devtools

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.dailybabel.android.ui.library.DevToolsBridge

/**
 * Flavor-gated bootstrap: the manifest of the devtools build declares this
 * provider, so the framework instantiates it at process start and registers
 * [DevToolsPanel] into the flavor-agnostic bridge before any UI composes.
 * Standard builds never see this class.
 */
class DevToolsInitProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        DevToolsBridge.panel = { DevToolsPanel() }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
