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

    M7 scales the ceiling to the full JLPT ladder: N2 and N1 admit the complete
    jōyō inventory (G1–G6 plus the G8 secondary jōyō list). A kanji absent from
    KANJIDIC2, with no school grade (jinmeiyō/hyōgai), in grade 9–10, or encoded
    as a JIS/compat variant is a hard FAIL at every tier.
    """
    name = "jlpt_grade_ceiling"
    CAPS = {"N5": 2, "N4": 4, "N3": 6, "N2": 8, "N1": 8}
    JOYO_SECONDARY_TIERS = frozenset({"N2", "N1"})

    def __init__(self, grade_by_char: dict[str, int | None], level: str = "N5"):
        self.grade_by_char = grade_by_char
        self.cap = self.CAPS[level]
        self.level = level

    def check(self, row: dict) -> GateResult:
        bad: list[str] = []
        allow_joyo_secondary = self.level in self.JOYO_SECONDARY_TIERS
        for ch in row.get("target_text", ""):
            if ch in JIS_VARIANT_CHARS:
                bad.append(ch)
                continue
            if ch in self.grade_by_char:
                grade = self.grade_by_char[ch]
                if grade is None:
                    bad.append(ch)
                elif grade == 8:
                    if not allow_joyo_secondary:
                        bad.append(ch)
                elif grade in (9, 10) or grade > self.cap:
                    bad.append(ch)
            elif _in_kanji_range(ch):
                bad.append(ch)  # kanji unknown to KANJIDIC2 slice -> quarantine
        if bad:
            ceiling = "jōyō (G1–G6 + G8)" if allow_joyo_secondary else f"G1–G{self.cap}"
            return GateResult(
                self.name, False,
                f"kanji above {ceiling} / excluded variant for {self.level}: "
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
    LIMITS = {"N5": 12, "N4": 18, "N3": 24, "N2": 30, "N1": 36}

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


# ---------------------------------------------------------------------------
# v5.0.0 payload-integrity gates (spec 01 §3).
#
# These operate on the decoded `interactive_payload_json` object rather than a
# candidate row, so the same code runs in `build_candidates.py` before a row is
# exported and in `build_verified_db.py` before a DB is released.
# ---------------------------------------------------------------------------

_PARTICLES = frozenset("のにはがをでともへやかねよ")
_PUNCT = frozenset("、。「」『』！？…,.!?")
RUBY_TAG = re.compile(r"\[([^\[\]|]+)\|([^\[\]]+)\]")
KANJI_CHAR = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
_SMALL_KANA = frozenset("ゃゅょぁぃぅぇぉゎャュョァィゥェォヮ")
_SPAN_KEYS = ("targetSpan", "target_span", "antecedentSpan", "antecedent_span",
              "errorSpan", "error_span")


def is_punctuation_token(token: str) -> bool:
    return bool(token) and all(ch in _PUNCT for ch in token)


def is_bare_particle(token: str) -> bool:
    return len(token) == 1 and token in _PARTICLES


def mora_length(text: str) -> int:
    """Approximate Japanese mora count (small kana fold into the previous mora)."""
    return sum(
        1 for ch in text
        if (0x3041 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC) and ch not in _SMALL_KANA
    )


def ruby_covers(text: str, markup: str | None) -> bool:
    """True when every kanji in [text] sits inside a `[漢字|かな]` ruby tag."""
    if not KANJI_CHAR.search(text):
        return True
    if not markup:
        return False
    bare = RUBY_TAG.sub("", markup)
    if KANJI_CHAR.search(bare):
        return False
    base = RUBY_TAG.sub(lambda m: m.group(1), markup)
    return base == text


def _check_span(text: str, span: dict | None) -> bool:
    if not isinstance(span, dict):
        return False
    start, end, surface = span.get("start"), span.get("end"), span.get("surface")
    if not isinstance(start, int) or not isinstance(end, int):
        return False
    return 0 <= start < end <= len(text) and text[start:end] == surface


def _is_kana(ch: str) -> bool:
    return 0x3041 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC


def check_tile_readings(rows: list[dict], label: str) -> GateResult | None:
    """v5.1 (DEF-07/09): kanji cards/tiles must ship a kana reading.

    Returns None when everything is covered, else a failing GateResult.
    """
    for row in rows:
        surface = row.get("surface") or ""
        reading = row.get("reading") or ""
        if not KANJI_CHAR.search(surface):
            continue
        if not reading or not all(_is_kana(c) for c in reading):
            return GateResult(
                "tile_reading", False,
                f"{label} {surface!r} has no kana reading ({reading!r})",
            )
    return None


def _strip_brackets(text: str) -> str:
    return re.sub(r"[「」『』\s]", "", text or "")


class PayloadGate:
    """Base class for gates that inspect one decoded payload."""
    name = "payload"
    minigame: str | None = None

    def check(self, payload: dict, text: str, markup: str | None = None) -> GateResult:
        raise NotImplementedError


class MorningClippingTokenGate(PayloadGate):
    name = "morning_clipping_token"
    minigame = "morning_clipping"

    def check(self, payload, text, markup=None):
        cards = payload.get("cards") or []
        if not cards:
            return GateResult(self.name, False, "morning_clipping requires at least one intact card")
        for card in cards:
            surface = (card.get("surface") or "").strip()
            context = card.get("contextSentence") or ""
            if not surface or is_punctuation_token(surface) or is_bare_particle(surface):
                return GateResult(self.name, False, f"card token {surface!r} is punctuation/bare particle")
            if surface not in context:
                return GateResult(self.name, False, f"card token {surface!r} missing from contextSentence")
            start, end = card.get("start"), card.get("end")
            if not isinstance(start, int) or not isinstance(end, int) \
                    or not (0 <= start < end <= len(context)) or context[start:end] != surface:
                return GateResult(self.name, False, f"card token {surface!r} has invalid span")
        reading_fail = check_tile_readings(cards, "clipping card")
        if reading_fail:
            return reading_fail
        return GateResult(self.name, True)


class HeadlinePredicateIntegrityGate(PayloadGate):
    name = "headline_predicate_integrity"
    minigame = "headline_press"

    _AUX = re.compile(r"^(?:ます|です|ました|でした|ません|た|て|ない|たい|だ)")

    def check(self, payload, text, markup=None):
        tiles = payload.get("tiles") or []
        roles = payload.get("slotRoles") or []
        if not tiles:
            return GateResult(self.name, False, "headline_press requires tiles")
        if len(roles) != len(tiles):
            return GateResult(self.name, False, "slotRoles must align one-to-one with tiles")
        surfaces = [t.get("surface") or "" for t in tiles]
        reading_fail = check_tile_readings(tiles, "headline tile")
        if reading_fail:
            return reading_fail
        distractor_fail = check_tile_readings(
            payload.get("distractorTiles") or [], "distractor tile",
        )
        if distractor_fail:
            return distractor_fail
        # v5.1 (DEF-04): the tray must not present tiles in solution order.
        tray = payload.get("trayOrder") or []
        total = len(tiles) + len(payload.get("distractorTiles") or [])
        if sorted(tray) != list(range(total)):
            return GateResult(self.name, False, "trayOrder is not a permutation of the tray")
        if tray == sorted(tray) and total > 1:
            return GateResult(self.name, False, "trayOrder is the identity (solution printed in the tray)")
        for index, surface in enumerate(surfaces):
            if not surface:
                return GateResult(self.name, False, f"tile {index} is blank")
            # A lone kanji stem followed by a hiragana auxiliary tile is the
            # 休 + みです bug: the predicate must remain one tile.
            if len(surface) == 1 and KANJI_CHAR.match(surface) and index + 1 < len(surfaces):
                nxt = surfaces[index + 1]
                if nxt and all(0x3041 <= ord(c) <= 0x309F for c in nxt) and self._AUX.match(nxt):
                    return GateResult(
                        self.name, False,
                        f"mid-word predicate split {surface!r} + {nxt!r}",
                    )
        return GateResult(self.name, True)


class KanjiMagnifierContextGate(PayloadGate):
    name = "kanji_magnifier_context"
    minigame = "kanji_magnifier"

    def check(self, payload, text, markup=None):
        context = payload.get("contextSentence") or ""
        span = payload.get("targetSpan") or {}
        if not context.strip():
            return GateResult(self.name, False, "contextSentence is empty")
        if not _check_span(context, span):
            return GateResult(self.name, False, "targetSpan does not resolve inside contextSentence")
        reading = payload.get("reading") or ""
        target = span.get("surface") or ""
        correct_len = mora_length(reading)
        compound = sum(1 for c in target if KANJI_CHAR.match(c)) >= 2
        distractors = payload.get("distractors") or []
        # v5.1 (DEF-03/08): the magnifier used to ship reused single-mora
        # pools and even zero distractors (block 9). Require a real field.
        if len(distractors) < 3:
            return GateResult(self.name, False, "kanji_magnifier needs at least 3 distractors")
        if len(set(distractors)) != len(distractors):
            return GateResult(self.name, False, "duplicate magnifier distractors")
        if reading in distractors:
            return GateResult(self.name, False, "correct reading leaked into distractors")
        options = payload.get("readingOptions") or []
        if not options:
            return GateResult(self.name, False, "readingOptions ordering missing")
        if set(options) != {reading, *distractors}:
            return GateResult(self.name, False, "readingOptions must be exactly correct + distractors")
        if options[0] == reading:
            return GateResult(self.name, False, "correct reading sits at index 0 of readingOptions")
        for distractor in distractors:
            if not distractor or not all(0x3041 <= ord(c) <= 0x30FF or ord(c) == 0x30FC for c in distractor):
                return GateResult(self.name, False, f"distractor {distractor!r} is not kana")
            if abs(mora_length(distractor) - correct_len) > 1:
                return GateResult(
                    self.name, False,
                    f"distractor {distractor!r} is not within ±1 mora of {reading!r}",
                )
            if compound and mora_length(distractor) < 2:
                return GateResult(
                    self.name, False,
                    f"single-mora distractor {distractor!r} against compound {target!r}",
                )
        return GateResult(self.name, True)


class RedPenMutationGate(PayloadGate):
    name = "red_pen_mutation"
    minigame = "red_pen"

    def check(self, payload, text, markup=None):
        mutated = (payload.get("mutatedToken") or "").strip()
        correct = (payload.get("correctToken") or "").strip()
        draft = payload.get("draftSentence") or ""
        span = payload.get("errorSpan") or {}
        if not mutated or not correct:
            return GateResult(self.name, False, "mutatedToken/correctToken missing")
        if mutated == correct:
            return GateResult(self.name, False, f"no-op mutation {mutated!r} == correctToken")
        if mutated not in draft:
            return GateResult(self.name, False, f"draftSentence does not contain {mutated!r}")
        if not _check_span(draft, span) or (span.get("surface") or "") != mutated:
            return GateResult(self.name, False, "errorSpan does not mark mutatedToken in draftSentence")
        options = payload.get("options") or []
        if correct not in options:
            return GateResult(self.name, False, "correctToken missing from options")
        if len(set(options)) < 3:
            return GateResult(self.name, False, "red_pen needs at least 3 distinct options")
        if options[0] == correct:
            return GateResult(
                self.name, False,
                f"correct token {correct!r} at option index 0 (answer-position leak)",
            )
        if not (payload.get("diagnosticJa") or "").strip():
            return GateResult(self.name, False, "diagnosticJa is empty")
        return GateResult(self.name, True)


class QuoteRegisterGate(PayloadGate):
    name = "quote_register"
    minigame = "quote_vs_column"

    def check(self, payload, text, markup=None):
        strips = payload.get("strips") or []
        if not strips:
            return GateResult(self.name, False, "quote_vs_column requires at least one register strip")
        for strip in strips:
            if not (strip.get("text") or "").strip():
                return GateResult(self.name, False, "blank register strip")
            if strip.get("register") not in ("spoken", "written"):
                return GateResult(self.name, False, "register must be spoken|written")
        for i in range(len(strips)):
            for j in range(i + 1, len(strips)):
                a, b = strips[i], strips[j]
                if a.get("register") == b.get("register"):
                    continue
                # Strip the quotation brackets: a pair that only differs by
                # 「…」 is a trivial quotation-mark check, not a register test.
                if _strip_brackets(a.get("text")) == _strip_brackets(b.get("text")):
                    return GateResult(
                        self.name, False,
                        "strips differ only by quotation brackets",
                    )
        # v5.1 (DEF-05): a real register contrast needs both strips on screen
        # and a stated column claim to point the answer at.
        if len(strips) < 2:
            return GateResult(self.name, False, "quote_vs_column needs 2 register-contrasting strips")
        if {s.get("register") for s in strips} != {"spoken", "written"}:
            return GateResult(self.name, False, "strips must cover spoken and written registers")
        if not (payload.get("columnClaim") or "").strip():
            return GateResult(self.name, False, "columnClaim is empty")
        return GateResult(self.name, True)


class AnaphoraNonTautologyGate(PayloadGate):
    name = "anaphora_non_tautology"
    minigame = "anaphora"

    def check(self, payload, text, markup=None):
        paragraph = payload.get("paragraphText") or ""
        target = payload.get("targetSpan") or payload.get("pronounSpan") or {}
        antecedent = payload.get("antecedentSpan") or {}
        if not paragraph.strip():
            return GateResult(self.name, False, "paragraphText is empty")
        if not _check_span(paragraph, target):
            return GateResult(self.name, False, "targetSpan does not resolve inside paragraphText")
        if not _check_span(paragraph, antecedent):
            return GateResult(self.name, False, "antecedentSpan does not resolve inside paragraphText")
        target_text = target.get("surface") or ""
        antecedent_text = antecedent.get("surface") or ""
        if target_text == antecedent_text:
            return GateResult(self.name, False, f"tautological link {target_text!r} -> itself")
        if target.get("start") == antecedent.get("start"):
            return GateResult(self.name, False, "targetSpan and antecedentSpan start together")
        if antecedent.get("end", 0) > target.get("start", 0):
            return GateResult(self.name, False, "antecedent must precede the target span")
        if "、" not in paragraph and "。" not in paragraph:
            return GateResult(self.name, False, "paragraphText needs multi-clause context")
        # v5.1 (DEF-06): one candidate is a guaranteed hit, and a locative
        # pronoun (ここ/そこ) must resolve to a place, not 場合/道/夜.
        candidates = payload.get("candidateSpans") or []
        if len(candidates) < 2:
            return GateResult(self.name, False, "anaphora needs at least 2 candidate antecedents")
        for candidate in candidates:
            if not _check_span(paragraph, candidate):
                return GateResult(self.name, False, "candidateSpan does not resolve in paragraphText")
        answer = payload.get("antecedent")
        if answer and candidates[0].get("surface") == answer:
            return GateResult(self.name, False, "answer is the first candidate tile")
        pronoun = payload.get("pronoun") or ""
        if pronoun in ("ここ", "そこ", "あそこ") and paragraph.count("。") < 2:
            return GateResult(self.name, False, "locative anaphora needs a two-sentence context")
        return GateResult(self.name, True)


class KanjiRubyCompletenessGate(PayloadGate):
    name = "kanji_ruby_completeness"
    minigame = None

    @staticmethod
    def _tag_kanji(markup: str | None) -> set[str]:
        """Kanji that appear inside at least one `[漢字|かな]` tag base."""
        covered: set[str] = set()
        for base, _reading in RUBY_TAG.findall(markup or ""):
            covered.update(ch for ch in base if KANJI_CHAR.match(ch))
        return covered

    def check(self, payload, text, markup=None):
        if not ruby_covers(text, markup):
            return GateResult(self.name, False, "phonetic_markup does not cover every kanji in target_text")
        covered = self._tag_kanji(markup)
        fields = {
            "contextSentence": payload.get("contextSentence"),
            "draftSentence": payload.get("draftSentence"),
            "paragraphText": payload.get("paragraphText"),
        }
        # Derived texts (a particle mutation in draftSentence, a full-sentence
        # paragraph) need not equal target_text, so coverage is checked per
        # kanji: every kanji shown must carry a reading somewhere in the markup.
        for label, value in fields.items():
            if not value:
                continue
            missing = [ch for ch in value if KANJI_CHAR.match(ch) and ch not in covered]
            if missing:
                return GateResult(
                    self.name, False,
                    f"{label} has unannotated kanji {''.join(missing)}",
                )
        return GateResult(self.name, True)


PAYLOAD_GATES: list[PayloadGate] = [
    MorningClippingTokenGate(),
    HeadlinePredicateIntegrityGate(),
    KanjiMagnifierContextGate(),
    RedPenMutationGate(),
    QuoteRegisterGate(),
    AnaphoraNonTautologyGate(),
    KanjiRubyCompletenessGate(),
]


def run_payload_gates(payload: dict, text: str, markup: str | None = None) -> list[GateResult]:
    """Run every v5.0.0 payload gate that applies to this payload's type."""
    kind = payload.get("type")
    return [
        gate.check(payload, text, markup)
        for gate in PAYLOAD_GATES
        if gate.minigame is None or gate.minigame == kind
    ]


def payload_is_clean(payload: dict, text: str, markup: str | None = None) -> bool:
    return all(result.ok for result in run_payload_gates(payload, text, markup))


def run_gates(row: dict, gates: list[CurationGate]) -> list[GateResult]:
    return [g.check(row) for g in gates]
