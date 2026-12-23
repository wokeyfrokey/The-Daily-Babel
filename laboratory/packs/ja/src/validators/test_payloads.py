"""Contract tests for the six M5 minigame payloads (stdlib unittest)."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from build_candidates import MINIGAMES, build_payload  # noqa: E402

SAMPLES = {
    "morning_clipping": "明日は学校へ行きます。",
    "headline_press": "私は毎朝パンを食べます。",
    "kanji_magnifier": "駅で友達に会いました。",
    "red_pen": "母はお茶を入れました。",
    "quote_vs_column": "「明日は晴れです」と先生が言いました。",
    "anaphora": "田中は本を買いました。それを使いました。",
}
SPAN_KEYS = ("clippingSpan", "targetSpan", "errorSpan", "evidenceSpan",
             "pronounSpan", "antecedentSpan", "quoteSpan")


def payload(minigame: str, text: str | None = None, markup: str | None = None) -> dict:
    return build_payload(minigame, {
        "target_text": text or SAMPLES[minigame],
        "phonetic_markup": markup,
        "english_translation": "Sample gloss.",
    }, "N5-GRAM-007", ["学校", "先生", "友達", "天気", "電車"])


class PayloadContractTests(unittest.TestCase):
    def test_all_six_types_use_type_discriminator(self):
        self.assertEqual(set(SAMPLES), set(MINIGAMES))
        for minigame, text in SAMPLES.items():
            p = payload(minigame, text)
            self.assertEqual(p["type"], minigame)
            self.assertNotIn("minigame", p)
            self.assertEqual(p["schema_version"], 1)
            json.loads(json.dumps(p))

    def test_spans_are_bmp_codepoint_offsets(self):
        for minigame, text in SAMPLES.items():
            self.assertFalse(any(ord(c) > 0xFFFF for c in text), minigame)
            p = payload(minigame, text)
            # red_pen spans are anchored to the mutated draftSentence, exactly
            # as the verifier's payload contract requires.
            base = p.get("draftSentence") or text if minigame == "red_pen" else text
            for key in SPAN_KEYS:
                span = p.get(key)
                if not span:
                    continue
                start, end = span["start"], span["end"]
                self.assertTrue(0 <= start < end <= len(base), (minigame, key, span))
                self.assertEqual(base[start:end], span["surface"], (minigame, key))

    def test_headline_press_is_a_permutation(self):
        p = payload("headline_press")
        slots = [t["slotIndex"] for t in p["tiles"]]
        self.assertEqual(slots, list(range(len(slots))))
        self.assertEqual(sorted(p["correctOrder"]), slots)
        self.assertIn(p["targetSlotIndex"], slots)

    def test_headline_distractors_are_japanese_off_tile(self):
        p = payload("headline_press")
        accepted = {t["surface"] for t in p["tiles"]}
        self.assertEqual(len(p["distractorTiles"]), 3)
        for tile in p["distractorTiles"]:
            self.assertNotIn(tile["surface"], accepted)
            self.assertRegex(tile["surface"], r"[\u3040-\u30ff\u4e00-\u9fff]")

    def test_headline_tiles_and_distractors_carry_english_string(self):
        for text in (SAMPLES["headline_press"], "明日は学校へ行きます。"):
            p = payload("headline_press", text)
            for tile in p["tiles"] + p["distractorTiles"]:
                self.assertIn("english", tile)
                self.assertIsInstance(tile["english"], str)

    def test_morning_clipping_cards_carry_english_string(self):
        for text in (SAMPLES["morning_clipping"], "これはペンです。"):
            p = payload("morning_clipping", text)
            for card in p["cards"]:
                self.assertIn("english", card)
                self.assertIsInstance(card["english"], str)

    def test_quote_evidence_is_the_bracketed_quote(self):
        p = payload("quote_vs_column")
        self.assertEqual(p["answer"], "quote")
        self.assertEqual(p["evidenceSpan"]["surface"], "「明日は晴れです」")
        self.assertEqual(p["quoteSpan"]["surface"], "明日は晴れです")

    def test_column_answer_has_no_quote_span(self):
        p = payload("quote_vs_column", "明日は晴れです。")
        self.assertEqual(p["answer"], "column")
        self.assertIsNone(p["quoteSpan"])
        self.assertTrue(p["evidenceSpan"]["surface"])

    def test_red_pen_answer_is_selectable(self):
        p = payload("red_pen")
        self.assertIn(p["correctToken"], p["options"])
        self.assertEqual(p["errorSpan"]["surface"], p["mutatedToken"])
        self.assertNotEqual(p["mutatedToken"], p["correctToken"])

    def test_anaphora_antecedent_is_content_not_particle(self):
        p = payload("anaphora")
        self.assertEqual(p["pronoun"], "それ")
        self.assertEqual(p["antecedent"], "本")
        self.assertNotIn(p["antecedent"], ("は", "が", "を", "に", "で", "へ", "と", "も", "の"))
        self.assertEqual(p["antecedentSpan"]["surface"], "本")

    def test_anaphora_refuses_a_person_antecedent(self):
        # P1 contract: a thing pronoun never resumes a person. 田中 is the topic,
        # not the referent of それ, so no antecedent may be produced.
        p = payload("anaphora", "田中はそれを使いました。")
        self.assertEqual(p["pronoun"], "それ")
        self.assertIsNone(p["antecedent"])

    def test_kanji_magnifier_targets_a_real_kanji(self):
        p = payload("kanji_magnifier", markup="[駅|えき]")
        self.assertEqual(p["targetSpan"]["surface"], "駅")
        self.assertEqual(p["reading"], "えき")


if __name__ == "__main__":
    unittest.main()
