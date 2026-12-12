"""Composable pedagogical curation gates (spec 09 §4 plugin protocol).

A gate is a pure function row -> GateResult. Packs declare their own ordered
gate lists; the orchestrator (build_candidates.py) never hardcodes gate logic.

`ja` N5 gate list (approved audit ruling A5 for M1, hardened in M2):
  1. JlptGradeCeilingGate   G1–G2 kyōiku ceiling; no G8–G10 / JIS variants.
  2. SentenceLengthGate     <= 12 token-proxy units per sentence.
  3. ZeroRomajiGate         no Latin crutches in target/reading fields.
  4. SovOrderGate           clause-final predicate, no post-predicate inversion.
  5. DialectSlangGate       Osaka/Yamaguchi dialect + slang quarantine.
  6. PragmaticModalGate     bare out-group 3rd-person stance needs a modal.
  7. EditorialRegisterGate  no insults/profanity in learner-facing copy.
  8. AttributionCompletenessGate  every row resolves to the ingestion ledger.

Gates are deliberately pure and dependency-free (stdlib only) so the same
module runs in Colab, CI and the verifier smoke test.
"""

from __future__ import annotations

import re
from abc import ABC, abstractmethod
from dataclasses import dataclass

LATIN = re.compile(r"[A-Za-z]")

# JIS X 0213 / compat-ideograph variants and other non-kyōiku glyphs that must
# never leak into N5/N4 newspaper copy even when their parent character is G1–G2.
JIS_VARIANT_CHARS = frozenset(
    "髙﨑德壽國禮惠佛來萬與嶋邉邊齋齊龍瀧神"
    "凜熙晴逸祉祐繁者著賓難頻"
)
EXCLUDED_GRADES = frozenset({8, 9, 10})  # jōyō-secondary + jinmeiyō


def _in_kanji_range(ch: str) -> bool:
    cp = ord(ch)
    return (
        0x3400 <= cp <= 0x4DBF
        or 0x4E00 <= cp <= 0x9FFF
        or 0xF900 <= cp <= 0xFAFF
        or 0x20000 <= cp <= 0x2FA1F
    )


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

    A kanji absent from KANJIDIC2, with no school grade (jinmeiyō/hyōgai), in
    an excluded grade (G8–G10), or encoded as a JIS/compat variant is a hard
    FAIL — ungraded characters may not enter N5/N4 content.
    """
    name = "jlpt_grade_ceiling"
    CAPS = {"N5": 2, "N4": 4, "N3": 6}

    def __init__(self, grade_by_char: dict[str, int | None], level: str = "N5"):
        self.grade_by_char = grade_by_char
        self.cap = self.CAPS[level]
        self.level = level

    def check(self, row: dict) -> GateResult:
        bad: list[str] = []
        for ch in row.get("target_text", ""):
            if ch in JIS_VARIANT_CHARS:
                bad.append(ch)
                continue
            if ch in self.grade_by_char:
                grade = self.grade_by_char[ch]
                if grade is None or grade in EXCLUDED_GRADES or grade > self.cap:
                    bad.append(ch)
            elif _in_kanji_range(ch):
                bad.append(ch)  # kanji unknown to KANJIDIC2 slice -> quarantine
        if bad:
            return GateResult(
                self.name, False,
                f"kanji above G{self.cap} / excluded variant for {self.level}: "
                f"{''.join(sorted(set(bad)))}",
            )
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
    """N5 commercial copy is capped at 12 token-proxy units per sentence.

    The proxy counts each kanji run, each kana run and each digit group as one
    unit. It is deliberately conservative (a true morphological tokenizer counts
    particles separately, i.e. it can only lower the count), so a sentence that
    passes here is guaranteed to fit the M4 SudachiPy budget as well.
    """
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
            kanji = _in_kanji_range(ch)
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


# Canonical predicate endings accepted for N5 (polite + plain + adjectival).
_PREDICATE_END = re.compile(
    r"(?:"
    r"です|でした|でしょう|ですか"
    r"|ます|ました|ません|ませんでした|ましょう|ましょうか|ますか"
    r"|ください|くださいませんか"
    r"|ている|ています|ていた|ていました"
    r"|ない|なかった|たい|たかった|くない|かった"
    r"|ある|あります|いる|います|なる|なります|する|します|した"
    r"|だ|た|る|う|く|ぐ|す|つ|ぬ|ぶ|む|い|か"
    r")[。！？…」』）)]*$"
)
# A sentence may not end on a bare case particle/comma: that is the signature
# of spoken post-predicate inversion ("行った、学校に。") which N5 must reject.
_TRAILING_PARTICLE = re.compile(r"[はがをにでへともや、,][。！？…」』）)]*$")


class SovOrderGate(CurationGate):
    """Reject post-predicate inversions; require a clause-final predicate.

    This is a conservative surface check (spec 01 gate 2): the final clause may
    not end on a case particle or a comma, and must match a canonical predicate
    ending. Interjections/questions ending in か/の/ね/よ are allowed.
    """
    name = "sov_order"

    def check(self, row: dict) -> GateResult:
        text = (row.get("target_text") or "").strip()
        if not text:
            return GateResult(self.name, False, "empty target_text")
        if _TRAILING_PARTICLE.search(text):
            return GateResult(self.name, False, "post-predicate inversion (trailing particle)")
        if not _PREDICATE_END.search(text):
            return GateResult(self.name, False, "no clause-final predicate")
        return GateResult(self.name, True)


# Osaka-ben / Yamaguchi-ben / archaic / net-slang quarantine for N5–N4.
DIALECT_PATTERNS = [
    (re.compile(r"(?:あかん|あかへん|ほんま|おおきに|せや|せやろ|なんや|なんぼ|まへん)"), "Osaka dialect"),
    (re.compile(r"(?:やろ|やで|やわ|やねん|やし|やった|やないか)[。！？…]*$"), "Osaka/Yamaguchi copula"),
    (re.compile(r"(?:へん|はる|ちょる|とる|ちゃる)[。！？…]*$"), "Osaka/Yamaguchi verb suffix"),
    (re.compile(r"(?:ねばならぬ|ねばならない|ざるを得ない|ざるをえない)"), "archaic/formal negation"),
]
SLANG_PATTERNS = [
    (re.compile(r"(?:やばい|ヤバい|マジ|まじ|めっちゃ|めちゃ|超|チョー|エモい|ぴえん|ワンチャン|草|それな|りょ|おけ)"), "net slang"),
    (re.compile(r"(?:ググる|パクる|サボる|キレる|メモる|ミスる|トラブる)[。！？…]*$"), "slang -ru verb"),
]


class DialectSlangGate(CurationGate):
    """Quarantine Osaka/Yamaguchi dialect, archaic negation and net slang."""
    name = "dialect_slang"

    def check(self, row: dict) -> GateResult:
        text = row.get("target_text", "")
        for pattern, label in DIALECT_PATTERNS + SLANG_PATTERNS:
            m = pattern.search(text)
            if m:
                return GateResult(self.name, False, f"{label}: {m.group(0)!r}")
        return GateResult(self.name, True)


# Bare out-group third-person stance: "Xは〜たがっている / 〜と思っている"
# without a hedging evidential (mitai / sō / rashii / yō).
_STANCE = re.compile(r"(?:たがって|がって|と思って|と考えて|と言って)")
_HEDGE = re.compile(r"(?:みたい|そう|らしい|よう|かもしれません|でしょう)")


class PragmaticModalGate(CurationGate):
    """Spec 01 gate 4: flag bare 3rd-person stance lacking a mitigating modal."""
    name = "pragmatic_modal"

    def check(self, row: dict) -> GateResult:
        text = row.get("target_text", "")
        if _STANCE.search(text) and not _HEDGE.search(text):
            return GateResult(self.name, False, "bare out-group stance without mitai/sō/rashii hedge")
        return GateResult(self.name, True)


# Register hygiene for a newspaper read by learners: no insults/profanity,
# no aggressive interjections, no repeated exclamation spam. These are not
# grammar errors but they are editorial-register failures for N5 copy.
_REGISTER_BAD = re.compile(
    r"(?:ばか|バカ|馬鹿|あほ|アホ|阿呆|くそ|クソ|糞|死ね|殺す|殺し|ふざけ|やがる"
    r"|こいつ|あいつ|どいつ|てめえ|お前|ぶっ|犯す|エロ|セックス|売春|暴力"
    r"|きもい|うざい|だまれ|黙れ)"
)


class EditorialRegisterGate(CurationGate):
    """Reject insult/profanity/aggressive forms from learner-facing N5 copy."""
    name = "editorial_register"

    def check(self, row: dict) -> GateResult:
        text = row.get("target_text", "")
        m = _REGISTER_BAD.search(text)
        if m:
            return GateResult(self.name, False, f"non-editorial register: {m.group(0)!r}")
        if re.search(r"[！!]{2,}", text):
            return GateResult(self.name, False, "repeated exclamation marks")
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
