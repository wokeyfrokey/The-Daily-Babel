package com.dailybabel.shared.presentation.library

import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/** Library tab sections. */
enum class LibraryTab {
    /** Published editions ("Published" stamp archive). */
    ARCHIVE,

    /** Open-source attribution screen (spec 06). */
    LICENSES,

    /** Audio opt-out, telemetry export and other preferences. */
    SETTINGS,
}

/**
 * Library tab state: published-edition archive plus the licensing screen that
 * spec 06 requires to be reachable in-app.
 */
data class LibraryState(
    val isLoading: Boolean = false,
    val tab: LibraryTab = LibraryTab.ARCHIVE,
    val publishedEditions: List<EditionSummary> = emptyList(),
    val attributions: List<DataSourceAttribution> = emptyList(),
    val showAttributionSheet: Boolean = false,
    val selectedSourceId: String? = null,
    val errorMessage: String? = null,
) : UiState {

    val archiveCount: Int
        get() = publishedEditions.size

    val selectedAttribution: DataSourceAttribution?
        get() = attributions.firstOrNull { it.sourceId == selectedSourceId }
}

sealed interface LibraryEffect : UiEffect {
    data class OpenEdition(val editionId: Long) : LibraryEffect
    data class OpenAttribution(val sourceId: String) : LibraryEffect
    data class ShowError(val message: String) : LibraryEffect
}
