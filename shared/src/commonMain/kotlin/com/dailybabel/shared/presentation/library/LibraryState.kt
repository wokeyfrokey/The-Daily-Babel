package com.dailybabel.shared.presentation.library

import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.domain.model.DatasetAttributionEntry
import com.dailybabel.shared.domain.model.LicenseAttributionManifest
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
    /** Structured attribution entries from `licenses.json` or SQLite (M6). */
    val attributions: List<DatasetAttributionEntry> = emptyList(),
    /** Raw manifest when the verifier-generated asset was available. */
    val attributionManifest: LicenseAttributionManifest? = null,
    val isLicensesSheetOpen: Boolean = false,
    val selectedSourceId: String? = null,
    val errorMessage: String? = null,
) : UiState {

    val archiveCount: Int
        get() = publishedEditions.size

    /** Legacy name used by the M6 licensing-sheet UI adapter. */
    val licensesSheetOpen: Boolean
        get() = isLicensesSheetOpen

    /** Legacy name kept so existing Android projection keeps compiling. */
    val showAttributionSheet: Boolean
        get() = isLicensesSheetOpen

    val selectedAttribution: DatasetAttributionEntry?
        get() = attributions.firstOrNull { it.sourceId == selectedSourceId }

    /** Entries that are safe to ship in a commercial build (spec 06 §3). */
    val commerciallySafeAttributions: List<DatasetAttributionEntry>
        get() = attributions.filter { it.isCommercialSafe }
}

sealed interface LibraryEffect : UiEffect {
    data class OpenEdition(val editionId: Long) : LibraryEffect
    data class OpenAttribution(val sourceId: String) : LibraryEffect
    data class ShowError(val message: String) : LibraryEffect

    /** M6: open the full licenses ledger sheet. */
    data object OpenLicensesSheet : LibraryEffect

    /** M6: dismiss the full licenses ledger sheet. */
    data object DismissLicensesSheet : LibraryEffect
}

/** Naming compatibility with the M6 UI contract (`LibraryUiEvent`). */
typealias LibraryUiEvent = LibraryEffect
