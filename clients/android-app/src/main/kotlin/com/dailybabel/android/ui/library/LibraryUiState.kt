package com.dailybabel.android.ui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.domain.model.DatasetAttributionEntry
import com.dailybabel.shared.presentation.library.LibraryState
import com.dailybabel.shared.presentation.library.LibraryStateHolder
import com.dailybabel.shared.presentation.library.LibraryTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryScope(val label: String) {
    Dictionary("Dictionary"),
    Grammar("Grammar"),
    Archive("Archive"),
    Licenses("Licenses")
}

@Immutable
data class DictionaryEntry(
    val wordId: String,
    val headwordMarkup: String,
    val reading: String,
    val posTag: String,
    val gloss: String
)

@Immutable
data class GrammarEntry(
    val grammarId: String,
    val pattern: String,
    val meaning: String,
    val register: String,
    val citation: String
)

@Immutable
data class ArchivedEdition(
    val editionId: Long,
    val tier: String,
    val editionNumber: Int,
    val title: String,
    val published: Boolean
)

@Immutable
data class LibraryUiState(
    val scope: LibraryScope = LibraryScope.Dictionary,
    val query: String = "",
    val furiganaEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val supportTier: com.dailybabel.android.ui.components.SupportTier =
        com.dailybabel.android.ui.components.SupportTier.INTERMEDIATE,
    val expandedAttributionId: String? = null,
    val isLicensesSheetOpen: Boolean = false,
    val dictionary: List<DictionaryEntry> = DemoDictionary,
    val grammar: List<GrammarEntry> = DemoGrammar,
    val archive: List<ArchivedEdition> = DemoArchive,
    val attributions: List<DatasetAttributionEntry> = emptyList()
) {
    val filteredDictionary: List<DictionaryEntry>
        get() = dictionary.filter {
            query.isBlank() ||
                it.reading.contains(query) ||
                it.gloss.contains(query, ignoreCase = true)
        }

    val filteredGrammar: List<GrammarEntry>
        get() = grammar.filter {
            query.isBlank() ||
                it.pattern.contains(query, ignoreCase = true) ||
                it.meaning.contains(query, ignoreCase = true)
        }

    val filteredArchive: List<ArchivedEdition>
        get() = archive.filter {
            query.isBlank() ||
                it.title.contains(query, ignoreCase = true) ||
                it.tier.contains(query, ignoreCase = true)
        }
}

sealed interface LibraryUiEvent {
    data class SelectScope(val scope: LibraryScope) : LibraryUiEvent
    data class QueryChanged(val query: String) : LibraryUiEvent
    data object ToggleFurigana : LibraryUiEvent
    data object ToggleTts : LibraryUiEvent
    data class SelectSupportTier(val tier: com.dailybabel.android.ui.components.SupportTier) : LibraryUiEvent
    data class ToggleAttribution(val sourceId: String) : LibraryUiEvent
    data object OpenLicensesSheet : LibraryUiEvent
    data object DismissLicensesSheet : LibraryUiEvent
}

/**
 * Library ViewModel — thin adapter over the shared [LibraryStateHolder].
 *
 * Dictionary/grammar filtering stays local (it is pure string matching); the
 * published-edition shelf and the licensing ledger come from the bundled
 * SQLite index through the holder, so the archive can never disagree with
 * `edition_progress`.
 */
class LibraryViewModel(
    private val holder: LibraryStateHolder
) : ViewModel(), org.koin.core.component.KoinComponent {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            holder.state.collect { shared ->
                _uiState.update { ui -> ui.withShared(shared) }
            }
        }
        viewModelScope.launch {
            com.dailybabel.android.ui.components.SupportTierStore.tier.collect { tier ->
                _uiState.update { it.copy(supportTier = tier) }
            }
        }
        loadLexicalCatalog()
        holder.loadArchive()
        holder.loadAttributions()
    }

    private fun loadLexicalCatalog() {
        val srsStore = runCatching {
            org.koin.core.component.KoinComponent::class.java
            getKoin().getOrNull<com.dailybabel.shared.data.SrsQueueStore>()
        }.getOrNull() ?: return
        val lexicalStore = runCatching {
            getKoin().getOrNull<com.dailybabel.shared.data.LexicalCatalogStore>()
        }.getOrNull() ?: return
        viewModelScope.launch {
            runCatching {
                val schedules = srsStore.dueSchedules(Long.MAX_VALUE, limit = 50)
                schedules
                    .filter { it.itemType == com.dailybabel.shared.domain.srs.ItemType.LEX }
                    .mapNotNull { schedule ->
                        val lexId = schedule.itemRefId.toLongOrNull() ?: return@mapNotNull null
                        val item = lexicalStore.lexicalItem(lexId) ?: return@mapNotNull null
                        val headword = item.headwordScript?.takeIf { it.isNotBlank() } ?: item.primaryReading
                        DictionaryEntry(
                            wordId = "lex-${item.lexId}",
                            headwordMarkup = if (item.primaryReading.isNotBlank() && item.primaryReading != headword) {
                                "[$headword|${item.primaryReading}]"
                            } else {
                                headword
                            },
                            reading = item.primaryReading,
                            posTag = item.posTag,
                            gloss = item.glossEn,
                        )
                    }
            }.onSuccess { entries ->
                if (entries.isNotEmpty()) {
                    _uiState.update { it.copy(dictionary = entries) }
                }
            }
        }
    }

    fun onEvent(event: LibraryUiEvent) {
        when (event) {
            is LibraryUiEvent.SelectScope -> {
                _uiState.update {
                    it.copy(scope = event.scope, expandedAttributionId = null)
                }
                when (event.scope) {
                    LibraryScope.Archive -> holder.selectTab(LibraryTab.ARCHIVE)
                    LibraryScope.Licenses -> holder.selectTab(LibraryTab.LICENSES)
                    LibraryScope.Dictionary, LibraryScope.Grammar ->
                        holder.selectTab(LibraryTab.SETTINGS)
                }
            }

            is LibraryUiEvent.QueryChanged -> _uiState.update {
                it.copy(query = event.query)
            }

            LibraryUiEvent.ToggleFurigana -> _uiState.update {
                // TODO(M6): persist through multiplatform-settings.
                it.copy(furiganaEnabled = !it.furiganaEnabled)
            }

            LibraryUiEvent.ToggleTts -> _uiState.update {
                it.copy(ttsEnabled = !it.ttsEnabled)
            }

            is LibraryUiEvent.SelectSupportTier -> _uiState.update {
                it.copy(supportTier = event.tier)
            }

            is LibraryUiEvent.ToggleAttribution -> {
                val collapse = _uiState.value.expandedAttributionId == event.sourceId
                if (collapse) {
                    holder.dismissAttributionSheet()
                    _uiState.update { it.copy(expandedAttributionId = null) }
                } else {
                    holder.selectAttribution(event.sourceId)
                    _uiState.update { it.copy(expandedAttributionId = event.sourceId) }
                }
            }

            LibraryUiEvent.OpenLicensesSheet -> holder.openLicensesSheet()

            LibraryUiEvent.DismissLicensesSheet -> holder.dismissLicensesSheet()
        }
    }
}

// ---------------------------------------------------------------------------
// shared -> UI projection
// ---------------------------------------------------------------------------

private fun LibraryUiState.withShared(shared: LibraryState): LibraryUiState {
    val archive = shared.publishedEditions.map { it.toArchivedEdition() }
    return copy(
        archive = archive.ifEmpty { this.archive },
        attributions = shared.attributions,
        isLicensesSheetOpen = shared.isLicensesSheetOpen,
        expandedAttributionId = when {
            shared.showAttributionSheet -> shared.selectedSourceId
            else -> null
        }
    )
}

private fun EditionSummary.toArchivedEdition(): ArchivedEdition = ArchivedEdition(
    editionId = editionId,
    tier = jlptLevel,
    editionNumber = editionNumber,
    title = titleTarget,
    published = isPublished
)

val DemoDictionary: List<DictionaryEntry> = listOf(
    DictionaryEntry(
        wordId = "lex-1201",
        headwordMarkup = "[活気|かっき]",
        reading = "かっき",
        posTag = "noun",
        gloss = "liveliness; bustle"
    ),
    DictionaryEntry(
        wordId = "lex-0455",
        headwordMarkup = "[梅雨|つゆ]",
        reading = "つゆ",
        posTag = "noun",
        gloss = "the early-summer rainy season"
    ),
    DictionaryEntry(
        wordId = "lex-2310",
        headwordMarkup = "[約束|やくそく]",
        reading = "やくそく",
        posTag = "noun / suru-verb",
        gloss = "a promise; an appointment"
    ),
    DictionaryEntry(
        wordId = "lex-3311",
        headwordMarkup = "[懐|なつ]かしい",
        reading = "なつかしい",
        posTag = "i-adj",
        gloss = "dear to the memory; nostalgic"
    )
)

val DemoGrammar: List<GrammarEntry> = listOf(
    GrammarEntry(
        grammarId = "N5-GRAM-001",
        pattern = "〜ている",
        meaning = "an action in progress, or a state left by a past action",
        register = "standard",
        citation = "Genki I (3rd ed.), Ch. 7"
    ),
    GrammarEntry(
        grammarId = "N4-GRAM-014",
        pattern = "〜ながら",
        meaning = "two actions by the same subject, simultaneous",
        register = "standard",
        citation = "Genki II (3rd ed.), Ch. 16"
    ),
    GrammarEntry(
        grammarId = "N3-GRAM-033",
        pattern = "〜わけではない",
        meaning = "partial negation: it is not that …",
        register = "formal_written",
        citation = "Tobira: Gateway to Advanced Japanese, Ch. 5"
    )
)

val DemoArchive: List<ArchivedEdition> = listOf(
    ArchivedEdition(101L, "N5", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = true),
    ArchivedEdition(201L, "N4", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = true),
    ArchivedEdition(301L, "N3", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = false)
)
