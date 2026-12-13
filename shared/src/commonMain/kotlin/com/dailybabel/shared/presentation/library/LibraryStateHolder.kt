package com.dailybabel.shared.presentation.library

import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.domain.model.withCommercialSafety
import com.dailybabel.shared.platform.AttributionManifestReader
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope

/**
 * Library StateHolder: published archive + license attributions.
 *
 * M6 loads the structured `licenses.json` manifest through
 * [AttributionManifestReader] when the platform provides one, and otherwise
 * falls back to the `data_sources_attribution` rows read by
 * [LibraryCatalogStore]. Attributions are loaded lazily on the first visit to
 * the LICENSES tab so the archive opens instantly.
 */
class LibraryStateHolder(
    private val library: LibraryCatalogStore,
    scope: CoroutineScope,
    private val attributionReader: AttributionManifestReader? = null,
) : BaseStateHolder<LibraryState, LibraryEffect>(scope, LibraryState()) {

    private var archiveLoaded = false
    private var licensesLoaded = false

    fun loadArchive(force: Boolean = false) {
        if (archiveLoaded && !force) return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching { library.publishedEditions() }
                .onSuccess { editions ->
                    archiveLoaded = true
                    updateState { it.copy(isLoading = false, publishedEditions = editions) }
                }
                .onFailure { error -> fail(error, "Unable to load the archive") }
        }
    }

    fun loadAttributions(force: Boolean = false) {
        if (licensesLoaded && !force) return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching {
                val manifest = runCatching { attributionReader?.readManifest() }.getOrNull()
                val fromAsset = manifest?.entries.orEmpty()
                val entries = if (fromAsset.isNotEmpty()) {
                    fromAsset
                } else {
                    library.attributions().map { it.withCommercialSafety() }
                }
                manifest to entries
            }
                .onSuccess { (manifest, attributions) ->
                    licensesLoaded = true
                    updateState {
                        it.copy(
                            isLoading = false,
                            attributions = attributions,
                            attributionManifest = manifest,
                        )
                    }
                }
                .onFailure { error -> fail(error, "Unable to load licenses") }
        }
    }

    fun selectTab(tab: LibraryTab) {
        updateState { it.copy(tab = tab) }
        when (tab) {
            LibraryTab.ARCHIVE -> loadArchive()
            LibraryTab.LICENSES -> loadAttributions()
            LibraryTab.SETTINGS -> Unit
        }
    }

    fun openEdition(editionId: Long) = emitEffect(LibraryEffect.OpenEdition(editionId))

    /** M6: reveal the full licenses ledger (spec 06 §3). */
    fun openLicensesSheet() {
        updateState { it.copy(isLicensesSheetOpen = true) }
        emitEffect(LibraryEffect.OpenLicensesSheet)
    }

    /** M6: hide the licenses ledger. */
    fun dismissLicensesSheet() {
        updateState { it.copy(isLicensesSheetOpen = false) }
        emitEffect(LibraryEffect.DismissLicensesSheet)
    }

    fun selectAttribution(sourceId: String) {
        updateState { it.copy(selectedSourceId = sourceId, isLicensesSheetOpen = true) }
        emitEffect(LibraryEffect.OpenAttribution(sourceId))
    }

    fun dismissAttributionSheet() {
        updateState { it.copy(isLicensesSheetOpen = false) }
        emitEffect(LibraryEffect.DismissLicensesSheet)
    }

    private fun fail(error: Throwable, fallback: String) {
        val message = error.message ?: fallback
        updateState { it.copy(isLoading = false, errorMessage = message) }
        emitEffect(LibraryEffect.ShowError(message))
    }
}
