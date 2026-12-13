package com.dailybabel.shared.presentation.library

import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.domain.model.LicenseAttributionManifest
import com.dailybabel.shared.platform.AttributionManifestReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M6: structured attribution loading (`licenses.json` -> SQLite fallback) and
 * the licenses-sheet open/dismiss contract.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryStateHolderTest {

    private class FakeLibrary(
        private val editions: List<EditionSummary> = emptyList(),
        private val rows: List<DataSourceAttribution> = emptyList(),
    ) : LibraryCatalogStore {
        override suspend fun publishedEditions(languageCode: String): List<EditionSummary> =
            editions.filter { it.isPublished }

        override suspend fun attributions(): List<DataSourceAttribution> = rows
    }

    private class FakeManifestReader(
        private val manifest: LicenseAttributionManifest?,
    ) : AttributionManifestReader {
        override suspend fun readManifest(): LicenseAttributionManifest? = manifest
    }

    private fun row(
        sourceId: String = "jmdict",
        licenseSpdx: String = "CC-BY-SA-4.0",
    ) = DataSourceAttribution(
        sourceId = sourceId,
        datasetName = "JMdict",
        licenseSpdx = licenseSpdx,
        attributionText = "JMdict (c) EDRDG",
        sourceUrl = "https://www.edrdg.org/jmdict/",
        retrievedDate = "2026-01-01",
    )

    @Test
    fun `fallback reads data_sources_attribution rows`() = runTest {
        val holder = LibraryStateHolder(FakeLibrary(rows = listOf(row())), scope = this)

        holder.selectTab(LibraryTab.LICENSES)
        advanceUntilIdle()

        assertEquals(1, holder.currentState.attributions.size)
        assertEquals("jmdict", holder.currentState.attributions.single().sourceId)
        assertTrue(holder.currentState.attributions.single().isCommercialSafe)
        assertNull(holder.currentState.attributionManifest)
    }

    @Test
    fun `asset manifest wins over the database rows`() = runTest {
        val manifestEntry = row(sourceId = "kanjivg", licenseSpdx = "CC-BY-SA-3.0").copy(
            sha256 = "abc123",
        )
        val holder = LibraryStateHolder(
            library = FakeLibrary(rows = listOf(row())),
            scope = this,
            attributionReader = FakeManifestReader(
                LicenseAttributionManifest(entries = listOf(manifestEntry)),
            ),
        )

        holder.loadAttributions()
        advanceUntilIdle()

        val state = holder.currentState
        assertEquals(listOf("kanjivg"), state.attributions.map { it.sourceId })
        assertEquals("abc123", state.attributions.single().sha256)
        assertEquals(1, state.attributionManifest?.entries?.size)
    }

    @Test
    fun `non commercial licenses are flagged unsafe`() = runTest {
        val holder = LibraryStateHolder(
            FakeLibrary(
                rows = listOf(
                    row(sourceId = "skip-codes", licenseSpdx = "CC-BY-NC-SA-4.0"),
                    row(sourceId = "draft", licenseSpdx = "NOASSERTION"),
                    row(sourceId = "tatoeba", licenseSpdx = "CC-BY-2.0-FR"),
                ),
            ),
            scope = this,
        )

        holder.loadAttributions()
        advanceUntilIdle()

        val state = holder.currentState
        assertEquals(1, state.commerciallySafeAttributions.size)
        assertEquals("tatoeba", state.commerciallySafeAttributions.single().sourceId)
    }

    @Test
    fun `licenses sheet emits open and dismiss events`() = runTest {
        val holder = LibraryStateHolder(FakeLibrary(), scope = this)
        val effects = mutableListOf<LibraryEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            holder.effects.collect { effects += it }
        }

        holder.openLicensesSheet()
        advanceUntilIdle()
        assertTrue(holder.currentState.isLicensesSheetOpen)
        assertTrue(holder.currentState.licensesSheetOpen)
        assertTrue(holder.currentState.showAttributionSheet)
        assertTrue(effects.contains(LibraryEffect.OpenLicensesSheet))

        holder.dismissLicensesSheet()
        advanceUntilIdle()
        assertFalse(holder.currentState.isLicensesSheetOpen)
        assertTrue(effects.contains(LibraryEffect.DismissLicensesSheet))
    }

    @Test
    fun `selecting an attribution opens the sheet on that entry`() = runTest {
        val holder = LibraryStateHolder(FakeLibrary(rows = listOf(row())), scope = this)

        holder.loadAttributions()
        advanceUntilIdle()
        holder.selectAttribution("jmdict")
        advanceUntilIdle()

        assertEquals("JMdict", holder.currentState.selectedAttribution?.datasetName)
        assertTrue(holder.currentState.isLicensesSheetOpen)
    }
}
