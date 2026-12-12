package com.dailybabel.android.ui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    val editionId: Int,
    val tier: String,
    val editionNumber: Int,
    val title: String,
    val published: Boolean
)

@Immutable
data class DataSourceAttribution(
    val sourceId: String,
    val datasetName: String,
    val licenseSpdx: String,
    val attributionText: String,
    val sourceUrl: String,
    val retrievedDate: String
)

@Immutable
data class LibraryUiState(
    val scope: LibraryScope = LibraryScope.Dictionary,
    val query: String = "",
    val furiganaEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val expandedAttributionId: String? = null,
    val dictionary: List<DictionaryEntry> = DemoDictionary,
    val grammar: List<GrammarEntry> = DemoGrammar,
    val archive: List<ArchivedEdition> = DemoArchive,
    val attributions: List<DataSourceAttribution> = DemoAttributions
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
    data class ToggleAttribution(val sourceId: String) : LibraryUiEvent
}

/**
 * Library ViewModel — offline dictionary/grammar lookup, archive shelf, and the
 * data-attribution ledger required by the licensing spec.
 *
 * Real lookups hit the bundled SQLite index; this scaffold already speaks the
 * same StateFlow/UiEvent contract.
 */
class LibraryViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    fun onEvent(event: LibraryUiEvent) {
        when (event) {
            is LibraryUiEvent.SelectScope -> _uiState.update {
                it.copy(scope = event.scope, expandedAttributionId = null)
            }

            is LibraryUiEvent.QueryChanged -> _uiState.update {
                it.copy(query = event.query)
            }

            LibraryUiEvent.ToggleFurigana -> _uiState.update {
                // TODO(M5): persist through multiplatform-settings.
                it.copy(furiganaEnabled = !it.furiganaEnabled)
            }

            LibraryUiEvent.ToggleTts -> _uiState.update {
                it.copy(ttsEnabled = !it.ttsEnabled)
            }

            is LibraryUiEvent.ToggleAttribution -> _uiState.update {
                it.copy(
                    expandedAttributionId = if (it.expandedAttributionId == event.sourceId) {
                        null
                    } else {
                        event.sourceId
                    }
                )
            }
        }
    }
}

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
    ArchivedEdition(101, "N5", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = true),
    ArchivedEdition(201, "N4", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = true),
    ArchivedEdition(301, "N3", 12, "[静|しず]かな[朝|あさ]の[市場|いちば]", published = false)
)

val DemoAttributions: List<DataSourceAttribution> = listOf(
    DataSourceAttribution(
        sourceId = "jmdict",
        datasetName = "JMdict",
        licenseSpdx = "CC-BY-SA-4.0",
        attributionText = "Japanese dictionary data © Electronic Dictionary Research and Development Group, used under CC BY-SA 4.0.",
        sourceUrl = "https://www.edrdg.org/jmdict/j_jmdict.html",
        retrievedDate = "2026-01-12"
    ),
    DataSourceAttribution(
        sourceId = "kanjidic2+kanjivg",
        datasetName = "KANJIDIC2 + KanjiVG",
        licenseSpdx = "CC-BY-SA-4.0 / CC-BY-SA-3.0",
        attributionText = "Kanji metadata © EDRDG; stroke paths © KanjiVG contributors.",
        sourceUrl = "https://kanjivg.tagaini.net/",
        retrievedDate = "2026-01-12"
    ),
    DataSourceAttribution(
        sourceId = "tatoeba",
        datasetName = "Tatoeba (Japanese sentences)",
        licenseSpdx = "CC-BY-2.0-FR",
        attributionText = "Example sentences © Tatoeba contributors, used under CC BY 2.0 FR.",
        sourceUrl = "https://tatoeba.org/",
        retrievedDate = "2026-01-12"
    )
)
