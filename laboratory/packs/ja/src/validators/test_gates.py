"""Unit checks for the M2 ja curation gates (stdlib unittest; no deps)."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from validators.gates import (  # noqa: E402
    AttributionCompletenessGate, DialectSlangGate, EditorialRegisterGate,
    JlptGradeCeilingGate, PragmaticModalGate, SentenceLengthGate, SovOrderGate,
    ZeroRomajiGate,
)

GRAMMAR = Path(__file__).resolve().parents[5] / "verifier" / "packs" / "ja" / "grammar_rules" / "n5_core.json"


def row(text: str, **extra) -> dict:
    return {"target_text": text, **extra}


class GradeGateTests(unittest.TestCase):
    def setUp(self):
        self.gate = JlptGradeCeilingGate({"日": 1, "本": 1, "私": 6, "亜": 8}, "N5")

    def test_g1_g2_pass(self):
        self.assertTrue(self.gate.check(row("日本")).ok)

    def test_g3_plus_rejected(self):
        self.assertFalse(self.gate.check(row("私")).ok)

    def test_grade8_rejected_even_if_cap_allows(self):
        gate = JlptGradeCeilingGate({"亜": 8}, "N3")
        self.assertFalse(gate.check(row("亜")).ok)

    def test_jis_variant_rejected(self):
        gate = JlptGradeCeilingGate({"高": 2}, "N5")
        self.assertFalse(gate.check(row("髙")).ok)


class LengthGateTests(unittest.TestCase):
    def test_cap_12(self):
        gate = SentenceLengthGate("N5")
        ok = gate.check(row("あ" * 12))
        # 12 kana in one run = 1 proxy unit (coarse lower bound)
        self.assertTrue(ok.ok)
        self.assertEqual(SentenceLengthGate.morpheme_proxy("あ" * 13), 1)
        long_mixed = "日あ" * 13
        self.assertFalse(gate.check(row(long_mixed)).ok)


class SovGateTests(unittest.TestCase):
    def test_trailing_particle_rejected(self):
        gate = SovOrderGate()
        self.assertFalse(gate.check(row("行った、学校に。")).ok)

    def test_predicate_final_passes(self):
        gate = SovOrderGate()
        for text in ("学校に行きます。", "明日は晴れです。", "食べてください！", "元気ですか。"):
            self.assertTrue(gate.check(row(text)).ok, text)


class DialectSlangTests(unittest.TestCase):
    def test_osaka_rejected(self):
        gate = DialectSlangGate()
        for text in ("それはあかん。", "ほんまにうまい。", "行くへん。", "食べはる。"):
            self.assertFalse(gate.check(row(text)).ok, text)

    def test_yamaguchi_and_slang_rejected(self):
        gate = DialectSlangGate()
        for text in ("食べちょる。", "行くやろ。", "マジでやばい。", "サボる。", "ねばならない。"):
            self.assertFalse(gate.check(row(text)).ok, text)

    def test_standard_passes(self):
        self.assertTrue(DialectSlangGate().check(row("学校に行きます。")).ok)


class PragmaticModalTests(unittest.TestCase):
    def test_bare_stance_rejected(self):
        gate = PragmaticModalGate()
        self.assertFalse(gate.check(row("彼は行きたがっている。")).ok)
        self.assertFalse(gate.check(row("彼は行くと思っている。")).ok)

    def test_hedged_stance_passes(self):
        gate = PragmaticModalGate()
        self.assertTrue(gate.check(row("彼は行きたがっているみたいです。")).ok)
        self.assertTrue(gate.check(row("彼は行くそうだ。")).ok)


class RegisterAndRomajiTests(unittest.TestCase):
    def test_profanity_rejected(self):
        self.assertFalse(EditorialRegisterGate().check(row("どいつもこいつもばかばっかりだ。")).ok)

    def test_romaji_rejected(self):
        self.assertFalse(ZeroRomajiGate().check(row("これはpenです。")).ok)

    def test_attribution(self):
        gate = AttributionCompletenessGate({"tatoeba"})
        self.assertTrue(gate.check(row("これは本です。", source_id="tatoeba")).ok)
        self.assertFalse(gate.check(row("これは本です。")).ok)


class GrammarContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.doc = json.loads(GRAMMAR.read_text(encoding="utf-8"))
        cls.by_id = {p["grammar_id"]: p for p in cls.doc["patterns"]}

    def test_twenty_academic_patterns_plus_polarity(self):
        self.assertGreaterEqual(len(self.by_id), 20)
        self.assertIn("N5-GRAM-021", self.by_id)

    def test_every_pattern_has_explicit_pos_rules(self):
        vocab = set(self.doc["pos_tag_vocabulary"]["canonical"])
        self.assertEqual(vocab, {"noun", "ru_verb", "u_verb", "irregular_verb",
                                 "i_adj", "na_adj"})
        for gid, p in self.by_id.items():
            rules = p.get("attachment_rules") or []
            self.assertTrue(rules, gid)
            self.assertLessEqual({r["preceding_pos"] for r in rules}, vocab, gid)

    def test_verb_patterns_enumerate_every_class(self):
        for n in range(11, 20):
            gid = f"N5-GRAM-{n:03d}"
            rules = self.by_id[gid]["attachment_rules"]
            self.assertEqual(
                {r["preceding_pos"] for r in rules},
                {"ru_verb", "u_verb", "irregular_verb"}, gid)

    def test_masu_ka_requires_masu_stem(self):
        rules = self.by_id["N5-GRAM-016"]["attachment_rules"]
        self.assertTrue(all(r["required_inflection"] == "masu_stem" for r in rules))

    def test_explicit_ru_u_tags(self):
        rules = self.by_id["N5-GRAM-011"]["attachment_rules"]
        self.assertIn("ru_verb", {r["preceding_pos"] for r in rules})
        self.assertIn("u_verb", {r["preceding_pos"] for r in rules})
        self.assertIn("irregular_verb", {r["preceding_pos"] for r in rules})

    def test_iku_itte(self):
        m = self.by_id["N5-GRAM-019"]["morphophonemics"]["irregular_verb"]
        self.assertIn("行って", m["te"])
        self.assertIn("行きて", " ".join(m["forbidden"]))

    def test_iku_ta_and_tai(self):
        ta = self.by_id["N5-GRAM-017"]["morphophonemics"]["u_verb"]
        self.assertIn("行った", ta["ta_desu"])
        self.assertIn("行いた", " ".join(ta["forbidden"]))
        tai = self.by_id["N5-GRAM-018"]["morphophonemics"]["u_verb"]
        self.assertIn("行きたい", tai["tai"])
        self.assertIn("*行くたい", tai["forbidden"])

    def test_takai_da_and_daro_blocked(self):
        forbidden = " ".join(self.by_id["N5-GRAM-020"]["forbidden_surfaces"])
        self.assertIn("*takai da", forbidden)
        self.assertIn("*takai darō", forbidden)
        self.assertIn("*たかい だ", forbidden)
        self.assertIn("*たかいだろう", forbidden)

    def test_na_vs_no(self):
        contract = self.by_id["N5-GRAM-020"]["noun_linking_contract"]
        self.assertIn("na", contract["na_adj"])
        self.assertIn("no", contract["adjectival_noun_vs_no"].lower())
        names = {r["preceding_pos"] for r in self.by_id["N5-GRAM-020"]["attachment_rules"]}
        self.assertEqual(names, {"i_adj", "na_adj"})
        self.assertIn("*静かの町", self.by_id["N5-GRAM-020"]["forbidden_surfaces"])

    def test_shika_negative_polarity(self):
        rules = self.by_id["N5-GRAM-021"]["attachment_rules"]
        self.assertTrue(rules)
        self.assertTrue(all(r["polarity_constraint"] == "negative_only" for r in rules))
        self.assertTrue(all(r["preceding_pos"] == "noun" for r in rules))


if __name__ == "__main__":
    unittest.main()
