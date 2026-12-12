package com.dailybabel.shared.domain.stroke

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Pure-Kotlin KanjiVG path sampler (spec 02 §3).
 *
 * Android's `PathMeasure` is unavailable in `commonMain`, so stroke geometry is
 * re-implemented here:
 *  * supported commands: `M/m`, `L/l`, `H/h`, `V/v`, `C/c`, `S/s`, `Z/z`
 *  * cubic curves are flattened into [DEFAULT_SUBDIVISIONS]-step polylines
 *  * every point is normalized from the `0 0 109 109` viewBox into `0.0f..1.0f`
 */
object SvgPathSampler {

    /** KanjiVG viewBox edge length. */
    const val VIEW_BOX_SIZE: Float = 109f

    /** Flattening resolution per cubic Bézier segment. */
    const val DEFAULT_SUBDIVISIONS: Int = 12

    fun samplePathData(
        pathData: String,
        subdivisions: Int = DEFAULT_SUBDIVISIONS,
    ): List<NormalizedPoint> {
        require(subdivisions >= 1) { "subdivisions must be >= 1, was $subdivisions" }
        if (pathData.isBlank()) return emptyList()

        val tokens = tokenize(pathData)
        if (tokens.isEmpty()) return emptyList()

        val raw = ArrayList<FloatPoint>()
        var cursor = 0
        var command: Char? = null
        var current = FloatPoint(0f, 0f)
        var subpathStart = FloatPoint(0f, 0f)
        var previousCubicControl: FloatPoint? = null

        fun readNumber(): Float? {
            val number = tokens.getOrNull(cursor) as? PathToken.Number ?: return null
            cursor += 1
            return number.value
        }

        fun add(point: FloatPoint) {
            if (raw.lastOrNull() != point) raw += point
        }

        fun appendCubic(p0: FloatPoint, p1: FloatPoint, p2: FloatPoint, p3: FloatPoint) {
            for (step in 1..subdivisions) {
                val t = step.toFloat() / subdivisions
                val mt = 1f - t
                add(
                    FloatPoint(
                        x = mt * mt * mt * p0.x + 3f * mt * mt * t * p1.x +
                            3f * mt * t * t * p2.x + t * t * t * p3.x,
                        y = mt * mt * mt * p0.y + 3f * mt * mt * t * p1.y +
                            3f * mt * t * t * p2.y + t * t * t * p3.y,
                    ),
                )
            }
        }

        parse@ while (cursor < tokens.size) {
            val token = tokens[cursor]
            if (token is PathToken.Command) {
                command = token.value
                cursor += 1
                if (cursor >= tokens.size) break@parse
            }
            val active = command ?: break@parse

            when (active) {
                'M', 'm' -> {
                    val x = readNumber() ?: break@parse
                    val y = readNumber() ?: break@parse
                    val point = if (active == 'm') {
                        FloatPoint(current.x + x, current.y + y)
                    } else {
                        FloatPoint(x, y)
                    }
                    current = point
                    subpathStart = point
                    previousCubicControl = null
                    add(point)
                    // Extra coordinate pairs after moveto are implicit linetos.
                    command = if (active == 'm') 'l' else 'L'
                }

                'L', 'l' -> {
                    val x = readNumber() ?: break@parse
                    val y = readNumber() ?: break@parse
                    current = if (active == 'l') {
                        FloatPoint(current.x + x, current.y + y)
                    } else {
                        FloatPoint(x, y)
                    }
                    previousCubicControl = null
                    add(current)
                }

                'H', 'h' -> {
                    val x = readNumber() ?: break@parse
                    current = if (active == 'h') {
                        FloatPoint(current.x + x, current.y)
                    } else {
                        FloatPoint(x, current.y)
                    }
                    previousCubicControl = null
                    add(current)
                }

                'V', 'v' -> {
                    val y = readNumber() ?: break@parse
                    current = if (active == 'v') {
                        FloatPoint(current.x, current.y + y)
                    } else {
                        FloatPoint(current.x, y)
                    }
                    previousCubicControl = null
                    add(current)
                }

                'C', 'c' -> {
                    val x1 = readNumber() ?: break@parse
                    val y1 = readNumber() ?: break@parse
                    val x2 = readNumber() ?: break@parse
                    val y2 = readNumber() ?: break@parse
                    val x = readNumber() ?: break@parse
                    val y = readNumber() ?: break@parse
                    val control1: FloatPoint
                    val control2: FloatPoint
                    val end: FloatPoint
                    if (active == 'c') {
                        control1 = FloatPoint(current.x + x1, current.y + y1)
                        control2 = FloatPoint(current.x + x2, current.y + y2)
                        end = FloatPoint(current.x + x, current.y + y)
                    } else {
                        control1 = FloatPoint(x1, y1)
                        control2 = FloatPoint(x2, y2)
                        end = FloatPoint(x, y)
                    }
                    appendCubic(current, control1, control2, end)
                    previousCubicControl = control2
                    current = end
                }

                'S', 's' -> {
                    val x2 = readNumber() ?: break@parse
                    val y2 = readNumber() ?: break@parse
                    val x = readNumber() ?: break@parse
                    val y = readNumber() ?: break@parse
                    val control1 = previousCubicControl?.reflectedAbout(current) ?: current
                    val control2: FloatPoint
                    val end: FloatPoint
                    if (active == 's') {
                        control2 = FloatPoint(current.x + x2, current.y + y2)
                        end = FloatPoint(current.x + x, current.y + y)
                    } else {
                        control2 = FloatPoint(x2, y2)
                        end = FloatPoint(x, y)
                    }
                    appendCubic(current, control1, control2, end)
                    previousCubicControl = control2
                    current = end
                }

                'Z', 'z' -> {
                    current = subpathStart
                    previousCubicControl = null
                    add(current)
                    // `Z` takes no arguments; clear the command to avoid a loop.
                    command = null
                }

                else -> break@parse
            }
        }

        return raw.map { it.normalized() }
    }

    fun sampleStrokes(
        pathDataList: List<String>,
        subdivisions: Int = DEFAULT_SUBDIVISIONS,
    ): List<StrokePolyline> = pathDataList.mapNotNull { pathData ->
        val points = samplePathData(pathData, subdivisions)
        if (points.isEmpty()) null else StrokePolyline(points)
    }

    /**
     * Decode `script_characters.stroke_paths_json` (KanjiVG per-stroke `d`
     * strings) and sample every stroke.
     */
    fun sampleStrokesJson(
        strokePathsJson: String,
        subdivisions: Int = DEFAULT_SUBDIVISIONS,
    ): List<StrokePolyline> {
        if (strokePathsJson.isBlank()) return emptyList()
        val plain = runCatching {
            Json.decodeFromString<List<String>>(strokePathsJson)
        }.getOrNull()
        if (plain != null) return sampleStrokes(plain, subdivisions)

        val objects = runCatching {
            Json.decodeFromString<List<KanjiVgPath>>(strokePathsJson).map { it.d }
        }.getOrNull() ?: return emptyList()
        return sampleStrokes(objects, subdivisions)
    }

    // ------------------------------------------------------------------
    // Tokenizer
    // ------------------------------------------------------------------

    private sealed interface PathToken {
        data class Command(val value: Char) : PathToken
        data class Number(val value: Float) : PathToken
    }

    private fun tokenize(pathData: String): List<PathToken> {
        val tokens = ArrayList<PathToken>()
        var index = 0
        while (index < pathData.length) {
            val char = pathData[index]
            when {
                char.isWhitespace() || char == ',' -> index += 1
                char.isLetter() -> {
                    tokens += PathToken.Command(char)
                    index += 1
                }
                else -> {
                    val start = index
                    if (pathData[index] == '+' || pathData[index] == '-') index += 1
                    var seenDot = false
                    while (index < pathData.length) {
                        val next = pathData[index]
                        if (next.isDigit()) {
                            index += 1
                        } else if (next == '.' && !seenDot) {
                            seenDot = true
                            index += 1
                        } else {
                            break
                        }
                    }
                    val text = pathData.substring(start, index)
                    val value = text.toFloatOrNull()
                    if (value == null) {
                        // Skip a malformed byte rather than looping forever.
                        index = start + 1
                    } else {
                        tokens += PathToken.Number(value)
                    }
                }
            }
        }
        return tokens
    }

    private data class FloatPoint(val x: Float, val y: Float) {
        fun normalized(): NormalizedPoint = NormalizedPoint(
            x = (x / VIEW_BOX_SIZE).coerceIn(0f, 1f),
            y = (y / VIEW_BOX_SIZE).coerceIn(0f, 1f),
        )

        fun reflectedAbout(origin: FloatPoint): FloatPoint =
            FloatPoint(2f * origin.x - x, 2f * origin.y - y)
    }

    @Serializable
    private data class KanjiVgPath(val d: String)
}
