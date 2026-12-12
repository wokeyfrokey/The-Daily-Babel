package com.dailybabel.android.ui.components

import com.dailybabel.shared.domain.stroke.SvgPathSampler

/**
 * Bridge between the shared KanjiVG sampler and the Android canvas.
 *
 * `script_characters.stroke_paths_json` is owned by `shared/`; the canvas only
 * needs drawable polylines, so every stroke is converted once into the UI's
 * normalized [StrokePath] model (order is 1-based to match the start labels).
 */
fun strokePathsFromJson(rawJson: String?): List<StrokePath> {
    if (rawJson.isNullOrBlank()) return emptyList()
    val sampled = runCatching { SvgPathSampler.sampleStrokesJson(rawJson) }
        .getOrDefault(emptyList())
    return sampled.mapIndexed { index, stroke ->
        StrokePath(
            points = stroke.points.map { StrokePoint(it.x, it.y) },
            order = index + 1
        )
    }
}
