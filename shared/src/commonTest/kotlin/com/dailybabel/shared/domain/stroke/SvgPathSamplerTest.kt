package com.dailybabel.shared.domain.stroke

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * M3A: KanjiVG path flattening and normalization.
 */
class SvgPathSamplerTest {

    @Test
    fun `absolute move and line are normalized to unit space`() {
        val points = SvgPathSampler.samplePathData("M0,0 L109,109")
        assertEquals(2, points.size)
        assertEquals(0f, points.first().x, 1e-6f)
        assertEquals(0f, points.first().y, 1e-6f)
        assertEquals(1f, points.last().x, 1e-6f)
        assertEquals(1f, points.last().y, 1e-6f)
    }

    @Test
    fun `closed square keeps four corners inside the unit square`() {
        val points = SvgPathSampler.samplePathData("M0,0 L109,0 L109,109 L0,109")
        assertEquals(4, points.size)
        points.forEach {
            assertTrue(it.x in 0f..1f, "x=${it.x} out of range")
            assertTrue(it.y in 0f..1f, "y=${it.y} out of range")
        }
    }

    @Test
    fun `cubic curve is flattened and reaches its endpoint`() {
        val points = SvgPathSampler.samplePathData("M0,0 C54.5,0 109,54.5 109,109", subdivisions = 12)
        assertTrue(points.size >= 13, "expected flattened samples, got ${points.size}")
        assertEquals(0f, points.first().x, 1e-6f)
        assertEquals(1f, points.last().x, 1e-6f)
        assertEquals(1f, points.last().y, 1e-6f)
        points.forEach { assertTrue(it.x in 0f..1f && it.y in 0f..1f) }
    }

    @Test
    fun `relative lineto accumulates from the current point`() {
        val points = SvgPathSampler.samplePathData("M10,10 l5,0 l0,5")
        assertEquals(3, points.size)
        assertEquals(10f / 109f, points[0].x, 1e-5f)
        assertEquals(10f / 109f, points[0].y, 1e-5f)
        assertEquals(15f / 109f, points[1].x, 1e-5f)
        assertEquals(15f / 109f, points[2].y, 1e-5f)
    }

    @Test
    fun `coordinates outside the viewBox are clamped`() {
        val points = SvgPathSampler.samplePathData("M-10,200 L300,-50")
        assertEquals(0f, points.first().x, 1e-6f)
        assertEquals(1f, points.first().y, 1e-6f)
        assertEquals(1f, points.last().x, 1e-6f)
        assertEquals(0f, points.last().y, 1e-6f)
    }

    @Test
    fun `smooth cubic reuses the reflected control point`() {
        val points = SvgPathSampler.samplePathData("M0,0 C10,0 20,10 30,10 S40,20 50,20")
        assertEquals(50f / 109f, points.last().x, 1e-5f)
        assertEquals(20f / 109f, points.last().y, 1e-5f)
        assertTrue(points.size > 20)
    }

    @Test
    fun `multiple strokes decode into polylines`() {
        val strokes = SvgPathSampler.sampleStrokesJson(
            """["M0,0 L109,109","M10,10 L20,20 M30,30 L40,40"]""",
        )
        assertEquals(2, strokes.size)
        assertTrue(strokes.all { it.length > 0f })
    }

    @Test
    fun `object shaped kanjivg json is accepted`() {
        val strokes = SvgPathSampler.sampleStrokesJson("""[{"d":"M0,0 L109,109"}]""")
        assertEquals(1, strokes.size)
        assertEquals(1f, strokes.first().end.x, 1e-6f)
    }

    @Test
    fun `blank path data yields an empty stroke list`() {
        assertTrue(SvgPathSampler.sampleStrokesJson("").isEmpty())
        assertTrue(SvgPathSampler.samplePathData("   ").isEmpty())
    }

    @Test
    fun `truncated commands fail safely`() {
        // Moveto with no coordinates, and a missing y after a valid x.
        assertTrue(SvgPathSampler.samplePathData("M").isEmpty())
        assertTrue(SvgPathSampler.samplePathData("M 10").isEmpty())
        assertTrue(SvgPathSampler.samplePathData("C 1 2 3 4 5").isEmpty())
    }

    @Test
    fun `garbage path strings are skipped without throwing`() {
        val points = SvgPathSampler.samplePathData("M0,0 L@@@ L20,20")
        // The malformed token is skipped; parsing resumes at the next valid pair.
        assertTrue(points.isNotEmpty())
        points.forEach { assertTrue(it.x in 0f..1f && it.y in 0f..1f) }
    }

    @Test
    fun `malformed stroke json yields no strokes`() {
        assertTrue(SvgPathSampler.sampleStrokesJson("not json").isEmpty())
        assertTrue(SvgPathSampler.sampleStrokesJson("""{"d":"M0,0"}""").isEmpty())
        assertTrue(SvgPathSampler.sampleStrokesJson("[]").isEmpty())
    }
}
