package com.dailybabel.shared.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** M6: `licenses.json` decoding and the commercial-safety SPDX gate. */
class LicenseAttributionTest {

    @Test
    fun `decodes the verifier generated manifest`() {
        val raw = """
            {
              "schema_version": 1,
              "generated_at": "2026-02-01T00:00:00Z",
              "entries": [
                {
                  "source_id": "jmdict",
                  "dataset_name": "JMdict",
                  "license_spdx": "CC-BY-SA-4.0",
                  "attribution_text": "JMdict (c) EDRDG",
                  "source_url": "https://www.edrdg.org/jmdict/",
                  "retrieved_date": "2026-01-01",
                  "sha256": "deadbeef",
                  "is_commercial_safe": true
                }
              ]
            }
        """.trimIndent()

        val manifest = LicenseAttributionCodec.decode(raw)

        assertEquals(1, manifest.schemaVersion)
        assertEquals("2026-02-01T00:00:00Z", manifest.generatedAt)
        val entry = manifest.entries.single()
        assertEquals("jmdict", entry.sourceId)
        assertEquals("deadbeef", entry.sha256)
        assertTrue(entry.isCommercialSafe)
    }

    @Test
    fun `accepts a bare entry array and recomputes safety`() {
        val raw = """
            [
              {
                "source_id": "skip-codes",
                "dataset_name": "SKIP codes",
                "license_spdx": "CC-BY-NC-SA-4.0",
                "attribution_text": "SKIP codes (c) EDRDG",
                "source_url": "https://www.edrdg.org/kanjidic/kanjd2index_cleaned.html",
                "retrieved_date": "2026-01-01"
              }
            ]
        """.trimIndent()

        val manifest = LicenseAttributionCodec.decode(raw)

        assertEquals(1, manifest.entries.size)
        assertFalse(manifest.entries.single().isCommercialSafe)
    }

    @Test
    fun `spdx policy rejects nc and noassertion`() {
        assertTrue(CommercialLicensePolicy.isCommercialSafe("CC-BY-SA-4.0"))
        assertTrue(CommercialLicensePolicy.isCommercialSafe("CC-BY-2.0-FR"))
        assertTrue(CommercialLicensePolicy.isCommercialSafe("OFL-1.1"))
        assertFalse(CommercialLicensePolicy.isCommercialSafe("CC-BY-NC-SA-4.0"))
        assertFalse(CommercialLicensePolicy.isCommercialSafe("NOASSERTION"))
        assertFalse(CommercialLicensePolicy.isCommercialSafe(" "))
    }
}
