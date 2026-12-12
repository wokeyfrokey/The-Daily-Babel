"""Composable pedagogical curation gates (spec 09 §4 plugin protocol).

A gate is a pure function row -> GateResult. Packs declare their own ordered
gate lists; the orchestrator (build_candidates.py) never hardcodes gate logic.
`ja` N5 gate list (approved audit ruling A5): grade cap G1–G2, zero romaji,
conservative length cap 12, attribution completeness. Full builds add
dialect/slang quarantine + pragmatic-modal checks in Milestone 2.
"""

from __future__ import annotations

import re
from abc import ABC, abstractmethod
from dataclasses import dataclass

LATIN = re.compile(r"[A-Za-z]")


@dataclass
class GateResult:
    gate: str
    ok: bool
    detail: str = ""


class CurationGate(ABC):
    name: str = "gate"

    @abstractmethod
    def check(self, row: dict) -> GateResult: ...


class JlptGradeCeilingGate(CurationGate):
    """Approved ja-pack ruling (A5): N5 => G1–G2, N4 => G1–G4, N3 => G1–G6.

    A kanji absent from KANJIDIC2, or with no school grade (jinmeiyou/hyougai),
    is a hard FAIL — ungraded characters may not enter N5/N4 content.
    """
    name = "jlpt_grade_ceiling"
    CAPS = {"N5": 2, "N4": 4, "N3": 6}

    def __init__(self, grade_by_char: dict[str, int | None], level: str = "N5"):
        self.grade_by_char = grade_by_char
        self.cap = self.CAPS[level]
        self.level = level

    def check(self, row: dict) -> GateResult:
        bad = []
        for ch in row.get("target_text", ""):
            if ch in self.grade_by_char:
                grade = self.grade_by_char[ch]
                if grade is None or grade > self.cap:
                    bad.append(ch)
            elif 0x4E00 <= ord(ch) <= 0x9FFF and ch not in self.grade_by_char:
                bad.append(ch)  # kanji unknown to KANJIDIC2 slice -> quarantine
        if bad:
            return GateResult(self.name, False,
                              f"kanji above G{self.cap} for {self.level}: {''.join(sorted(set(bad)))}")
        return GateResult(self.name, True)


class ZeroRomajiGate(CurationGate):
    """No Latin letters may leak into target-language fields (spec 03: no romaji crutches)."""
    name = "zero_romaji"

    def __init__(self, fields=("target_text", "phonetic_markup")):
        self.fields = fields

    def check(self, row: dict) -> GateResult:
        for f in self.fields:
            v = row.get(f)
            if v and LATIN.search(v):
                return GateResult(self.name, False, f"latin characters in {f}: {v[:24]!r}")
        return GateResult(self.name, True)


class SentenceLengthGate(CurationGate):
    """Conservative morpheme proxy: each kanji counts 1, each contiguous kana
    run counts 1, each digit/symbol group counts 1. Deliberately coarse —
    SudachiPy tokenization replaces this heuristic in Milestone 2."""
    name = "sentence_length"
    LIMITS = {"N5": 12, "N4": 18}

    def __init__(self, level: str = "N5", limit: int | None = None):
        self.level = level
        self.limit = limit if limit is not None else self.LIMITS[level]

    @staticmethod
    def morpheme_proxy(text: str) -> int:
        units, in_kana = 0, False
        prev_kanji = False
        for ch in text:
            cp = ord(ch)
            kanji = 0x4E00 <= cp <= 0x9FFF
            kana = 0x3041 <= cp <= 0x30FF or cp == 0x30FC
            if kanji:
                if not prev_kanji:
                    units += 1
                prev_kanji = True
                in_kana = False
            elif kana:
                prev_kanji = False
                if not in_kana:
                    units += 1
                    in_kana = True
            else:
                in_kana = False
                prev_kanji = False
                if ch.isdigit():
                    units += 1
        return units

    def check(self, row: dict) -> GateResult:
        units = self.morpheme_proxy(row.get("target_text", ""))
        if units > self.limit:
            return GateResult(self.name, False, f"{units} proxy units > cap {self.limit} ({self.level})")
        return GateResult(self.name, True)


class AttributionCompletenessGate(CurationGate):
    """Every candidate row must carry a source_id present in the ingestion ledger."""
    name = "attribution_completeness"

    def __init__(self, valid_source_ids: set[str]):
        self.valid = valid_source_ids

    def check(self, row: dict) -> GateResult:
        sid = row.get("source_id")
        if not sid:
            return GateResult(self.name, False, "missing source_id")
        if sid not in self.valid:
            return GateResult(self.name, False, f"source_id {sid!r} not in attribution ledger")
        return GateResult(self.name, True)


def run_gates(row: dict, gates: list[CurationGate]) -> list[GateResult]:
    return [g.check(row) for g in gates]
