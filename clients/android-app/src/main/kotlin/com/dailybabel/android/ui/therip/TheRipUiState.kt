package com.dailybabel.android.ui.therip

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.android.ui.components.LexicalStratum
import com.dailybabel.android.ui.components.RadicalPart
import com.dailybabel.android.ui.components.StrokePath
import com.dailybabel.android.ui.components.StrokePoint
import com.dailybabel.android.ui.components.WordAnatomy
import com.dailybabel.android.ui.components.strokePathsFromJson
import com.dailybabel.android.ui.navigation.ItemIdNormalizer
import com.dailybabel.shared.presentation.therip.TheRipEffect
import com.dailybabel.shared.presentation.therip.TheRipMode
import com.dailybabel.shared.presentation.therip.TheRipReviewItem
import com.dailybabel.shared.presentation.therip.TheRipState
import com.dailybabel.shared.presentation.therip.TheRipStateHolder
import com.dailybabel.shared.presentation.therip.TheRipTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the RIP drawer pulls its work from (spec 03 §3, Loop 2). */
enum class RipMode(val label: String) {
    DueQueue("Due Today"),
    OfflineLab("Character Shelf")
}

/** The two halves of the RIP interaction. */
enum class RipTab(val label: String) {
    StrokeDrawer("Stroke Trace"),
    Contextual("Context Read")
}

@Immutable
data class RipItem(
    val itemId: String,
    val glyph: String,
    val reading: String,
    val gloss: String,
    val stage: Int,
    val stratum: LexicalStratum,
    val clipMarkup: String,
    val targetMarkup: String,
    val readingTiles: List<String>,
    val correctReading: String,
    val meaningOptions: List<String>,
    val correctMeaning: String,
    val radicals: List<RadicalPart>,
    val pitchStep: Int,
    val pitchTotal: Int,
    val funFactNote: String?,
    val strokePaths: List<StrokePath>
) {
    fun toAnatomy(): WordAnatomy = WordAnatomy(
        headword = glyph,
        reading = reading,
        posTag = "noun",
        stemSocket = when (stratum) {
            LexicalStratum.Wago -> "native Japanese"
            LexicalStratum.Kango -> "Sino-Japanese"
            LexicalStratum.Gairaigo -> "loanword"
        },
        stratum = stratum,
        gloss = gloss,
        radicals = radicals,
        pitchAccentStep = pitchStep,
        pitchAccentTotal = pitchTotal,
        funFactNote = funFactNote
    )
}

@Immutable
data class RipUiState(
    val mode: RipMode = RipMode.DueQueue,
    val tab: RipTab = RipTab.StrokeDrawer,
    val dueCount: Int = 5,
    val labItems: List<RipItem> = emptyList(),
    val currentItemId: String = "",
    val searchQuery: String = "",
    val strokeFeedback: String? = null,
    /** Index of the stroke the canvas is currently asking for (spec 03 §2.3). */
    val completedStrokes: Int = 0,
    val wrongOrderCount: Int = 0,
    val contextualMistakes: Int = 0,
    val assembledReading: List<String> = emptyList(),
    val readingSolved: Boolean? = null,
    val meaningSolved: Boolean? = null,
    val showAnatomy: Boolean = false,
    val furiganaEnabled: Boolean = true,
    /** Opt-in `? Hint` drawer: the only gate for English meaning options. */
    val englishVisible: Boolean = false
) {
    /** Null while the drawer is still loading (M5) or the lab is empty. */
    val currentItem: RipItem?
        get() = labItems.firstOrNull { it.itemId == currentItemId } ?: labItems.firstOrNull()

    val visibleLabItems: List<RipItem>
        get() = if (searchQuery.isBlank()) {
            labItems
        } else {
            labItems.filter {
                it.glyph.contains(searchQuery) ||
                    it.reading.contains(searchQuery) ||
                    it.gloss.contains(searchQuery, ignoreCase = true)
            }
        }
}

sealed interface RipUiEvent {
    data class SelectMode(val mode: RipMode) : RipUiEvent
    data class SelectTab(val tab: RipTab) : RipUiEvent
    data class SearchChanged(val query: String) : RipUiEvent
    data class SelectItem(val itemId: String) : RipUiEvent
    data class SubmitStroke(val points: List<StrokePoint>) : RipUiEvent
    /** A drag that did not begin on the amber start circle (lost the order). */
    data object StrokeOrderRejected : RipUiEvent
    data class SelectReadingTile(val tile: String) : RipUiEvent
    data object CheckReading : RipUiEvent
    data object ClearReading : RipUiEvent
    data class SelectMeaning(val option: String) : RipUiEvent
    data object NextItem : RipUiEvent
    data object OpenAnatomy : RipUiEvent
    data object CloseAnatomy : RipUiEvent
    /** `あ` toggle: reveal (counts as a hint) or hide ruby on this page. */
    data object ToggleFurigana : RipUiEvent
    /** `? Hint` / `? Close`: opt-in English drawer for meaning options. */
    data object ToggleEnglish : RipUiEvent
}

/**
 * THE RIP ViewModel — thin adapter over the shared [TheRipStateHolder].
 *
 * Deep links are normalised to the shared SRS key format (`lex:1201`,
 * `kanji:食`) at this boundary, then handed to [TheRipStateHolder.openItem].
 * Review outcomes (reading + meaning) persist through `completeReview`.
 */
class TheRipViewModel(
    private val holder: TheRipStateHolder
) : ViewModel() {

    private val _uiState = MutableStateFlow(RipUiState(labItems = emptyList()))
    val uiState: StateFlow<RipUiState> = _uiState.asStateFlow()

    private var reviewRecorded = false

    init {
        viewModelScope.launch {
            holder.state.collect { shared ->
                _uiState.update { ui ->
                    val items = shared.toRipItems()
                    val nextItemId = shared.selectedItemId ?: ui.currentItemId
                    val selectionChanged = nextItemId.isNotEmpty() && nextItemId != ui.currentItemId
                    if (selectionChanged) reviewRecorded = false
                    // Curated demo clippings only stand in while the local
                    // database has produced nothing at all (audit DEF-13).
                    val drawerEmpty = !shared.isLoading &&
                        shared.queue.isEmpty() &&
                        shared.selectedItem == null
                    ui.copy(
                        mode = if (shared.mode == TheRipMode.DUE_QUEUE) RipMode.DueQueue else RipMode.OfflineLab,
                        tab = if (shared.tab == TheRipTab.STROKE_DRAWER) {
                            RipTab.StrokeDrawer
                        } else {
                            RipTab.Contextual
                        },
                        dueCount = shared.dueCount,
                        labItems = items.ifEmpty {
                            if (drawerEmpty) RipSamples else ui.labItems
                        },
                        currentItemId = nextItemId,
                        assembledReading = if (selectionChanged) emptyList() else ui.assembledReading,
                        readingSolved = if (selectionChanged) null else ui.readingSolved,
                        meaningSolved = if (selectionChanged) null else ui.meaningSolved,
                        strokeFeedback = if (selectionChanged) null else ui.strokeFeedback,
                        completedStrokes = if (selectionChanged) 0 else shared.completedStrokes,
                        wrongOrderCount = if (selectionChanged) 0 else ui.wrongOrderCount,
                        contextualMistakes = if (selectionChanged) 0 else ui.contextualMistakes,
                        // Spec 11 §3.2: ruby starts ON for a Stage 1 item and OFF
                        // once mastery has faded it; the `あ` pill explains why.
                        furiganaEnabled = if (selectionChanged) {
                            (shared.selectedItem?.masteryStage?.level ?: 1) < 2
                        } else {
                            ui.furiganaEnabled
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            holder.effects.collect { effect ->
                when (effect) {
                    is TheRipEffect.ItemOpened -> _uiState.update {
                        it.copy(currentItemId = effect.itemId)
                    }

                    is TheRipEffect.ReviewRecorded -> _uiState.update {
                        it.copy(
                            strokeFeedback = "レビュー記録 · 定着ていど ${effect.quality}"
                        )
                    }

                    is TheRipEffect.ShowError -> _uiState.update {
                        it.copy(strokeFeedback = effect.message)
                    }
                }
            }
        }
        holder.refreshQueue()
    }

    fun onEvent(event: RipUiEvent) {
        when (event) {
            is RipUiEvent.SelectMode -> holder.selectMode(
                if (event.mode == RipMode.DueQueue) TheRipMode.DUE_QUEUE else TheRipMode.ANYTIME_LAB
            )

            is RipUiEvent.SelectTab -> holder.selectTab(
                if (event.tab == RipTab.StrokeDrawer) TheRipTab.STROKE_DRAWER else TheRipTab.HIRAGANIZATION
            )

            is RipUiEvent.SearchChanged -> _uiState.update {
                it.copy(searchQuery = event.query)
            }

            is RipUiEvent.SelectItem -> openItem(event.itemId)

            is RipUiEvent.SubmitStroke -> {
                val shared = holder.currentState
                holder.onStrokeCompleted(
                    strokeIndex = shared.completedStrokes,
                    totalStrokes = shared.totalStrokes.coerceAtLeast(1),
                    wrongOrderCount = _uiState.value.wrongOrderCount
                )
                _uiState.update {
                    it.copy(
                        strokeFeedback = if (event.points.size >= 2) {
                            "一画記録した。ていねいにくりかえせば、習熟段階がすすむ。"
                        } else {
                            "琥珀色の丸からはじめて、ひと筆をなぞりきって。"
                        }
                    )
                }
            }

            RipUiEvent.StrokeOrderRejected -> _uiState.update {
                it.copy(
                    wrongOrderCount = it.wrongOrderCount + 1,
                    strokeFeedback = "はっけい順がちがう。琥珀色の丸から はじめよう。"
                )
            }

            is RipUiEvent.SelectReadingTile -> _uiState.update {
                it.copy(
                    assembledReading = it.assembledReading + event.tile,
                    readingSolved = null
                )
            }

            RipUiEvent.ClearReading -> _uiState.update {
                it.copy(assembledReading = emptyList(), readingSolved = null)
            }

            RipUiEvent.CheckReading -> _uiState.update { state ->
                val item = state.currentItem ?: return@update state
                val isCorrect = state.assembledReading.joinToString("") == item.correctReading
                state.copy(
                    readingSolved = isCorrect,
                    contextualMistakes = if (isCorrect) state.contextualMistakes else state.contextualMistakes + 1,
                )
            }

            is RipUiEvent.SelectMeaning -> {
                _uiState.update { state ->
                    val item = state.currentItem ?: return@update state
                    val isCorrect = event.option == item.correctMeaning
                    state.copy(
                        meaningSolved = isCorrect,
                        contextualMistakes = if (isCorrect) state.contextualMistakes else state.contextualMistakes + 1,
                    )
                }
                val solved = _uiState.value.meaningSolved == true
                if (solved && !reviewRecorded) {
                    reviewRecorded = true
                    holder.completeReview(
                        readingSolved = _uiState.value.readingSolved,
                        meaningSolved = true,
                        wrongOrderCount = _uiState.value.wrongOrderCount + _uiState.value.contextualMistakes,
                    )
                }
            }

            RipUiEvent.NextItem -> {
                val items = _uiState.value.labItems
                if (items.isEmpty()) return
                val index = items.indexOfFirst { it.itemId == _uiState.value.currentItemId }
                val next = items[(index + 1).mod(items.size)]
                openItem(next.itemId)
            }

            RipUiEvent.OpenAnatomy -> _uiState.update { it.copy(showAnatomy = true) }
            RipUiEvent.CloseAnatomy -> _uiState.update { it.copy(showAnatomy = false) }

            RipUiEvent.ToggleEnglish -> {
                val opening = !_uiState.value.englishVisible
                if (opening && !holder.currentState.hintUsed) {
                    holder.toggleHint()
                }
                _uiState.update { it.copy(englishVisible = opening) }
            }

            RipUiEvent.ToggleFurigana -> {
                val reveal = !_uiState.value.furiganaEnabled
                // Revealing ruby that mastery has faded counts as a hint (spec 11 §3).
                if (reveal && (holder.currentState.selectedItem?.masteryStage?.level ?: 1) >= 2) {
                    if (!holder.currentState.hintUsed) holder.toggleHint()
                }
                _uiState.update { it.copy(furiganaEnabled = reveal) }
            }
        }
    }

    /** Normalise and deep-link an item id (e.g. `lex-1201` -> `lex:1201`). */
    fun selectInitialItem(itemId: String?) {
        val normalized = ItemIdNormalizer.normalize(itemId) ?: return
        if (normalized == _uiState.value.currentItemId && holder.currentState.selectedItem != null) return
        openItem(normalized)
    }

    private fun openItem(itemId: String) {
        val normalized = ItemIdNormalizer.normalize(itemId) ?: return
        _uiState.update {
            it.copy(
                currentItemId = normalized,
                strokeFeedback = null,
                completedStrokes = 0,
                wrongOrderCount = 0,
                contextualMistakes = 0,
                assembledReading = emptyList(),
                readingSolved = null,
                meaningSolved = null
            )
        }
        reviewRecorded = false
        holder.openItem(normalized)
    }
}

// ---------------------------------------------------------------------------
// shared -> UI projection
// ---------------------------------------------------------------------------

private fun TheRipState.toRipItems(): List<RipItem> {
    val merged = LinkedHashMap<String, TheRipReviewItem>()
    queue.forEach { merged[it.itemId] = it }
    selectedItem?.let { merged[it.itemId] = it }
    return merged.values.map { it.toRipItem() }
}

private fun TheRipReviewItem.toRipItem(): RipItem {
    val safeReading = reading?.takeIf { it.isNotBlank() }
    val safeGloss = gloss?.takeIf { it.isNotBlank() }
    val markup = rubyMarkup(literal, safeReading)
    return RipItem(
        itemId = itemId,
        glyph = literal,
        reading = safeReading ?: literal,
        gloss = safeGloss ?: "",
        stage = masteryStage.level,
        stratum = if (literal.firstOrNull()?.isKanji() == true) {
            LexicalStratum.Kango
        } else {
            LexicalStratum.Wago
        },
        clipMarkup = markup,
        targetMarkup = markup,
        readingTiles = readingOptions.ifEmpty { listOf(safeReading ?: literal) },
        correctReading = safeReading ?: literal,
        meaningOptions = meaningOptions.ifEmpty {
            listOf(safeGloss ?: "このことばの意味は、まだ台帳にない。")
        },
        correctMeaning = correctMeaning ?: safeGloss ?: "このことばの意味は、まだ台帳にない。",
        radicals = emptyList(),
        pitchStep = 1,
        pitchTotal = 1,
        funFactNote = null,
        strokePaths = strokePathsFromJson(strokePathsJson)
    )
}

private fun rubyMarkup(surface: String, reading: String?): String =
    if (reading.isNullOrBlank() || reading == surface) surface else "[$surface|$reading]"

private fun Char.isKanji(): Boolean = this in '\u4E00'..'\u9FFF'

/** Curated demo clippings; replaced by `newspaper_blocks` rows in M5. */
val RipSamples: List<RipItem> = listOf(
    RipItem(
        itemId = "lex-1201",
        glyph = "活気",
        reading = "かっき",
        gloss = "liveliness; bustle",
        stage = 2,
        stratum = LexicalStratum.Kango,
        clipMarkup = "[祭|まつ]りの[会場|かいじょう]は[活気|かっき]に[満|み]ちていた。" +
            "[屋台|やたい]の[声|こえ]が[通|とお]りに[響|ひび]く。",
        targetMarkup = "[活気|かっき]",
        readingTiles = listOf("かっき", "いきいき", "かつき", "かき"),
        correctReading = "かっき",
        meaningOptions = listOf(
            "liveliness of a crowded place",
            "the smell of grilled food",
            "a formal opening ceremony"
        ),
        correctMeaning = "liveliness of a crowded place",
        radicals = listOf(
            RadicalPart("氵", "water"),
            RadicalPart("舌", "tongue")
        ),
        pitchStep = 1,
        pitchTotal = 3,
        funFactNote = "活 carries the water radical but describes energy, not liquid — " +
            "think of a river that never stops moving.",
        strokePaths = emptyList()
    ),
    RipItem(
        itemId = "lex-0455",
        glyph = "梅雨",
        reading = "つゆ",
        gloss = "the rainy season",
        stage = 1,
        stratum = LexicalStratum.Wago,
        clipMarkup = "[梅雨|つゆ]の[間|あいだ]、[傘|かさ]を[忘|わす]れて[駅|えき]まで[走|はし]った。",
        targetMarkup = "[梅雨|つゆ]",
        readingTiles = listOf("つゆ", "ばいう", "うめあめ", "つい"),
        correctReading = "つゆ",
        meaningOptions = listOf(
            "the early-summer rainy season",
            "a type of plum jam",
            "the first snow of winter"
        ),
        correctMeaning = "the early-summer rainy season",
        radicals = listOf(
            RadicalPart("木", "tree"),
            RadicalPart("毎", "every")
        ),
        pitchStep = 2,
        pitchTotal = 2,
        funFactNote = "The kanji literally read 'plum + rain'; the reading つゆ is a " +
            "native Japanese word that ignores both kanji sounds.",
        strokePaths = emptyList()
    ),
    RipItem(
        itemId = "lex-2310",
        glyph = "約束",
        reading = "やくそく",
        gloss = "a promise; an appointment",
        stage = 3,
        stratum = LexicalStratum.Kango,
        clipMarkup = "[友人|ゆうじん]との[約束|やくそく]を[守|まも]るために、[早|はや]めに[家|いえ]を[出|で]た。",
        targetMarkup = "[約束|やくそく]",
        readingTiles = listOf("やくそく", "やくめ", "やっそく", "やくぞく"),
        correctReading = "やくそく",
        meaningOptions = listOf(
            "a promise kept between people",
            "a written contract at work",
            "a scheduled train departure"
        ),
        correctMeaning = "a promise kept between people",
        radicals = listOf(
            RadicalPart("糸", "thread"),
            RadicalPart("勺", "ladle")
        ),
        pitchStep = 2,
        pitchTotal = 4,
        funFactNote = "Promise as a tied thread: the silk radical 糸 appears in both " +
            "characters of many binding words.",
        strokePaths = emptyList()
    )
)
