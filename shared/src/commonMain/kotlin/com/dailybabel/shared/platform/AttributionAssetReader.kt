package com.dailybabel.shared.platform

import com.dailybabel.shared.domain.model.LicenseAttributionManifest

/**
 * Read port for the generated attribution manifest (spec 06 §3, M6).
 *
 * Kept as an interface so the StateHolder tests can inject the manifest while
 * the Android implementation reads `assets/licenses.json` from the
 * [android.content.res.AssetManager].
 */
interface AttributionManifestReader {
    /** Returns `null` when the asset is absent or malformed. */
    suspend fun readManifest(): LicenseAttributionManifest?
}

/**
 * Platform bridge for `assets/licenses.json`.
 *
 * The Android actual reads the verifier-generated manifest. When the asset is
 * not bundled yet (or is invalid) it returns `null`, and the caller falls back
 * to the `data_sources_attribution` SQLDelight rows.
 */
expect class AttributionAssetReader : AttributionManifestReader {
    override suspend fun readManifest(): LicenseAttributionManifest?
}
