package com.dailybabel.shared.platform

import android.content.Context
import com.dailybabel.shared.domain.model.LicenseAttributionCodec
import com.dailybabel.shared.domain.model.LicenseAttributionManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/**
 * Android actual for the attribution manifest (spec 06 §3).
 *
 * Reads `assets/licenses.json`, which the verifier generates next to the
 * bundled database. Absence or malformed JSON is reported as `null` so the
 * Library falls back to `data_sources_attribution` instead of crashing.
 */
actual class AttributionAssetReader(
    private val context: Context,
) : AttributionManifestReader {

    actual override suspend fun readManifest(): LicenseAttributionManifest? =
        withContext(Dispatchers.IO) {
            val raw = runCatching {
                context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            }.getOrElse { error ->
                if (error !is FileNotFoundException) {
                    // A corrupt asset must never take down the Library screen.
                    println("[AttributionAssetReader] unable to read $ASSET_NAME: ${error.message}")
                }
                return@withContext null
            }
            runCatching { LicenseAttributionCodec.decode(raw) }.getOrNull()
        }

    companion object {
        /** Asset path relative to `src/main/assets`. */
        const val ASSET_NAME: String = "licenses.json"
    }
}
