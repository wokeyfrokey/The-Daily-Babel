package com.dailybabel.shared.presentation.script

import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.model.ScriptCharacter
import com.dailybabel.shared.domain.stroke.CircleDragValidator
import com.dailybabel.shared.domain.stroke.NormalizedPoint
import com.dailybabel.shared.domain.stroke.StrokeFeedback
import com.dailybabel.shared.domain.stroke.StrokeSession
import com.dailybabel.shared.domain.stroke.StrokeValidator
import com.dailybabel.shared.domain.stroke.SvgPathSampler
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope

/**
 * Loop 1 StateHolder: gojūon grid + Circle-Drag stroke practice.
 *
 * The stroke engine is injected as a [StrokeValidator] so the Stage-3 freehand
 * matcher can replace the default hitbox matcher without touching this class.
 */
class ScriptStateHolder(
    private val catalog: ScriptCatalogStore,
    private val strokeValidator: StrokeValidator = CircleDragValidator(),
    scope: CoroutineScope,
) : BaseStateHolder<ScriptState, ScriptEffect>(scope, ScriptState()) {

    private val cache = mutableMapOf<String, ScriptCharacter>()
    private var session: StrokeSession? = null

    fun load(tab: ScriptTab = currentState.tab) {
        updateState { it.copy(tab = tab, isLoading = true, errorMessage = null) }
        launch {
            runCatching { catalog.characters(tab.scriptType) }
                .onSuccess { characters ->
                    cache.clear()
                    characters.forEach { cache[it.literal] = it }
                    val rows = characters
                        .groupBy { kanaRow(it.literal, it.scriptType) }
                        .toSortedMap(Comparator { a, b -> rowOrder(a) - rowOrder(b) })
                        .mapValues { (_, values) ->
                            values.sortedBy { it.literal }
                                .map {
                                    ScriptCharacterTile(
                                        literal = it.literal,
                                        row = kanaRow(it.literal, it.scriptType),
                                        strokeCount = it.acceptedStrokeCount,
                                    )
                                }
                        }
                    updateState { it.copy(isLoading = false, rows = rows) }
                }
                .onFailure { error ->
                    updateState {
                        it.copy(isLoading = false, errorMessage = error.message ?: "Unable to load kana")
                    }
                    emitEffect(ScriptEffect.ShowToast(error.message ?: "Unable to load kana"))
                }
        }
    }

    fun selectMode(mode: ScriptLabMode) {
        updateState { it.copy(mode = mode) }
    }

    /**
     * Load both syllabaries in one pass and expose the merged gojūon grid.
     *
     * The Script Lab renders hiragana **and** katakana side by side, so a single
     * `load(tab)` would leave half the 92-cell inventory empty. Cache is filled
     * for every character so a later [selectCharacter] never round-trips to disk.
     */
    fun loadAll(tabs: List<ScriptTab> = ScriptTab.entries) {
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching {
                tabs.flatMap { tab -> catalog.characters(tab.scriptType) }
            }.onSuccess { characters ->
                cache.clear()
                characters.forEach { cache[it.literal] = it }
                val rows = characters
                    .groupBy { kanaRow(it.literal, it.scriptType) }
                    .toSortedMap(Comparator { a, b -> rowOrder(a) - rowOrder(b) })
                    .mapValues { (_, values) ->
                        values.sortedBy { it.literal }
                            .map {
                                ScriptCharacterTile(
                                    literal = it.literal,
                                    row = kanaRow(it.literal, it.scriptType),
                                    strokeCount = it.acceptedStrokeCount,
                                )
                            }
                    }
                updateState { it.copy(isLoading = false, rows = rows) }
            }.onFailure { error ->
                updateState {
                    it.copy(isLoading = false, errorMessage = error.message ?: "Unable to load kana")
                }
                emitEffect(ScriptEffect.ShowToast(error.message ?: "Unable to load kana"))
            }
        }
    }

    fun selectCharacter(literal: String) {
        val character = cache[literal]
        if (character == null) {
            launch {
                loadCharacter(literal)
            }
            return
        }
        activate(character)
    }

    fun resetStrokes() {
        val literal = currentState.selectedLiteral ?: return
        val character = cache[literal] ?: return
        activate(character)
    }

    /** Route a normalized touch from the canvas into the stroke session. */
    fun onTouch(x: Float, y: Float): StrokeFeedback? {
        val active = session ?: return null
        val wasComplete = active.isComplete
        val feedback = active.onTouch(NormalizedPoint(x, y))
        if (feedback is StrokeFeedback.WrongOrder) {
            emitEffect(ScriptEffect.StrokeRejected("Wrong stroke order — start with stroke 1."))
        }
        updateState {
            it.copy(
                completedStrokes = active.highestCompletedStroke + 1,
                wrongOrderCount = active.wrongOrderCount,
                isCurrentStrokeComplete = active.isComplete,
            )
        }
        // Guard on `wasComplete`: a completed canvas keeps receiving gesture
        // samples, and mastery must not be re-announced on every trailing touch.
        if (feedback is StrokeFeedback.SessionComplete && !wasComplete) {
            emitEffect(ScriptEffect.CharacterMastered(currentState.selectedLiteral ?: ""))
        }
        return feedback
    }

    /** Current stroke session, for the canvas to render ghost paths. */
    fun strokeSession(): StrokeSession? = session

    private suspend fun loadCharacter(literal: String) {
        runCatching { catalog.character(literal) }
            .onSuccess { character ->
                if (character == null) {
                    emitEffect(ScriptEffect.ShowToast("Character '$literal' is not in the pack."))
                } else {
                    cache[literal] = character
                    activate(character)
                }
            }
            .onFailure { error ->
                emitEffect(ScriptEffect.ShowToast(error.message ?: "Unable to load character"))
            }
    }

    private fun activate(character: ScriptCharacter) {
        val strokes = SvgPathSampler.sampleStrokesJson(character.strokePathsJson)
        session = if (strokes.isEmpty()) {
            null
        } else {
            strokeValidator.createSession(strokes)
        }
        updateState {
            it.copy(
                selectedLiteral = character.literal,
                selectedStrokePathsJson = character.strokePathsJson,
                totalStrokes = strokes.size,
                completedStrokes = 0,
                wrongOrderCount = 0,
                isCurrentStrokeComplete = strokes.isEmpty(),
                errorMessage = null,
            )
        }
    }

    private companion object {
        private val HIRAGANA_ROWS = listOf(
            "あ行" to 0x3042..0x304A,
            "か行" to 0x304B..0x3053,
            "さ行" to 0x3055..0x305D,
            "た行" to 0x305F..0x3068,
            "な行" to 0x306A..0x306E,
            "は行" to 0x306F..0x307D,
            "ま行" to 0x307E..0x3082,
            "や行" to 0x3083..0x308A,
            "ら行" to 0x3089..0x308D,
            "わ行" to 0x308E..0x3093,
        )

        val ROW_ORDER: Map<String, Int> = HIRAGANA_ROWS
            .mapIndexed { index, pair -> pair.first to index }
            .toMap()

        fun rowOrder(row: String): Int = ROW_ORDER[row] ?: ROW_ORDER.size

        fun kanaRow(literal: String, scriptType: String): String {
            if (literal.isEmpty()) return "その他"
            if (scriptType == "kanji" || scriptType == "hanzi") return literal
            val code = literal[0].code
            val hiraganaCode = if (scriptType == "katakana") code - 0x60 else code
            return HIRAGANA_ROWS.firstOrNull { hiraganaCode in it.second }?.first ?: "その他"
        }
    }
}
