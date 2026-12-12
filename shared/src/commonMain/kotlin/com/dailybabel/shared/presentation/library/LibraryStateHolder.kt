package com.dailybabel.shared.presentation.library

import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope

/**
 * Library StateHolder: published archive + license attributions.
 *
 * The attribution list is loaded lazily on first visit to the LICENSES tab so
 * the archive opens instantly.
 */
class LibraryStateHolder(
    private val library: LibraryCatalogStore,
    scope: CoroutineScope,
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
            runCatching { library.attributions() }
                .onSuccess { attributions ->
                    licensesLoaded = true
                    updateState { it.copy(isLoading = false, attributions = attributions) }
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

    fun selectAttribution(sourceId: String) {
        updateState { it.copy(selectedSourceId = sourceId, showAttributionSheet = true) }
        emitEffect(LibraryEffect.OpenAttribution(sourceId))
    }

    fun dismissAttributionSheet() {
        updateState { it.copy(showAttributionSheet = false) }
    }

    private fun fail(error: Throwable, fallback: String) {
        val message = error.message ?: fallback
        updateState { it.copy(isLoading = false, errorMessage = message) }
        emitEffect(LibraryEffect.ShowError(message))
    }
}
