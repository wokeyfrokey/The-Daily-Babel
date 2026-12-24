@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import com.dailybabel.android.ui.components.FuriganaMarkup
import com.dailybabel.android.ui.components.LocalBlankedTarget
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.LocalFuriganaVisible
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.RubySegment
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.TypewriterTextSlot
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.MinigameKind
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.data.model.TextSpan
import kotlin.math.PI
import kotlin.math.sin

/**
 * Unopinionated, token-driven Skeleton UI slots for all 6 newspaper minigames.
 *
 * Every slot consumes `BabelTheme` / `BabelMotion` tokens exclusively so styling,
 * spacing, colors, and animations can be swapped directly from Figma MCP without
 * touching minigame state or validation logic.
 */

/** Figma Slot 1: Eyebrow label, solved/in-progress badge, and hairline rule. */
@Composable
fun SlotHeader(
    kind: MinigameKind,
    solved: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = kind.label,
                style = BabelTheme.typography.boardMeta,
                color = BabelTheme.colors.inkSecondary,
                modifier = Modifier.weight(1f),
            )
            if (solved) {
                StampOverlaySlot(
                    isVisible = true,
                    labelJa = "校了",
                    labelEn = "DONE",
                    hapticOnStamp = true,
                )
            } else {
                BabelBadge(text = "掲載", tone = BabelBadgeTone.Hint)
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        BabelDivider()
    }
}

/** Figma Slot 2: Task framing prompt (Japanese-first). */
@Composable
fun SlotPrompt(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = BabelTheme.typography.microDiagnostic,
) {
    TypewriterTextSlot(
        text = text,
        style = style,
        color = BabelTheme.colors.inkSecondary,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Figma Slot 3: Primary interactive workspace / reading canvas.
 *
 * Includes a token-driven horizontal wobble hook ([shakeKey] > 0) backed by
 * [BabelTheme.motion.errorReject] and [BabelTheme.motion.errorShakeAmplitude].
 */
@Composable
fun SlotCanvas(
    modifier: Modifier = Modifier,
    shakeKey: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shakeProgress = remember { Animatable(0f) }
    val rejectSpec = BabelTheme.motion.errorReject
    val amplitude = BabelTheme.motion.errorShakeAmplitude

    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            shakeProgress.snapTo(0f)
            shakeProgress.animateTo(1f, animationSpec = rejectSpec)
        }
    }

    val translation = if (shakeKey > 0 && shakeProgress.value < 1f) {
        val p = shakeProgress.value
        (sin(p * 4f * PI).toFloat()) * amplitude * (1f - p)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = translation },
        content = content,
    )
}

/** Figma Slot 4: Choice / tile tray container. */
@Composable
fun SlotTray(
    modifier: Modifier = Modifier,
    label: String? = null,
    /** Secondary English tray gloss, only painted while `LocalEnglishVisible`. */
    glossEn: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = BabelTheme.typography.boardMeta,
                color = BabelTheme.colors.inkSecondary,
            )
            if (glossEn.isNotBlank() && LocalEnglishVisible.current) {
                Text(
                    text = glossEn,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
        }
        content()
    }
}

/**
 * Figma `DropZonePair`: two labelled sorting zones split evenly across the
 * board width (single-line `boardMeta` chrome labels, safe at 360dp).
 */
@Composable
fun DropZonePair(
    leftLabel: String,
    rightLabel: String,
    modifier: Modifier = Modifier,
    leftMismatched: Boolean = false,
    rightMismatched: Boolean = false,
    leftContent: @Composable ColumnScope.() -> Unit,
    rightContent: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
    ) {
        DropZone(
            label = leftLabel,
            mismatched = leftMismatched,
            modifier = Modifier.weight(1f),
            content = leftContent,
        )
        DropZone(
            label = rightLabel,
            mismatched = rightMismatched,
            modifier = Modifier.weight(1f),
            content = rightContent,
        )
    }
}

/** One recessed paper zone of a [DropZonePair] with a `boardMeta` chrome label. */
@Composable
private fun DropZone(
    label: String,
    mismatched: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.socketEdgeKit(active = false, mismatched = mismatched, notches = true),
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperRecessed,
    ) {
        Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
            // Figma letterpress chrome: uppercase single-line label with a
            // one-pixel ghost offset, then socket notches on both side rails.
            Box {
                Text(
                    text = label.uppercase(),
                    style = BabelTheme.typography.boardMeta,
                    color = BabelTheme.colors.inkHairline,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.offset(
                        x = BabelTheme.spacing.labelShadowOffset,
                        y = BabelTheme.spacing.labelShadowOffset,
                    ),
                )
                Text(
                    text = label.uppercase(),
                    style = BabelTheme.typography.boardMeta,
                    color = if (mismatched) {
                        BabelTheme.colors.redPenAccent
                    } else {
                        BabelTheme.colors.inkSecondary
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            content()
        }
    }
}

/**
 * Figma `SocketEdgeKit`: dashed hairline edge treatment for empty sockets and
 * sorting zones. [active] paints the brand-orange edge on the hinted slot;
 * [mismatched] switches the rule to red pen.
 */
@Composable
fun Modifier.socketEdgeKit(
    active: Boolean = false,
    mismatched: Boolean = false,
    dashed: Boolean = true,
    notches: Boolean = false,
): Modifier {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val edge = when {
        mismatched -> colors.redPenAccent
        active -> colors.brandOrange500
        else -> colors.ruleHairline
    }
    return this.drawBehind {
        val stroke = spacing.hairlineRule.toPx().coerceAtLeast(1f)
        drawRect(
            color = edge,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(
                width = stroke,
                pathEffect = if (dashed) {
                    PathEffect.dashPathEffect(
                        floatArrayOf(stroke * 4f, stroke * 3f),
                    )
                } else {
                    null
                },
            ),
        )
        if (notches) {
            // Figma printing-socket edge: half-circle cut-outs at the vertical
            // midpoints of both side rails so tiles read as "held" by the socket.
            val notch = spacing.socketNotchRadius.toPx()
            listOf(Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f)).forEach { center ->
                drawCircle(
                    color = colors.paperBase,
                    radius = notch,
                    center = center,
                )
                drawCircle(
                    color = edge,
                    radius = notch,
                    center = center,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

/** Figma Slot 5: Inline validation or attachment diagnostic feedback. */
@Composable
fun SlotFeedback(
    text: String,
    correct: Boolean,
    modifier: Modifier = Modifier,
    detailText: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        TypewriterTextSlot(
            text = text,
            style = BabelTheme.typography.microDiagnostic,
            color = if (correct) BabelTheme.colors.stampGreen else BabelTheme.colors.redPenAccent,
        )
        if (!detailText.isNullOrBlank()) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = detailText,
                style = BabelTheme.typography.microDiagnostic,
                color = if (correct) BabelTheme.colors.stampGreen else BabelTheme.colors.inkSecondary,
                modifier = Modifier.printedTextInk(),
            )
        }
    }
}

/** Figma Slot 6: Bottom action bar (Check / Reset / Continue / Inspect). */
@Composable
fun SlotActions(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Figma Slot 7 (Headline Press): POS / stem / socket metadata reveal on tile tap. */
@Composable
fun SlotWordAnatomy(
    surface: String,
    reading: String,
    posLabel: String,
    socketLabel: String,
    modifier: Modifier = Modifier,
    attachmentHint: String? = null,
    /** Per-tile English gloss; empty until the shared payload carries one (UI-N5-04). */
    glossEn: String = "",
    /** Sentence-level fallback gloss shown under `In this sentence:` instead. */
    sentenceGloss: String = "",
) {
    val englishVisible = LocalEnglishVisible.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
        border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.inkHairline),
    ) {
        // Figma: fixed-height anatomy panel — reveals never resize the tray
        // beneath them; overflow scrolls inside the panel.
        Column(
            modifier = Modifier
                .height(BabelTheme.spacing.anatomyPanelHeight)
                .verticalScroll(rememberScrollState())
                .padding(BabelTheme.spacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = (if (reading.isNotBlank() && reading != surface) {
                        "$surface（$reading）"
                    } else {
                        surface
                    }) + if (englishVisible && glossEn.isNotBlank()) " — $glossEn" else "",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary,
                )
                BabelBadge(text = posLabel, tone = BabelBadgeTone.Section)
            }
            if (englishVisible && glossEn.isBlank() && sentenceGloss.isNotBlank()) {
                // No per-tile gloss in the data yet: show the sentence-level
                // English under an explicit label instead of inventing one.
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "In this sentence: $sentenceGloss",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = socketLabel,
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
            if (!attachmentHint.isNullOrBlank()) {
                Text(
                    text = attachmentHint,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.hintAmber,
                )
            }
        }
    }
}

/** Figma Slot 8 (Kanji Magnifier): Tap-to-focus radical/semantic clue. */
@Composable
fun SlotClue(
    clueText: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    promptLabel: String = "Tap the jukugo to peek at the clue",
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Text(
            text = promptLabel,
            style = BabelTheme.typography.boardMeta,
            color = BabelTheme.colors.inkSecondary,
        )
        if (expanded && clueText.isNotBlank()) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = BabelTheme.shapes.card,
                color = BabelTheme.colors.paperSubtle,
                border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.hintAmber),
            ) {
                Text(
                    text = clueText,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkPrimary,
                    modifier = Modifier.padding(BabelTheme.spacing.sm),
                )
            }
        }
    }
}

/** Figma Slot 9 (Reference Linker): Backward-looking directional cue slot. */
@Composable
fun SlotDirectionalCue(
    cueText: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
        border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.inkHairline),
    ) {
        Text(
            text = cueText,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary,
            modifier = Modifier.padding(BabelTheme.spacing.sm),
        )
    }
}

/** Inline span treatment for [HighlightedRubyText]. */
enum class InlineHighlightKind {
    /** Single `BabelTheme` highlight token (used for target words / clues). */
    Accent,
    /** Inline red squiggle underline (used for Fact-Checker's Red Pen). */
    RedSquiggle,
}

private sealed interface HighlightUnit {
    data class Word(val text: String, val highlighted: Boolean) : HighlightUnit
    data class Space(val text: String) : HighlightUnit
    data class Ruby(val base: String, val reading: String, val highlighted: Boolean) : HighlightUnit
}

/**
 * Token-driven ruby text renderer that highlights one inline span (by [targetSpan]
 * or [targetSurface]) without decorative boxes. Preserves `LocalFuriganaVisible`
 * and `LocalBlankedTarget`.
 */
@Composable
fun HighlightedRubyText(
    markup: String,
    targetSurface: String,
    highlightKind: InlineHighlightKind,
    modifier: Modifier = Modifier,
    targetSpan: TextSpan? = null,
    preferLastMatch: Boolean = false,
    policy: RubyPolicy = RubyPolicy.All,
    baseStyle: TextStyle = BabelTheme.typography.articleBody,
) {
    val furiganaVisible = LocalFuriganaVisible.current
    val blankTarget = LocalBlankedTarget.current
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val rubyStyle = BabelTheme.typography.furiganaRuby

    val units = remember(
        markup,
        targetSurface,
        targetSpan,
        preferLastMatch,
        policy,
        furiganaVisible,
        blankTarget,
    ) {
        buildHighlightedUnits(
            markup = markup,
            targetSurface = targetSurface,
            targetSpan = targetSpan,
            preferLastMatch = preferLastMatch,
            policy = if (furiganaVisible) policy else RubyPolicy.None,
            blankTarget = blankTarget,
        )
    }

    FlowRow(modifier = modifier) {
        units.forEach { unit ->
            when (unit) {
                is HighlightUnit.Space -> Spacer(Modifier.width(spacing.xs))
                is HighlightUnit.Word -> Text(
                    text = unit.text,
                    style = baseStyle,
                    color = when {
                        !unit.highlighted -> colors.inkPrimary
                        highlightKind == InlineHighlightKind.RedSquiggle -> colors.redPenAccent
                        else -> colors.hintAmber
                    },
                    modifier = if (unit.highlighted) {
                        Modifier.inlineMark(highlightKind, colors, spacing)
                    } else {
                        Modifier
                    },
                )
                is HighlightUnit.Ruby -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = unit.reading,
                        style = rubyStyle,
                        color = colors.inkSecondary,
                        maxLines = 1,
                    )
                    Text(
                        text = unit.base,
                        style = baseStyle,
                        color = when {
                            !unit.highlighted -> colors.inkPrimary
                            highlightKind == InlineHighlightKind.RedSquiggle -> colors.redPenAccent
                            else -> colors.hintAmber
                        },
                        maxLines = 1,
                        modifier = if (unit.highlighted) {
                            Modifier.inlineMark(highlightKind, colors, spacing)
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

private fun Modifier.inlineMark(
    kind: InlineHighlightKind,
    colors: com.dailybabel.android.ui.theme.BabelColors,
    spacing: com.dailybabel.android.ui.theme.BabelSpacing,
): Modifier = drawBehind {
    when (kind) {
        InlineHighlightKind.Accent -> {
            val stroke = spacing.activeSocket.toPx()
            val y = size.height - stroke / 2f
            drawLine(
                color = colors.hintAmber,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
            )
        }
        InlineHighlightKind.RedSquiggle -> {
            val stroke = spacing.hairline.toPx().coerceAtLeast(1f)
            val amp = (spacing.xs.toPx() * 0.45f).coerceAtLeast(1f)
            val step = spacing.xs.toPx().coerceAtLeast(2f)
            val baseY = size.height - amp
            val path = Path().apply {
                moveTo(0f, baseY)
                var x = 0f
                var up = true
                while (x < size.width) {
                    val nextX = (x + step).coerceAtMost(size.width)
                    val peakY = if (up) baseY - amp else baseY + amp
                    lineTo(nextX, peakY)
                    x = nextX
                    up = !up
                }
            }
            drawPath(
                path = path,
                color = colors.redPenAccent,
                style = Stroke(
                    width = stroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

private fun buildHighlightedUnits(
    markup: String,
    targetSurface: String,
    targetSpan: TextSpan?,
    preferLastMatch: Boolean,
    policy: RubyPolicy,
    blankTarget: String?,
): List<HighlightUnit> {
    val segments = FuriganaMarkup.parse(markup)
    val stripped = buildString {
        segments.forEach { seg ->
            when (seg) {
                is RubySegment.Plain -> append(seg.text)
                is RubySegment.Annotated -> append(seg.base)
            }
        }
    }
    val highlightRange = resolveHighlightRange(stripped, targetSurface, targetSpan, preferLastMatch)
    val seenBases = mutableMapOf<String, Int>()
    val units = mutableListOf<HighlightUnit>()
    var cursor = 0

    segments.forEach { segment ->
        when (segment) {
            is RubySegment.Plain -> {
                val buffer = StringBuilder()
                var bufferStart = cursor

                fun flushBuffer() {
                    if (buffer.isNotEmpty()) {
                        val end = bufferStart + buffer.length
                        units += HighlightUnit.Word(
                            text = buffer.toString(),
                            highlighted = overlaps(bufferStart, end, highlightRange),
                        )
                        buffer.clear()
                    }
                }

                segment.text.forEachIndexed { idx, char ->
                    val pos = cursor + idx
                    when {
                        char.isWhitespace() -> {
                            flushBuffer()
                            units += HighlightUnit.Space(char.toString())
                            bufferStart = pos + 1
                        }
                        isWrapUnitChar(char) -> {
                            flushBuffer()
                            units += HighlightUnit.Word(
                                text = char.toString(),
                                highlighted = overlaps(pos, pos + 1, highlightRange),
                            )
                            bufferStart = pos + 1
                        }
                        else -> {
                            if (buffer.isEmpty()) bufferStart = pos
                            buffer.append(char)
                        }
                    }
                }
                flushBuffer()
                cursor += segment.text.length
            }

            is RubySegment.Annotated -> {
                val segStart = cursor
                val segEnd = cursor + segment.base.length
                cursor = segEnd
                val highlighted = overlaps(segStart, segEnd, highlightRange)

                val seen = seenBases.getOrDefault(segment.base, 0)
                seenBases[segment.base] = seen + 1
                if (blankTarget != null && segment.base == blankTarget) {
                    units += HighlightUnit.Ruby(segment.base, "？", highlighted)
                    return@forEach
                }
                val showRuby = when (policy) {
                    RubyPolicy.All -> true
                    RubyPolicy.FirstOccurrence -> seen == 0
                    RubyPolicy.None -> false
                }
                if (showRuby) {
                    units += HighlightUnit.Ruby(segment.base, segment.reading, highlighted)
                } else {
                    units += HighlightUnit.Word(segment.base, highlighted)
                }
            }
        }
    }
    return units
}

private fun resolveHighlightRange(
    stripped: String,
    targetSurface: String,
    targetSpan: TextSpan?,
    preferLastMatch: Boolean,
): IntRange? {
    if (stripped.isEmpty()) return null
    if (targetSpan != null &&
        targetSpan.start >= 0 &&
        targetSpan.end > targetSpan.start &&
        targetSpan.end <= stripped.length
    ) {
        val expectedSurface = targetSpan.surface?.let(FuriganaMarkup::strip).orEmpty()
        if (expectedSurface.isEmpty() ||
            stripped.substring(targetSpan.start, targetSpan.end) == expectedSurface
        ) {
            return targetSpan.start until targetSpan.end
        }
    }
    val needle = FuriganaMarkup.strip(targetSurface).ifBlank {
        targetSpan?.surface?.let(FuriganaMarkup::strip).orEmpty()
    }
    if (needle.isNotBlank()) {
        val idx = if (preferLastMatch) stripped.lastIndexOf(needle) else stripped.indexOf(needle)
        if (idx >= 0) return idx until (idx + needle.length)
    }
    return null
}

private fun overlaps(start: Int, end: Int, range: IntRange?): Boolean {
    if (range == null || start >= end) return false
    return start <= range.last && (end - 1) >= range.first
}

private fun isWrapUnitChar(char: Char): Boolean {
    val code = char.code
    return code in 0x3040..0x30FF ||
        code in 0x3400..0x4DBF ||
        code in 0x4E00..0x9FFF ||
        code in 0xFF66..0xFF9D
}

/** Shared skeleton shell wrapping [SlotHeader] + minigame body inside [BabelCard]. */
@Composable
fun SkeletonMinigameCard(
    kind: MinigameKind,
    solved: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BabelCard(modifier = modifier.paperSheet(PaperElevationLevel.Elevated)) {
        SlotHeader(kind = kind, solved = solved)
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        content()
    }
}

/** `[活気|かっき]` -> `活気`: strip ruby annotations before speaking. */
internal fun String.rubyBaseText(): String =
    Regex("\\[([^|\\]]+)\\|[^\\]]+\\]").replace(this) { it.groupValues[1] }
