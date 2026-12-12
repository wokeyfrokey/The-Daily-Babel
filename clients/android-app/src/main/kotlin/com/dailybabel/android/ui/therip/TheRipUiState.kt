package com.dailybabel.android.ui.therip

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.dailybabel.android.ui.components.LexicalStratum
import com.dailybabel.android.ui.components.RadicalPart
import com.dailybabel.android.ui.components.StrokePath
import com.dailybabel.android.ui.components.StrokePoint
import com.dailybabel.android.ui.components.WordAnatomy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.sin

/** Where the RIP drawer pulls its work from (spec 03 §3, Loop 2). */
enum class RipMode(val label: String) {
    DueQueue("Due queue"),
    OfflineLab("Offline lab")
}

/** The two halves of the RIP interaction. */
enum class RipTab(val label: String) {
    StrokeDrawer("Stroke drawer"),
    Contextual("Contextual reading")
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
            LexicalStratum.Wago -> "kun-yomi stem"
            LexicalStratum.Kango -> "on-yomi stem"
            LexicalStratum.Gairaigo -> "katakana stem"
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
    val labItems: List<RipItem> = RipSamples,
    val currentItemId: String = "",
    val searchQuery: String = "",
    val strokeFeedback: String? = null,
    val assembledReading: List<String> = emptyList(),
    val readingSolved: Boolean? = null,
    val meaningSolved: Boolean? = null,
    val showAnatomy: Boolean = false,
    val furiganaEnabled: Boolean = true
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
    data class SelectReadingTile(val tile: String) : RipUiEvent
    data object CheckReading : RipUiEvent
    data object ClearReading : RipUiEvent
    data class SelectMeaning(val option: String) : RipUiEvent
    data object NextItem : RipUiEvent
    data object OpenAnatomy : RipUiEvent
    data object CloseAnatomy : RipUiEvent
}

/**
 * THE RIP ViewModel. Holds only presentation state: the queue item, the
 * assembled reading, and the meaning choice. Kumon quality caps are applied by
 * `DualTrackSm2Engine` in `shared/`, never here.
 */
class TheRipViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(RipUiState())
    val uiState: StateFlow<RipUiState> = _uiState.asStateFlow()

    fun onEvent(event: RipUiEvent) {
        when (event) {
            is RipUiEvent.SelectMode -> _uiState.update {
                it.copy(mode = event.mode, searchQuery = "")
            }

            is RipUiEvent.SelectTab -> _uiState.update {
                it.copy(tab = event.tab)
            }

            is RipUiEvent.SearchChanged -> _uiState.update {
                it.copy(searchQuery = event.query)
            }

            is RipUiEvent.SelectItem -> _uiState.update {
                if (it.labItems.none { item -> item.itemId == event.itemId }) {
                    return@update it
                }
                it.copy(
                    currentItemId = event.itemId,
                    strokeFeedback = null,
                    assembledReading = emptyList(),
                    readingSolved = null,
                    meaningSolved = null
                )
            }

            is RipUiEvent.SubmitStroke -> _uiState.update {
                it.copy(
                    strokeFeedback = if (event.points.size >= 2) {
                        "Stroke logged. Clean repeats advance the Kumon stage."
                    } else {
                        "Start on the amber circle and trace the full stroke."
                    }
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
                state.copy(
                    readingSolved = state.assembledReading.joinToString("") == item.correctReading
                )
            }

            is RipUiEvent.SelectMeaning -> _uiState.update { state ->
                val item = state.currentItem ?: return@update state
                state.copy(meaningSolved = event.option == item.correctMeaning)
            }

            RipUiEvent.NextItem -> _uiState.update { state ->
                if (state.labItems.isEmpty()) return@update state
                val index = state.labItems.indexOfFirst { item -> item.itemId == state.currentItemId }
                val next = state.labItems[(index + 1).mod(state.labItems.size)]
                state.copy(
                    currentItemId = next.itemId,
                    assembledReading = emptyList(),
                    readingSolved = null,
                    meaningSolved = null,
                    strokeFeedback = null,
                    showAnatomy = false
                )
            }

            RipUiEvent.OpenAnatomy -> _uiState.update { it.copy(showAnatomy = true) }
            RipUiEvent.CloseAnatomy -> _uiState.update { it.copy(showAnatomy = false) }
        }
    }

    fun selectInitialItem(itemId: String?) {
        if (itemId.isNullOrBlank()) return
        val exists = _uiState.value.labItems.any { it.itemId == itemId }
        if (exists && itemId != _uiState.value.currentItemId) {
            onEvent(RipUiEvent.SelectItem(itemId))
        }
    }
}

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
        strokePaths = ripSampleStrokes()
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
        strokePaths = ripSampleStrokes()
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
        strokePaths = ripSampleStrokes()
    )
)

private fun ripSampleStrokes(): List<StrokePath> {
    return (0 until 3).map { index ->
        val startX = 0.2f + index * 0.16f
        val points = (0..8).map { step ->
            val t = step / 8f
            StrokePoint(
                x = (startX + t * 0.3f + 0.04f * sin((t * PI).toFloat())).coerceIn(0.05f, 0.95f),
                y = (0.2f + index * 0.05f + t * 0.6f).coerceIn(0.05f, 0.95f)
            )
        }
        StrokePath(points = points, order = index + 1)
    }
}
