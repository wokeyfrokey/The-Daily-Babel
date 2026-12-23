"""Orchestrate: bulk dumps -> parsers -> gates -> curated N5 editions.

This module contains the only *judgment* in the laboratory: it merges the four
parsed datasets into candidate rows for the verifier, applies the ja-pack gate
list, aligns kanji runs to readings using the JMdict headword index, and then
curates five N5 newspaper editions plus one placement benchmark from real,
attributed Tatoeba sentences.

Honesty rules enforced here:
- A reading is only asserted when the maximal kanji run matches a real JMdict
  headword (kebi) EXACTLY. Context-dependent readings that a dictionary-lookup
  aligner can get wrong (e.g. 月 in 6月) are still possible, which is precisely
  why every PASS row remains subject to the human audit sheet.
- Rows with unresolved kanji runs, digits, Latin characters or dialect/slang
  markers are FLAGged (or dropped when a hard N5 gate fails), never guessed
  into PASS.
- No sentence, gloss, reading, edition headline or stroke path is authored by
  this script or by any model; every target/gloss traces to a checksummed bulk
  archive and every block keeps its upstream Tatoeba id.
- Edition layout (which real sentence goes into which section and minigame
  slot) is deterministic curation, not generated prose.

Edition/minigame contract (frozen 2b66308 BabelDatabase.sq):
- `newspaper_blocks.minigame_type` CHECK accepts exactly six values:
  morning_clipping, headline_press, kanji_magnifier, red_pen,
  quote_vs_column, anaphora.
- `the_rip` is an M3 script-lab loop, NOT a newspaper_blocks minigame; it is
  therefore intentionally absent from the DB taxonomy. The placement benchmark
  covers all six schema-legal minigames.

Usage:
    python src/build_candidates.py --smoke      # tiny subsets, fast, real data
    python src/build_candidates.py --full       # every parsed N5 row
"""

from __future__ import annotations

import argparse
import json
import random
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path

SRC = Path(__file__).resolve().parent
sys.path.insert(0, str(SRC))
from lab_common import (  # noqa: E402
    OUT_DIR, RAW_DIR, log, read_jsonl, read_ledger,
)
from validators.gates import (  # noqa: E402
    AttributionCompletenessGate, DialectSlangGate, EditorialRegisterGate,
    INANIMATE_ANTECEDENT_MARKERS, JlptGradeCeilingGate, NON_RESUMPTIVE_FRAMES,
    PragmaticModalGate, SentenceLengthGate, SovOrderGate, TIME_NOUNS, ZeroRomajiGate,
    has_resumptive_gap, is_adverbial_nominal, is_named_person,
    is_person_surface, person_link_problem,
    run_gates, run_payload_gates, standalone_nominal_at,
)

LEVEL = "N5"
# Reference Linker pool ceiling: authentic N5 rows with a demonstrable pronoun
# link are scarce, so the anaphora slots alone widen to G1-G3 (see CAPS).
ANAPHORA_LEVEL = "N5-anaphora"
MAX_SURFACE = 4  # longest kanji-run surface we attempt to match
# Historical N5 smoke slice. `--smoke` curates editions from this prefix only, so
# the frozen M6 baseline is reproducible from the full parser output.
SMOKE_SENTENCE_LIMIT = 20000

# Frozen six-way taxonomy (see module docstring). `the_rip` is M3-only.
MINIGAMES = (
    "morning_clipping",
    "headline_press",
    "kanji_magnifier",
    "red_pen",
    "quote_vs_column",
    "anaphora",
)

# Five N5 newspaper editions. Keywords are curation *hints* only: every chosen
# sentence is a real Tatoeba pair that already passed the hard N5 gates. When a
# hint bucket is empty we fall back deterministically to the highest-scoring
# remaining PASS row, so the edition layout can never disappear.
EDITIONS = (
    {
        "key": "local_bulletin",
        "edition_number": 1,
        "section_type": "bulletin",
        "title_gloss": "Local Bulletin",
        "keywords": ("町", "学校", "友達", "先生", "子ども", "人", "市", "ニュース", "知らせ"),
    },
    {
        "key": "weather",
        "edition_number": 2,
        "section_type": "weather",
        "title_gloss": "Weather",
        "keywords": ("天気", "雨", "雪", "晴", "風", "寒", "暑", "今日", "明日", "空"),
    },
    {
        "key": "cafe_notice",
        "edition_number": 3,
        "section_type": "bulletin",
        "title_gloss": "Café Notice",
        "keywords": ("コーヒー", "店", "メニュー", "パン", "食べ", "飲み", "水", "お茶", "朝"),
    },
    {
        "key": "train_directions",
        "edition_number": 4,
        "section_type": "bulletin",
        "title_gloss": "Train Directions",
        "keywords": ("電車", "駅", "切符", "乗", "行き", "来", "ホーム", "右", "左", "前"),
    },
    {
        "key": "short_interview",
        "edition_number": 5,
        "section_type": "interview",
        "title_gloss": "Short Interview",
        "keywords": ("話", "聞", "言", "思", "仕事", "学生", "名前", "友達", "日本", "好き"),
    },
)
BLOCKS_PER_EDITION = 6


def run_parser(mod_rel: str, *argv: str, force: bool = False, out_name: str | None = None) -> None:
    if out_name and (OUT_DIR / out_name).exists() and not force:
        log(f"reusing out/{out_name} (use --force-parsers to rebuild)")
        return
    cmd = [sys.executable, str(SRC / mod_rel), *argv]
    log("$ " + " ".join(Path(c).name for c in cmd))
    subprocess.run(cmd, check=True)


def load_ledger_attribution() -> list[dict]:
    ledger = read_ledger()
    by = {r["dataset_key"]: r for r in ledger}

    def attr_row(key: str) -> dict:
        e = by.get(key)
        if e is None:
            raise SystemExit(
                f"raw_data/checksums.json has no entry for '{key}'. "
                f"Run src/download_sources.py first."
            )
        return {
            "source_id": key,
            "dataset_name": e["dataset_name"],
            "license_spdx": e["license_spdx"],
            "attribution_text": e["attribution_text"],
            "source_url": e["url_used"],
            "retrieved_date": e["retrieved_utc"][:10],
            "sha256": e["sha256"],
        }

    rows = [attr_row("jmdict"), attr_row("kanjidic2"), attr_row("kanjivg")]

    # Tatoeba spans three archives; the attribution row aggregates every
    # per-file checksum recorded under 'tatoeba::<file>' ledger keys.
    tat = [r for k, r in sorted(by.items()) if k.startswith("tatoeba")]
    if not tat:
        raise SystemExit("raw_data/checksums.json has no tatoeba entries. Run download_sources.py --only tatoeba.")
    rows.append({
        "source_id": "tatoeba",
        "dataset_name": tat[0]["dataset_name"],
        "license_spdx": tat[0]["license_spdx"],
        "attribution_text": tat[0]["attribution_text"],
        "source_url": "; ".join(r["url_used"] for r in tat),
        "retrieved_date": min(r["retrieved_utc"] for r in tat)[:10],
        "sha256": "+".join(r["sha256"] for r in tat),
    })
    # Merged dataset id for kanji rows whose grade metadata and stroke paths
    # come from two upstreams; attribution text keeps both credits.
    kd, kv = rows[1], rows[2]
    rows.append({
        "source_id": "kanjidic2+kanjivg",
        "dataset_name": "KANJIDIC2 metadata merged with KanjiVG stroke paths",
        "license_spdx": "CC-BY-SA-4.0 AND CC-BY-SA-3.0",
        "attribution_text": kd["attribution_text"] + " " + kv["attribution_text"],
        "source_url": kv["source_url"],
        "retrieved_date": kv["retrieved_date"],
        "sha256": f"{kd['sha256']}+{kv['sha256']}",
    })
    return rows


# --- reading alignment ------------------------------------------------------------

def is_kanji(ch: str) -> bool:
    cp = ord(ch)
    return (
        0x4E00 <= cp <= 0x9FFF
        or 0x3400 <= cp <= 0x4DBF
        or 0xF900 <= cp <= 0xFAFF
        or 0x20000 <= cp <= 0x2FA1F
    )


def all_kana(s: str) -> bool:
    return all(0x3041 <= ord(c) <= 0x30FF or ord(c) == 0x30FC for c in s)


# Safe kanji-noun boundary: a bare JMdict headword followed by one of these
# hiragana particles is unambiguous, so it may be read as a whole-run noun.
# This is what makes 学校に / 天気は / 電車で resolvable without guessing the
# reading of the following inflected tail.
SAFE_PARTICLE_HEADS = frozenset("はがをにでへとものやかねよな")


def align_readings(text: str, readings: dict[str, str], kun_prefixes: dict[str, set[str]] | None = None):
    """Return (markup, unresolved_runs, uncertain_runs). markup uses spec-01 ruby format.

    Alignment strategy (okurigana-aware):
    1. Longest-first: try the kanji run PLUS each shrinking prefix of the
       following hiragana run as a real JMdict headword (行+く -> 行く=いく).
       The matched surface must be a dictionary entry whose reading is pure
       kana and ENDS WITH the okurigana tail; the kanji ruby is the reading
       minus that tail (いく - く = い). This kills on'yomi misassignment for
       inflected words (ぎょうく ✗, いく ✓).
    2. Whole-run noun match when the run itself is a headword and the next
       character is a safe particle boundary (学校+に) or there is no tail.
    3. Single-kanji kundoku fallback only when KANJIDIC2 confirms a kun prefix;
       those rows stay `uncertain` and are FLAGged for the tutor.
    Unmatched kanji runs are left raw and reported for FLAGging.
    """
    out: list[str] = []
    unresolved: list[str] = []
    uncertain: list[str] = []  # bare readings sitting directly on kana (M2 tokenizer resolves)
    i, n = 0, len(text)
    while i < n:
        if is_kanji(text[i]):
            j = i
            while j < n and is_kanji(text[j]):
                j += 1
            run = text[i:j]
            k = j
            while k < n and 0x3041 <= ord(text[k]) <= 0x309F:  # hiragana tail only
                k += 1
            tail_run = text[j:k]
            matched: tuple[str, str] | None = None  # (kanji_ruby, consumed_len_incl_tail)

            # 1) okurigana matches, longest tail first
            for t in range(len(tail_run), 0, -1):
                surf = run + tail_run[:t]
                if len(surf) > MAX_SURFACE:
                    continue
                for r in readings.get(surf, ()):  # try each real JMdict reading
                    if r and all_kana(r) and r.endswith(tail_run[:t]) and len(r) > t:
                        matched = (r[:len(r) - t], t)
                        break
                if matched:
                    break
            # 2) whole-run noun match at a safe particle boundary.
            #    v5.0.0 word-level reading lock: when a single kanji is
            #    followed by a particle, prefer its kun reading over an on'yomi
            #    (人+の -> ひと, never じん in 人のこと).
            if matched is None and len(run) <= MAX_SURFACE:
                safe_boundary = not tail_run or tail_run[0] in SAFE_PARTICLE_HEADS
                if safe_boundary:
                    candidates = [r for r in readings.get(run, ()) if all_kana(r)]
                    if len(run) == 1 and kun_prefixes:
                        kun = [r for r in candidates if r in kun_prefixes.get(run, set())]
                        if kun:
                            candidates = kun
                    if candidates:
                        matched = (candidates[0], 0)
            # 3) KANJIDIC2 kun-confirmed single kanji before kana (FLAGged)
            if matched is None and len(run) == 1 and tail_run:
                for r in readings.get(run, ()):
                    if all_kana(r) and kun_prefixes and r in kun_prefixes.get(run, set()):
                        matched = (r, 0)
                        uncertain.append(run)
                        break

            if matched:
                ruby, consumed = matched
                out.append(f"[{run}|{ruby}]")
                out.append(text[j:j + consumed])
                i = j + consumed
            else:
                out.append(run)
                unresolved.append(run)
                i = j
        else:
            out.append(text[i])
            i += 1
    return "".join(out), unresolved, uncertain


def sentence_uncertain(uncertain) -> str:
    return "single_kanji_bare_reading_before_kana:" + ",".join(sorted(set(uncertain)))


def structural_flags(row: dict) -> list[str]:
    flags = []
    t = row["target_text"]
    if any(ch.isdigit() for ch in t):
        flags.append("digits_present")
    if any(0xFF10 <= ord(ch) <= 0xFF19 for ch in t):
        flags.append("fullwidth_digits_present")
    if not t.endswith(("。", "！", "？", "…")):
        flags.append("unterminated_sentence")
    g = row.get("translation_gloss", "")
    if not (3 <= len(g) <= 80):
        flags.append("translation_length_unvetted")
    return flags


def build_blocks(pairs, readings, kun_prefixes, grade_by_char, valid_sources,
                 level: str | None = None):
    """Return (PASS rows, FLAG rows). Hard N5 failures are not candidates."""
    level = level or LEVEL
    hard_gates = [
        JlptGradeCeilingGate(grade_by_char, level),
        ZeroRomajiGate(("target_text",)),
        SentenceLengthGate(level),
        AttributionCompletenessGate(valid_sources),
    ]
    soft_gates = [SovOrderGate(), DialectSlangGate(), PragmaticModalGate(), EditorialRegisterGate()]
    passed, flagged = [], []
    dropped = 0
    for row in pairs:
        cand = {
            "target_text": row["target_text"],
            "phonetic_markup": None,
            "english_translation": row["translation_gloss"],
            "external_sentence_id": row["external_sentence_id"],
            "source_id": "tatoeba",
        }
        hard = run_gates(cand, hard_gates)
        if not all(r.ok for r in hard):
            dropped += 1
            continue
        soft = run_gates(cand, soft_gates)
        markup, unresolved, uncertain = align_readings(row["target_text"], readings, kun_prefixes)
        flags = structural_flags(row)
        if unresolved:
            flags.append("reading_unresolved:" + ",".join(unresolved))
        if uncertain:
            flags.append(sentence_uncertain(uncertain))
        grammar_id = assign_grammar_id(row["target_text"])
        gate_status = (
            "PASS"
            if all(r.ok for r in soft) and not unresolved and not flags
            else "FLAG"
        )
        reasons = [f"{r.gate}: {r.detail}" for r in soft if not r.ok] + flags
        out = {
            **cand,
            "phonetic_markup": None if (unresolved or not markup_has_kanji(markup)) else markup,
            "target_grammar_id": grammar_id,
            "gate_status": gate_status,
            "gate_reasons": reasons,
            # Curated-edition metadata is filled only for PASS rows.
            "edition_key": None, "edition_number": None, "section_type": None,
            "title_target": None, "title_gloss": None, "is_benchmark_test": 0,
            "block_order": None, "minigame_type": None,
            "interactive_payload_json": None,
        }
        (passed if gate_status == "PASS" else flagged).append(out)
    log(f"build_blocks: {len(passed)} PASS / {len(flagged)} FLAG / {dropped} hard-gate drops")
    return passed, flagged


def markup_has_kanji(markup: str) -> bool:
    core = "".join(ch for ch in markup if ch not in "[]|")
    return any(is_kanji(c) for c in core)


# --- grammar tagging / edition curation -------------------------------------------

GRAMMAR_CUES = (
    ("N5-GRAM-019", ("ください",)),
    ("N5-GRAM-015", ("ましょう",)),
    ("N5-GRAM-014", ("ませんでした",)),
    ("N5-GRAM-012", ("ません",)),
    ("N5-GRAM-013", ("ました",)),
    ("N5-GRAM-018", ("たい",)),
    ("N5-GRAM-021", ("しか",)),
    ("N5-GRAM-020", ("すき", "好き", "じょうず", "上手", "へた", "下手", "ほしい", "欲しい")),
    ("N5-GRAM-016", ("か。", "か？", "ですか", "ますか")),
    ("N5-GRAM-008", ("へ",)),
    ("N5-GRAM-007", ("で",)),
    ("N5-GRAM-006", ("に",)),
    ("N5-GRAM-005", ("を",)),
    ("N5-GRAM-009", ("と",)),
    ("N5-GRAM-003", ("も",)),
    ("N5-GRAM-004", ("の",)),
    ("N5-GRAM-002", ("が",)),
    ("N5-GRAM-001", ("は",)),
)


def assign_grammar_id(text: str) -> str:
    """Deterministic focus-tag assignment (a curation hint, not a parser).

    Precedence is most-specific-first so e.g. ませんでした is never tagged as
    plain ません. Every block receives a valid FK into n5_core.json; the value
    identifies the grammar focus shown to the tutor, not a full parse tree.
    """
    for grammar_id, cues in GRAMMAR_CUES:
        if any(cue in text for cue in cues):
            return grammar_id
    if text.rstrip("。！？…").endswith(("です", "でした", "だ")):
        return "N5-GRAM-001"
    return "N5-GRAM-011"


def _tokens(text: str) -> list[str]:
    """Deterministic surface tokenization for game payloads (no morphology)."""
    toks: list[str] = []
    cur = ""
    cur_kind = None
    for ch in text:
        kind = "kanji" if is_kanji(ch) else (
            "hira" if 0x3041 <= ord(ch) <= 0x309F else
            "kata" if 0x30A1 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC else
            "other"
        )
        if kind == "other":
            if cur:
                toks.append(cur)
                cur, cur_kind = "", None
            if not ch.isspace():
                toks.append(ch)
            continue
        if cur and kind != cur_kind:
            toks.append(cur)
            cur = ""
        cur += ch
        cur_kind = kind
    if cur:
        toks.append(cur)
    return toks


def _span(text: str, surface: str, start: int = 0) -> dict | None:
    idx = text.find(surface, start)
    if idx < 0:
        return None
    return {"start": idx, "end": idx + len(surface), "surface": surface}


RUBY = re.compile(r"\[([^|\[\]]+)\|([^\[\]]+)\]")


def _first_clause(text: str) -> tuple[int, int]:
    for idx, ch in enumerate(text):
        if ch in "、。！？":
            return 0, idx + 1
    return 0, len(text)


PARTICLES = ("は", "が", "を", "に", "で", "へ", "と", "も", "の")
# Reading-level distractors for kanji_magnifier: the payload asks for the
# reading, so alternatives must be kana, not unrelated kanji glyphs.
READING_DISTRACTORS = ("こう", "しょう", "き", "じ", "けん", "かん",
                       "りょく", "めい", "せい", "とう", "し", "かい")


def _first_standalone_particle(text: str) -> tuple[str, int] | None:
    """First particle-like character with a nominal left boundary.

    Substring search alone marks が inside ありがとうございます or は inside
    はじめまして. A particle must follow a kanji, katakana, or quoted/clause
    boundary; this deliberately misses all-hiragana nouns (わたしは) rather
    than producing a false red-pen target.
    """
    for idx, ch in enumerate(text):
        if idx == 0 or ch not in PARTICLES:
            continue
        prev = text[idx - 1]
        if is_kanji(prev) or _is_katakana(prev) or prev in "」』！？。、":
            return ch, idx
    return None


def _japanese_tile_pool(passed: list[dict]) -> list[str]:
    """Distinct Japanese surface tokens from the PASS pool, for tile distractors.

    Headline tiles are decoded by reassembling Japanese surfaces; English
    glosses (the old pool) are unusable as draggable tiles. Tokens keep their
    curated order so the pool is deterministic across runs.
    """
    seen: set[str] = set()
    out: list[str] = []
    for row in passed:
        for tok in _tokens(row["target_text"]):
            if tok in seen or not (1 <= len(tok) <= 6):
                continue
            if all(c in "、。！？…「」『』（） " for c in tok):
                continue
            seen.add(tok)
            out.append(tok)
    return out


def _word_tokens(text: str) -> list[str]:
    """Intact word/chunk tokenizer for the v5.0.0 game payloads.

    Script-run tokenization (see [_tokens]) splits a conjugated predicate such
    as 休みです into 休 + みです, which the Headline Predicate Integrity gate
    rejects. This tokenizer keeps a kanji/kana predicate together and only
    separates a particle that follows a kanji/katakana noun, plus punctuation.
    """
    tokens: list[str] = []
    buf = ""

    def flush() -> None:
        nonlocal buf
        if buf:
            tokens.append(buf)
            buf = ""

    i = 0
    while i < len(text):
        ch = text[i]
        if ch in "、。！？…「」『』（）()":
            flush()
            tokens.append(ch)
            i += 1
            continue
        if ch in _WORD_PARTICLES:
            if not buf:
                tokens.append(ch)
                i += 1
                continue
            prev = buf[-1]
            # DEF-10: `で` glued to the following kana (です/でし…) is the
            # copula, not the locative particle: never split it into
            # one-character `で` + `す` tiles.
            copula = ch == "で" and text[i + 1:i + 2] in ("す", "し")
            if not copula and (is_kanji(prev) or _is_katakana(prev)):
                flush()
                tokens.append(ch)
            else:
                buf += ch
            i += 1
            continue
        buf += ch
        i += 1
    flush()
    return tokens


_CONTENT_PARTICLES = frozenset("のにはがをでともへやかねよ")
_WORD_PARTICLES = frozenset("はがをにでへとも")
_PUNCT_CHARS = frozenset("、。！？…「」『』（）()")


def _is_content_token(token: str) -> bool:
    return bool(token) and not all(c in _PUNCT_CHARS for c in token) \
        and not (len(token) == 1 and token in _CONTENT_PARTICLES)


def _content_span(text: str, token: str, start: int = 0) -> dict | None:
    return _span(text, token, start)


def _roles_for(tokens: list[str]) -> list[str]:
    """Map each tile to TOPIC / BODY / ENDING (v5.0.0 SyntacticRole).

    Only the final *content* tile is the ENDING; particles and punctuation are
    BODY glue. The payload gate requires a role per tile, not per word.
    """
    content = [i for i, tok in enumerate(tokens) if _is_content_token(tok)]
    first, last = (content[0], content[-1]) if content else (-1, -1)
    roles: list[str] = []
    for index, token in enumerate(tokens):
        if not _is_content_token(token):
            roles.append("BODY")
        elif index == last:
            roles.append("ENDING")
        elif index == first:
            roles.append("TOPIC")
        else:
            roles.append("BODY")
    return roles


_SMALL_KANA = frozenset("ゃゅょぁぃぅぇぉゎャュョァィゥェォヮ")


def _mora_len(text: str) -> int:
    return sum(
        1 for ch in text
        if (0x3041 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC) and ch not in _SMALL_KANA
    )


READING_POOL = (
    "あした", "きょう", "あさ", "ひる", "よる", "がっこう", "せんせい",
    "ともだち", "でんしゃ", "えき", "みず", "やま", "かわ", "うみ", "そら",
    "はな", "くるま", "いえ", "まち", "ひと", "とき", "こと", "もの",
    "ため", "ところ", "かんがえ", "きもち", "しごと", "べんきょう",
    "せいかつ", "じかん", "しんぶん", "てんき", "りょうり", "かいもの",
    "さんぽ", "しゅくだい", "へいわ", "ゆうき", "ことば", "もんだい",
    "こたえ", "りゆう", "ばしょ", "みち", "かぜ", "ゆき", "あめ",
    "き", "く", "け", "こ", "し", "ち", "に", "ひ", "み", "り", "じ",
    "とう", "こう", "しょう", "かん", "けん", "せい", "かい",
)


def _reading_distractors(reading: str, target: str) -> list[str]:
    """Length-matched, compound-plausible kana distractors (spec 01 gate 3)."""
    correct_len = _mora_len(reading)
    compound = sum(1 for c in target if is_kanji(c)) >= 2
    pool = []
    for candidate in READING_POOL:
        if candidate == reading:
            continue
        if abs(_mora_len(candidate) - correct_len) > 1:
            continue
        if compound and _mora_len(candidate) < 2:
            continue
        pool.append(candidate)
    pool = list(dict.fromkeys(pool))
    if pool:
        start = sum(map(ord, target)) % len(pool)
        pool = (pool + pool)[start:start + 4]
    return pool[:4]


def _scene_badge_id(section_type: str | None, edition_key: str | None) -> str:
    key = (edition_key or "").strip()
    if "train" in key:
        return "train"
    if "cafe" in key:
        return "cafe"
    section = (section_type or "bulletin").strip()
    return section if section in ("bulletin", "weather", "sports", "interview", "editorial") else "bulletin"


def _reading_for(surface: str, markup: str) -> str:
    for base, reading in RUBY.findall(markup):
        if base == surface:
            return reading
    return ""


# --- v5.0.1 audit fixes (DEF-02..11) -----------------------------------------
#
# Per-block deterministic shuffles: every option list a learner sees must be
# ordered by a seed carried in the data itself, never by runtime randomness
# (replay stability) and never with the solution sitting at index 0 (the
# answer-position leak the audit found). `random.Random(str)` is deterministic
# across CPython runs; the output is baked into the payload JSON, so the DB is
# the single source of truth.
ATTESTED_READINGS: dict[str, tuple[str, ...]] = {}
KUN_PREFIXES: dict[str, set[str]] = {}

# JMDict 2067260: the standalone headword 人 is read ひと (its primary
# reading); the smoke slice of the parsed dictionary only carried the
# suffix reading じん, which produced `[人|じん]の…` — wrong on any bare
# 人 noun. Merged into the reading index at load time (see main()).
SUPPLEMENTAL_READINGS: dict[str, tuple[str, ...]] = {"人": ("ひと", "じん")}

# The smoke dictionary slice is capped, so guarantee the corrected headword
# itself lands in `lexical_items` too (DEF-16 invariant test asserts it).
LEXICAL_SUPPLEMENTS: tuple[dict, ...] = (
    {
        "jmdict_ent_seq": 2067260,
        "headword_script": "人",
        "primary_reading": "ひと",
        "alt_readings": ["じん"],
        "pos_tag": "noun (common)",
        "lexical_stratum": "wago",
        "gloss_en": "person; people",
        "gloss_ja": "ひと。人間。",
    },
)


def _rng_for(cand: dict, purpose: str) -> random.Random:
    """Stable per-block seed keyed by the corpus sentence id."""
    return random.Random(f"{cand.get('external_sentence_id', '')}|{purpose}")


def _shuffled_off_first(rng: random.Random, answer: str, options: list[str]) -> list[str]:
    """Shuffle `options`; guarantee `answer` is never at index 0."""
    items = list(dict.fromkeys(options))
    rng.shuffle(items)
    if len(items) > 1 and items[0] == answer:
        items[0], items[-1] = items[-1], items[0]
    return items


_KANA_READINGS: list[str] | None = None


def _attested_kana_readings() -> list[str]:
    """Every dictionary reading in the full headword index, longest-first dedup."""
    global _KANA_READINGS
    if _KANA_READINGS is None:
        seen: set[str] = set()
        out: list[str] = []
        for entries in ATTESTED_READINGS.values():
            for reading in entries:
                if reading in seen or not reading or not all_kana(reading):
                    continue
                seen.add(reading)
                out.append(reading)
        _KANA_READINGS = out
    return _KANA_READINGS


def _ruby_spans(markup: str) -> tuple[str, list[tuple[int, int, str]]]:
    """Recover (plain_text, [(start, end, reading)]) ruby coverage over the base."""
    parts: list[str] = []
    spans: list[tuple[int, int, str]] = []
    cursor = 0
    length = 0
    for match in RUBY.finditer(markup or ""):
        gap = markup[cursor:match.start()]
        parts.append(gap)
        length += len(gap)
        base, reading = match.group(1), match.group(2)
        spans.append((length, length + len(base), reading))
        parts.append(base)
        length += len(base)
        cursor = match.end()
    parts.append((markup or "")[cursor:])
    return "".join(parts), spans


def _token_reading(surface: str, start: int, text: str, markup: str) -> str:
    """Full kana yomi of one word token, composed from overlapping ruby tags.

    An exact `[surface|reading]` tag miss used to leave kanji tiles/cards with an
    empty reading even though the sentence carried full ruby; a later fix sliced
    the tag reading by character index, so 父 shipped ち and 明日 shipped あし.
    The yomi of a whole `[base|reading]` tag is the tag's reading, never a
    character-count slice. A token that only partially covers a tag has no
    recoverable kana boundary, so this returns "" and the caller falls back to
    `_dictionary_reading` for the whole word.
    """
    if not any(is_kanji(c) for c in surface):
        return ""
    if start < 0:
        return ""
    plain, spans = _ruby_spans(markup)
    if plain != text:
        return ""
    end = start + len(surface)
    out: list[str] = []
    index = start
    while index < end:
        hit = next(
            (tag for tag in spans if tag[0] <= index < tag[1]), None,
        )
        if hit is None:
            out.append(plain[index])
            index += 1
            continue
        tag_start, tag_end, reading = hit
        if tag_start < start or tag_end > end:
            return ""  # partial ruby tag: no kana boundary inside this token
        out.append(reading)
        index = tag_end
    reading = "".join(out)
    return "" if any(is_kanji(c) for c in reading) else reading


def _dictionary_reading(surface: str) -> str:
    for reading in ATTESTED_READINGS.get(surface, ()):
        if reading and all_kana(reading):
            return reading
    return ""


def _is_pure_token(token: str) -> bool:
    return bool(token) and not all(c in "、。！？…「」『』（）() " for c in token)


def _reading_distractors_v5(reading: str, target: str, rng: random.Random) -> list[str]:
    """>=3 distinct whole-word kana distractors, mora-matched, per-block seed.

    Replaces the old fixed 1-mora pool (`ひ/み/り/じ`) that block 3/15/33 reused
    verbatim and that starved long compounds (block 9) down to zero options.
    Candidates are real dictionary readings, so every wrong option is also a
    plausible future answer.
    """
    correct_len = _mora_len(reading)
    compound = sum(1 for c in target if is_kanji(c)) >= 2
    pool: list[str] = []
    seen: set[str] = set()
    for candidate in dict.fromkeys(list(READING_POOL) + _attested_kana_readings()):
        # Set membership (not `in pool`): the headword index yields ~233k kana
        # readings, so a list scan here was quadratic and stalled the build.
        if candidate == reading or candidate in seen:
            continue
        mora = _mora_len(candidate)
        if abs(mora - correct_len) > 1:
            continue
        if compound and mora < 2:
            continue
        seen.add(candidate)
        pool.append(candidate)
    rng.shuffle(pool)
    return pool[:4]


PLACE_NOUNS = frozenset(
    "道 庭 店 家 町 駅 公園 場所 所 会社 学校 部屋 山 川 海 橋 病院 銀行 郵便局 図書室 "
    "こうえん みせ いえ みち".split(),
)
LOCATIVE_PRONOUNS = frozenset({"ここ", "そこ", "あそこ"})
DETERMINERS = frozenset({"その", "この", "あの"})
ANAPHORA_INANIMATE_SET = frozenset({"それ", "これ", "あれ"})


def _nominal_candidates(text: str, pidx: int) -> list[dict]:
    """Every kanji/katakana nominal token with a clean boundary before pidx.

    Reference Linker needs at least two plausible antecedents (DEF-06); the old
    payload shipped exactly one, so tapping was a coin flip against a
    guaranteed hit. The scan advances a cursor so a repeated noun (この本…あの本)
    yields one span per occurrence instead of collapsing onto the first mention.
    """
    boundary = "はがをにでへとものや、。！？…」』）"
    seen: set[tuple[int, str]] = set()
    out: list[dict] = []
    cursor = 0
    for tok in _tokens(text):
        start = text.find(tok, cursor)
        if start < 0:
            continue
        if start >= pidx:
            break
        cursor = start + len(tok)
        kanji_ish = any(is_kanji(c) for c in tok)
        kata = len(tok) >= 2 and all(_is_katakana(c) for c in tok)
        if not (kanji_ish or kata):
            continue
        nxt = text[start + len(tok): start + len(tok) + 1]
        if nxt and nxt not in boundary and not nxt.isspace():
            continue
        key = (start, tok)
        if key in seen:
            continue
        seen.add(key)
        out.append({"start": start, "end": start + len(tok), "surface": tok})
    return out


_POS_INDEX: dict[str, set[str]] | None = None


def _pos_index() -> dict[str, set[str]]:
    """JMdict headword -> POS tags, loaded once from the parsed hand-off."""
    global _POS_INDEX
    if _POS_INDEX is None:
        index: dict[str, set[str]] = {}
        path = OUT_DIR / "lexical_items.jsonl"
        if path.exists():
            for row in read_jsonl(path):
                surface = row.get("headword_script")
                if surface:
                    index.setdefault(surface, set()).add(row.get("pos_tag") or "")
        _POS_INDEX = index
    return _POS_INDEX


_GLOSS_INDEX: dict[str, str] | None = None


def _gloss_index() -> dict[str, str]:
    """JMdict headword -> first non-empty English gloss, loaded once."""
    global _GLOSS_INDEX
    if _GLOSS_INDEX is None:
        index: dict[str, str] = {}
        path = OUT_DIR / "lexical_items.jsonl"
        if path.exists():
            for row in read_jsonl(path):
                surface = row.get("headword_script")
                gloss = (row.get("gloss_en") or "").strip()
                if surface and gloss and surface not in index:
                    index[surface] = gloss
        _GLOSS_INDEX = index
    return _GLOSS_INDEX


def _dictionary_gloss(surface: str) -> str:
    return _gloss_index().get(surface, "")


def _nominal_pos(surface: str) -> bool:
    """False when JMdict knows `surface` only as a verb/adjective/prefix stem.

    A Reference Linker answer has to be the noun the pronoun stands for, not the
    stem of a predicate (好もうと… it -> 好 was a verb stem, not a noun).
    Unknown surfaces are allowed: absence from JMdict is not evidence.
    """
    tags = _pos_index().get(surface)
    if not tags:
        return True
    return any(tag.startswith("noun") or tag.startswith("counter")
               or "adjectival nouns" in tag for tag in tags)


HIRA_RUN = re.compile(r"[\u3041-\u3096]+")


def _predicate_stem_at(text: str, start: int, end: int) -> bool:
    """True when `text[start:end]` is a kanji stem, not a noun mention.

    Structural checks cannot see this: 歌手が歌う。その歌… has 歌 twice, once
    inside 歌手 and once as the stem of the verb 歌う. JMdict settles it - if the
    kanji plus its okurigana run is a known predicate (歌う, 答える) and not also
    a noun, the surface is a stem there. Unknown strings are allowed: absence
    from JMdict is not evidence.
    """
    run = HIRA_RUN.match(text[end:])
    if not run:
        return False
    tags = {tag.lower() for tag in _pos_index().get(text[start:end] + run.group(0), ())}
    if not tags:
        return False
    predicate = any("verb" in tag or "adjective (keiyoushi)" in tag for tag in tags)
    nominal = any(tag.startswith("noun") or tag.startswith("counter")
                  or "adjectival nouns" in tag for tag in tags)
    return predicate and not nominal


def _prior_nominal_mention(text: str, head: str, limit: int) -> int:
    """Nearest prior mention of `head` that is actually used as a noun."""
    best = -1
    for match in re.finditer(re.escape(head), text[:limit]):
        start, end = match.start(), match.end()
        if not standalone_nominal_at(text, start, end):
            continue
        if _predicate_stem_at(text, start, end):
            continue
        best = start
    return best


def _determiner_head(text: str, pidx: int, pronoun: str) -> dict | None:
    """For その/この/あの: the following noun, which must be a prior *word*.

    A head noun that only appears as a fragment of a longer word is not a prior
    mention: その歌 is unresolvable when 歌 has only ever appeared inside 歌手 or
    as the stem of 歌う.
    """
    match = re.match(r"[\u3400-\u9fff]+", text[pidx + len(pronoun):])
    if not match:
        return None
    head = match.group(0)
    compound = pronoun + head
    if (text[pidx + len(compound):pidx + 2 * len(compound)] == compound
            or text[pidx - len(compound):pidx] == compound):
        return None  # その日その日: a fixed reduplicative expression
    prior = _prior_nominal_mention(text, head, pidx)
    if prior < 0:
        return None
    return {"start": pidx + len(pronoun), "end": pidx + len(pronoun) + len(head),
            "surface": head}


# Reference Linker (anaphora) candidates are *authentic* Tatoeba rows only.
#
# The previous implementation rewrote a Tatoeba sentence into a synthetic
# multi-clause paragraph while keeping the upstream id (e.g. 84024's text became
# "町に赤い花がさいていました。…"). That makes target_text untraceable: the id no
# longer resolves to the shipped sentence on tatoeba.org, and the invented text
# also smuggled vocabulary past the N5 gate that re-ran before the rewrite.
#
# The N5 G1-G2 ceiling is narrow enough that the 20k smoke slice holds no usable
# anaphora row, so this pool is drawn from the *whole* sentence bank. Only the
# anaphora slots widen: the general N5 pool stays the 20k prefix, which is why
# `main()` slices `pairs` after the parser writes the complete file.
def _pronoun_hits(text: str) -> list[tuple[int, str]]:
    """Every standalone determiner/locative/pronoun occurrence, left to right."""
    hits: list[tuple[int, str]] = []
    locatives = {"ここ", "そこ", "あそこ"}
    for pronoun in sorted(ANAPHORA_PRONOUNS + DETERMINER_PRONOUNS, key=len, reverse=True):
        start = 0
        while True:
            idx = text.find(pronoun, start)
            if idx < 0:
                break
            nxt = text[idx + len(pronoun):idx + len(pronoun) + 1]
            if pronoun in DETERMINER_PRONOUNS:
                if nxt and is_kanji(nxt):
                    hits.append((idx, pronoun))
            elif not nxt or nxt in PRONOUN_FOLLOW_OK or (pronoun in locatives and nxt == "で"):
                # であれ / あれよあれよ / あれやこれや are fixed idiomatic
                # strings, not the demonstrative pronoun あれ.
                if pronoun == "あれ" and (
                        nxt == "よ"
                        or (idx > 0 and text[idx - 1] in "でよ")
                        or text.startswith(("あれよあれ", "あれやこれ",
                                            "あれもこれ", "あれかこれ"), idx)):
                    start = idx + 1
                    continue
                if pronoun in ANAPHORA_INANIMATE_SET and text[idx + 2:idx + 4] == "から":
                    # それから / これから / あれから: a conjunction ("then"), not
                    # a pronoun that resumes an earlier noun.
                    start = idx + 1
                    continue
                hits.append((idx, pronoun))
            start = idx + 1
    return sorted(set(hits))


def _find_pronoun(text: str) -> tuple[int, str] | None:
    """Earliest anaphor that can actually resolve, else the earliest occurrence.

    The first pronoun in a sentence is not always the one with an antecedent:
    この本の方があの本よりも古い。 opens on この, whose head 本 has no earlier
    mention, while あの本 at index 6 does. Returning the resolvable occurrence
    lets the Reference Linker ask about the real anaphor instead of dropping the
    row for an unresolvable one.
    """
    hits = _pronoun_hits(text)
    if not hits:
        return None
    for pidx, pronoun in hits:
        if _anaphora_antecedent(text, pidx, pronoun):
            return (pidx, pronoun)
    return hits[0]


def authentic_anaphora_pool(pairs, readings, kun_prefixes, grade_by_char,
                            valid_sources, gated: list[dict] | None = None) -> list[dict]:
    """Authentic Tatoeba rows passing the N5 hard/soft gates and the anaphora gate.

    `gated` lets the caller hand over rows that already went through `build_blocks`
    (the full-mode build gates the same list), so the only extra work here is the
    anaphora payload gate.
    """
    ceiling = JlptGradeCeilingGate(grade_by_char, ANAPHORA_LEVEL)
    prefiltered = []
    for row in pairs:
        text = row.get("target_text") or ""
        if not any(_anaphora_antecedent(text, pidx, pronoun)
                   for pidx, pronoun in _pronoun_hits(text)):
            continue
        if not ceiling.check({"target_text": text}).ok:
            continue
        prefiltered.append(row)
    if gated is None:
        passed, _flagged = build_blocks(prefiltered, readings, kun_prefixes,
                                        grade_by_char, valid_sources,
                                        level=ANAPHORA_LEVEL)
    else:
        wanted = {id(r) for r in prefiltered}
        passed = [r for r in gated if id(r) in wanted]
    ready: list[dict] = []
    for row in passed:
        payload = build_payload("anaphora", row, row["target_grammar_id"], [])
        if all(g.ok for g in run_payload_gates(payload, row["target_text"],
                                               row.get("phonetic_markup"))):
            ready.append(row)
    ready.sort(key=lambda r: _row_tiebreak(r))
    log(f"authentic anaphora pool: {len(ready)} {ANAPHORA_LEVEL} rows "
        f"(from {len(prefiltered)} pronoun candidates in {len(pairs)} sentences)")
    return ready


def _spoken_variant(text: str) -> str:
    """Mechanical polite-print -> casual-spoken rewrite for register strips.

    Only the sentence-final copula/auxiliar changes; no new vocabulary, so
    every kanji in the strip keeps its ruby coverage in the row markup.
    """
    core = text.rstrip("。！？…")
    for formal, casual in (
        ("ています", "てる"),
        ("でいます", "てる"),
        ("ません", "ない"),
        ("ください", "くれる？"),
        ("下さい", "くれる？"),
        ("でした", "だった"),
        ("ます", "る"),
        ("です", "だ"),
    ):
        if core.endswith(formal):
            core = core[: len(core) - len(formal)] + casual
            break
    return f"「{core}！」"


def build_payload(minigame: str, cand: dict, grammar_id: str, distractor_pool: list[str]):
    """v5 payload + Contract A envelope.

    Contract A (M7) adds the release-level identity keys to every payload:
    `payload_version`, `article_id`, `sentence_id`, `sentence_references`,
    the reserved-but-empty `variantChallenges`, and the optional
    `pitchAccentMora` (only emitted when an attested pitch-accent row exists —
    the pipeline never invents one).
    """
    payload = _build_payload_v5(minigame, cand, grammar_id, distractor_pool)
    payload["payload_version"] = 1
    payload["article_id"] = cand.get("edition_key") or "unassigned"
    payload["sentence_id"] = str(cand.get("external_sentence_id") or "")
    payload["sentence_references"] = list(cand.get("sentence_references") or [])
    payload["variantChallenges"] = []
    mora = cand.get("pitch_accent_mora")
    if mora is not None:
        payload["pitchAccentMora"] = mora
    return payload


def _build_payload_v5(minigame: str, cand: dict, grammar_id: str, distractor_pool: list[str]):
    text = cand["target_text"]
    markup = cand.get("phonetic_markup") or ""
    tokens = _tokens(text)
    word_tokens = _word_tokens(text)
    ruby = RUBY.findall(markup)
    section = cand.get("section_type")
    scene_badge = _scene_badge_id(section, cand.get("edition_key"))

    if minigame == "headline_press":
        tile_rows = []
        cursor = 0
        for i, tok in enumerate(word_tokens):
            start = text.find(tok, cursor)
            if start < 0:
                start = text.find(tok)
            if start >= 0:
                cursor = start + len(tok)
            reading = _token_reading(tok, start, text, markup) or _dictionary_reading(tok)
            if not reading and _is_pure_token(tok) and not any(is_kanji(c) for c in tok):
                reading = tok  # kana-only tiles carry their own reading
            tile_rows.append({"surface": tok, "reading": reading, "slotIndex": i, "english": _dictionary_gloss(tok)})
        target = max(
            (i for i, tok in enumerate(word_tokens) if _is_content_token(tok)),
            key=lambda i: (len(word_tokens[i]), -i),
            default=0,
        )
        present = set(word_tokens)
        candidates = [s for s in distractor_pool
                      if 2 <= len(s) <= 5 and s not in present and s not in text
                      and (_dictionary_reading(s) or all_kana(s))]
        if len(candidates) < 3:
            candidates += [s for s in ("学校", "先生", "友達", "天気", "電車",
                                       "食べる", "行く", "見る", "大きい", "静か")
                           if s not in present and s not in text and s not in candidates]

        def quality(s: str) -> int:
            katakana = all(_is_katakana(c) for c in s)
            return ((2 if any(is_kanji(c) for c in s) else 0)
                    + (2 if katakana else 0)
                    + (1 if 2 <= len(s) <= 4 else 0))

        candidates = sorted(candidates, key=lambda s: -quality(s))[:15]
        if candidates:
            start = sum(map(ord, text)) % len(candidates)
            picks = list(dict.fromkeys((candidates + candidates)[start:start + 3]))
        else:
            picks = []
        distractor_tiles = [
            {"surface": s,
             "reading": _dictionary_reading(s) or (s if all_kana(s) else ""),
             "english": _dictionary_gloss(s)}
            for s in picks
        ]
        # DEF-04: the tray used to print tiles in solution order, which solved
        # the puzzle before the learner touched it. Bake a non-identity tray
        # permutation into the payload; the UI renders it verbatim.
        rng = _rng_for(cand, "headline-tray")
        tray_len = len(word_tokens) + len(picks)
        tray_order = list(range(tray_len))
        rng.shuffle(tray_order)
        if tray_len > 1 and tray_order == sorted(tray_order):
            tray_order[0], tray_order[-1] = tray_order[-1], tray_order[0]
        return {
            "schema_version": 1,
            "type": "headline_press",
            "tiles": tile_rows,
            "slotRoles": _roles_for(word_tokens),
            "sceneBadgeId": scene_badge,
            "targetSlotIndex": target,
            "correctOrder": list(range(len(word_tokens))),
            "distractorTiles": distractor_tiles,
            "trayOrder": tray_order,
            "ruleId": grammar_id,
        }
    if minigame == "kanji_magnifier":
        focus = ruby[0] if ruby else (tokens[0] if tokens else text[:1])
        span = _span(text, focus[0]) if isinstance(focus, tuple) else _span(text, focus)
        reading = focus[1] if isinstance(focus, tuple) else ""
        rng = _rng_for(cand, "magnifier")
        distractors = _reading_distractors_v5(
            reading, (span or {}).get("surface", text[:1]), rng,
        )
        return {
            "schema_version": 1,
            "type": "kanji_magnifier",
            "contextSentence": text,
            "targetSpan": (span or {"start": 0, "end": 1, "surface": text[:1]}),
            "reading": reading,
            "distractors": distractors,
            # DEF-03: the UI used to print `correct + distractors`, so the
            # first tile was always the answer. Ship the render order.
            "readingOptions": _shuffled_off_first(rng, reading, [reading] + distractors),
            "reveal": "dict_form",
            "ruleId": grammar_id,
        }
    if minigame == "red_pen":
        found = _first_standalone_particle(text)
        rng = _rng_for(cand, "red-pen")
        if found:
            particle, idx = found
            mutated = next(p for p in ("を", "に", "が", "は", "で", "と", "へ") if p != particle)
            draft = text[:idx] + mutated + text[idx + 1:]
            others = [p for p in ("は", "が", "を", "に", "で", "と", "へ")
                      if p not in (particle, mutated)][:2]
            return {
                "schema_version": 1,
                "type": "red_pen",
                "mode": "particle_choice",
                "draftSentence": draft,
                "mutatedToken": mutated,
                "correctToken": particle,
                "errorSpan": {"start": idx, "end": idx + 1, "surface": mutated},
                "options": _shuffled_off_first(rng, particle, [particle, mutated] + others),
                "diagnosticJa": f"ここは「{particle}」が正しい助詞です。",
                "ruleId": grammar_id,
            }
        tok = next((t for t in word_tokens if _is_content_token(t)), text[:1])
        idx = text.find(tok)
        mutated = (tok[:-1] + "だ") if len(tok) > 1 and not tok.endswith("だ") else (tok + "な")
        if mutated == tok:
            mutated = tok + "だ"
        draft = text[:idx] + mutated + text[idx + len(tok):]
        return {
            "schema_version": 1,
            "type": "red_pen",
            "mode": "token_choice",
            "draftSentence": draft,
            "mutatedToken": mutated,
            "correctToken": tok,
            "errorSpan": {"start": idx, "end": idx + len(mutated), "surface": mutated},
            "options": _shuffled_off_first(rng, tok, [tok, mutated, "は", "が"]),
            "diagnosticJa": f"「{tok}」の形が正しいです。",
            "ruleId": grammar_id,
        }
    if minigame == "quote_vs_column":
        m = re.search(r"[「『](.*?)[」』]", text)
        strips: list[dict] = []
        rng = _rng_for(cand, "quote")
        narration = ""
        if m and (text[:m.start()] + text[m.end():]).strip("、 "):
            inner = m.group(1)
            narration = (text[:m.start()] + text[m.end():]).strip("、 ")
            strips.append({"text": inner, "register": "spoken"})
            strips.append({"text": narration, "register": "written"})
            quote_span = _span(text, inner, m.start(1)) or {"start": 0, "end": len(text), "surface": text}
            evidence = {"start": m.start(), "end": m.end(), "surface": text[m.start():m.end()]}
            answer = "quote"
            column_claim = narration
        else:
            # DEF-05: a lone written strip taught nothing. The column claim
            # stays verbatim; the spoken strip is the same sentence run
            # through a mechanical casual-register transform.
            spoken = _spoken_variant(text)
            strips.append({"text": spoken, "register": "spoken"})
            strips.append({"text": text, "register": "written"})
            quote_span = None
            evidence = {"start": 0, "end": len(text), "surface": text}
            answer = "column"
            column_claim = text
        rng.shuffle(strips)
        return {
            "schema_version": 1,
            "type": "quote_vs_column",
            "quoteSpan": quote_span,
            "columnClaim": column_claim,
            "evidenceSpan": evidence,
            "answer": answer,
            "strips": strips,
            "ruleId": grammar_id,
        }
    if minigame == "anaphora":
        pron = _find_pronoun(text)
        if pron:
            pidx, pronoun = pron
            resolved = _anaphora_antecedent(text, pidx, pronoun)
            antecedent = resolved["surface"] if resolved else None
            antecedent_span = resolved
            # Candidate tray: the answer first, then one span per *distinct*
            # other surface anywhere in the sentence. Short N4 rows often name
            # the antecedent only once, and a repeated noun (この本…あの本) must
            # not put two identical tiles in the tray, so surfaces are deduped.
            candidates: list[dict] = [resolved] if resolved else []
            seen_surfaces = {antecedent} if antecedent else set()
            for span in _nominal_candidates(text, len(text)):
                surface = span["surface"]
                if surface in seen_surfaces:
                    continue
                seen_surfaces.add(surface)
                candidates.append(span)
            # The answer must never be the first tile the learner taps.
            rng = _rng_for(cand, "anaphora")
            rng.shuffle(candidates)
            if len(candidates) > 1 and candidates[0]["surface"] == antecedent:
                candidates[0], candidates[-1] = candidates[-1], candidates[0]
            target_span = {"start": pidx, "end": pidx + len(pronoun), "surface": pronoun}
            return {
                "schema_version": 1,
                "type": "anaphora",
                "paragraphText": text,
                "pronoun": pronoun,
                "pronounSpan": target_span,
                "targetSpan": target_span,
                "antecedent": antecedent,
                "antecedentSpan": antecedent_span,
                "candidateSpans": candidates,
                "answer": antecedent,
                "ruleId": grammar_id,
            }
        content = [(t, _span(text, t)) for t in word_tokens if _is_content_token(t)]
        content = [(t, s) for t, s in content if s]
        if len(content) >= 2:
            antecedent, antecedent_span = content[0]
            target_text, target_span = content[-1]
        else:
            antecedent, antecedent_span = (content[0] if content else (text[:1], None))
            target_text, target_span = antecedent, None
        return {
            "schema_version": 1,
            "type": "anaphora",
            "paragraphText": text,
            "pronoun": None,
            "pronounSpan": None,
            "targetSpan": target_span,
            "antecedent": antecedent,
            "antecedentSpan": antecedent_span,
            "candidateSpans": [antecedent_span] if antecedent_span else [],
            "answer": antecedent,
            "ruleId": grammar_id,
        }
    # morning_clipping
    cards = []
    cursor = 0
    roles = _roles_for(word_tokens)
    for index, tok in enumerate(word_tokens):
        if not _is_content_token(tok):
            continue
        start = text.find(tok, cursor)
        if start < 0:
            start = text.find(tok)
        if start < 0:
            continue
        cursor = start + len(tok)
        reading = _token_reading(tok, start, text, markup) or _dictionary_reading(tok)
        if not reading and not any(is_kanji(c) for c in tok):
            reading = tok  # kana-only cards carry their own reading
        cards.append({
            "surface": tok,
            "reading": reading,
            "english": _dictionary_gloss(tok),
            "contextSentence": text,
            "start": start,
            "end": start + len(tok),
            "syntacticRole": roles[index],
        })
    if not cards:
        a, b = _first_clause(text)
        cards.append({
            "surface": text[a:b],
            "reading": text[a:b] if all_kana(text[a:b]) else "",
            "english": _dictionary_gloss(text[a:b]),
            "contextSentence": text,
            "start": a, "end": b, "syntacticRole": "BODY",
        })
    first = cards[0]
    return {
        "schema_version": 1,
        "type": "morning_clipping",
        "contextSentence": text,
        "clippingSpan": {"start": first["start"], "end": first["end"], "surface": first["surface"]},
        "headlineGloss": cand["english_translation"],
        "cards": cards,
        "summarySlots": [
            {"surface": card["surface"], "slotIndex": i}
            for i, card in enumerate(cards)
        ],
        "ruleId": grammar_id,
    }


def _politeness_bonus(text: str) -> int:
    core = text.rstrip("。！？…")
    if core.endswith(("です", "ます", "でした", "ました", "ません", "ください")):
        return 6
    return 0


def _informal_penalty(text: str) -> int:
    core = text.rstrip("。！？…")
    if core.endswith(("だ", "だよ", "だね", "だぞ", "だぜ", "かい", "さ", "な", "よ", "ぞ", "ぜ")):
        return 4
    return 0


ANAPHORA_PRONOUNS = ("これ", "それ", "あれ", "彼女", "彼", "ここ", "そこ", "あそこ")
# Its/Kono/Ano are adnominal determiners: they resolve to the previously
# mentioned instance of the noun they head (DEF-06 payloads use その花).
DETERMINER_PRONOUNS = ("その", "この", "あの")

# A standalone pronoun may be followed by a case/topic particle, punctuation, or
# end of string. Excluding で/と/ま rejects lexicalised connectives and adverbs:
# それとも, それで, そこで, これまで. Requiring a boundary also rejects
# あれ-ば (condition), それ-た (verb 逸れる), and ここ-ち (心地).
PRONOUN_FOLLOW_OK = frozenset("はがをにものへやかねよら、。！？…」』） 　")


def _is_katakana(ch: str) -> bool:
    return 0x30A1 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC


ANAPHORA_PERSON_PRONOUNS = frozenset({"彼", "彼女", "彼ら", "彼女ら"})
PERSON_ANTECEDENT_SUFFIXES = ("さん", "さま", "氏", "君", "ちゃん")


def _is_nominal_char(ch: str) -> bool:
    """Kanji or katakana: the only characters the script-run tokeniser names."""
    return is_kanji(ch) or _is_katakana(ch)


def _person_antecedent(text: str, pidx: int, pronoun: str = "") -> dict | None:
    """Named person (`…さん/氏/君`) introduced before a clause-initial 彼/彼女."""
    if pidx > 0 and text[pidx - 1] not in "、。":
        return None  # exophoric third person: no clause it can resume
    best: tuple[int, int, str] | None = None
    for suffix in PERSON_ANTECEDENT_SUFFIXES:
        idx = text.rfind(suffix, 0, pidx)
        if idx < 0:
            continue
        end = idx + len(suffix)
        start = idx
        while start > 0 and _is_nominal_char(text[start - 1]):
            start -= 1
        if start == idx:
            continue
        if best is None or start > best[0]:
            best = (start, end, text[start:end])
    if best is None:
        return None
    start, end, surface = best
    if text[end:pidx].strip() == "、":
        return None  # ウッドさん、彼に…: the name is addressed, not resumed
    if person_link_problem(pronoun, surface):
        return None  # 彼 -> 奥さん / 彼女 -> 父さん: gender contradiction
    return {"start": start, "end": end, "surface": surface}


def _anaphora_antecedent(text: str, pidx: int, pronoun: str) -> dict | None:
    """Resolve one anaphor to an antecedent that the shipped gate accepts.

    Shared contract with `validators.gates.anaphora_link_problem`: determiner ->
    an independent prior mention of the head noun, locative -> a known place
    noun, third person -> a named person of the matching gender, and
    それ/これ/あれ -> the nearest earlier *thing* nominal that carries a case
    particle (は/が/を/も). A person, personal pronoun, interrogative, adverbial
    or time word can never be the referent of a thing pronoun, and a genitive
    `Xのそれ` is the modifier rather than the head noun.
    """
    if pronoun in DETERMINER_PRONOUNS:
        head = _determiner_head(text, pidx, pronoun)
        if not head:
            return None
        if not _nominal_pos(head["surface"]):
            return None  # その言う…: the "head" is a predicate stem
        prior = _prior_nominal_mention(text, head["surface"], pidx)
        if prior < 0:
            return None
        return {"start": prior, "end": prior + len(head["surface"]),
                "surface": head["surface"]}
    if pronoun in LOCATIVE_PRONOUNS:
        return next((c for c in reversed(_nominal_candidates(text, pidx))
                     if c["surface"] in PLACE_NOUNS), None)
    if pronoun in ANAPHORA_PERSON_PRONOUNS:
        return _person_antecedent(text, pidx, pronoun)
    if pidx > 0 and text[pidx - 1] == "の":
        return None  # Nのそれ: the pronoun is the modifier, not the head noun
    for candidate in reversed(_nominal_candidates(text, pidx)):
        surface = candidate["surface"]
        if is_person_surface(surface) or is_adverbial_nominal(surface) \
                or surface in TIME_NOUNS:
            continue  # a thing pronoun never resumes a person/time/adverbial
        if not _nominal_pos(surface):
            continue  # verb/adjective stem (好もうと…), not a referent noun
        end = candidate["end"]
        if end >= len(text) or text[end] not in INANIMATE_ANTECEDENT_MARKERS:
            continue  # modifier or adverbial noun: not a referent
        gap = text[end:pidx]
        if any(link in gap for link in NON_RESUMPTIVE_FRAMES):
            continue  # embedded clause: the pronoun resumes the situation
        if not has_resumptive_gap(gap):
            continue  # same-clause noun: not a resumption
        return candidate
    return None


def _antecedent_before(text: str, pidx: int) -> dict | None:
    """Antecedent for the pronoun starting at `pidx` (None when unresolvable)."""
    for idx, pronoun in _pronoun_hits(text):
        if idx == pidx:
            return _anaphora_antecedent(text, pidx, pronoun)
    return None


def _minigame_fit(minigame: str, row: dict) -> int:
    """Content affinity used to place a real sentence into the best game slot."""
    text = row["target_text"]
    has_quote = bool(re.search(r"[「『].*?[」』]", text))
    pronoun_hit = _find_pronoun(text)
    has_pronoun = pronoun_hit is not None
    has_particle = _first_standalone_particle(text) is not None
    has_kanji = any(is_kanji(c) for c in text)
    tokens = _tokens(text)
    if minigame == "quote_vs_column":
        return 20 if has_quote else 2 + _politeness_bonus(text) // 3
    if minigame == "anaphora":
        if pronoun_hit and _antecedent_before(text, pronoun_hit[0]):
            return 20
        return 6 if has_pronoun else 2
    if minigame == "kanji_magnifier":
        return 10 if has_kanji else 0
    if minigame == "red_pen":
        return 8 if has_particle else 0
    if minigame == "headline_press":
        return 6 if 2 <= len(tokens) <= 8 else 2
    # morning_clipping
    return 6 if ("、" in text or len(text) <= 20) else 2


def _row_tiebreak(row: dict) -> int:
    sid = str(row["external_sentence_id"])
    return int(sid) if sid.isdigit() else 0


# Scarcest semantic slots first: anaphora and genuine quotations are rarer than
# kanji-bearing or particle-bearing rows, so they must not be consumed by
# another minigame's allocation.
PICK_ORDER = ("anaphora", "quote_vs_column", "red_pen",
              "kanji_magnifier", "headline_press", "morning_clipping")


def curate_editions(passed: list[dict], distractor_pool: list[str],
                    anaphora_pool: list[dict] | None = None) -> tuple[list[dict], list[dict]]:
    """Allocate one row per (minigame, edition), then assemble editions.

    Selection happens category-first across all six editions, not edition-first:
    otherwise edition 1 could consume the only quotation-bearing row as a
    headline tile and starve edition 4's quote_vs_column block. Keywords only
    nudge the choice; `_minigame_fit` carries the semantic requirement.

    Anaphora is drawn from `anaphora_pool` (authentic Tatoeba rows that already
    pass the full gate stack). The N5 G1-G2 ceiling leaves fewer than six such
    rows in the bank, so a row may be reused across two editions; rewriting a
    Tatoeba sentence while keeping its upstream id would break traceability.
    """
    remaining = sorted(passed, key=_row_tiebreak)
    benchmark_spec = {
        "key": "n5_placement_benchmark",
        "edition_number": 6,
        "section_type": "benchmark",
        "title_gloss": "N5 Placement Benchmark",
        "keywords": (),
    }
    specs = list(EDITIONS) + [benchmark_spec]
    per_edition: list[list[tuple[str, dict]]] = [[] for _ in specs]
    bench_seen: set[str] = set()
    anaphora_pool = list(anaphora_pool or [])
    if not anaphora_pool:
        raise SystemExit(
            "no authentic N5 anaphora rows passed the gate stack; refusing to "
            "fabricate Tatoeba text. If out/sentence_pairs.jsonl is the old 20k "
            "smoke slice, re-run with --force-parsers.")
    if len(anaphora_pool) < len(specs):
        log(f"anaphora supply {len(anaphora_pool)} < {len(specs)} editions; "
            "reusing authentic rows rather than rewriting Tatoeba sentences")

    for minigame in PICK_ORDER:
        for edition_idx, spec in enumerate(specs):
            benchmark = edition_idx == len(specs) - 1
            if minigame == "anaphora":
                best = anaphora_pool[edition_idx % len(anaphora_pool)]
                remaining = [r for r in remaining
                             if r["external_sentence_id"] != best["external_sentence_id"]]
            else:
                if not remaining:
                    break
                scored = []
                for row in remaining:
                    text = row["target_text"]
                    score = sum(8 for kw in spec["keywords"] if kw in text)
                    score += 4 * _minigame_fit(minigame, row)
                    score += _politeness_bonus(text)
                    score -= _informal_penalty(text)
                    score += 2 if len(text) <= 22 else 0
                    gid = row["target_grammar_id"] or ""
                    if benchmark and gid not in bench_seen:
                        score += 8
                    scored.append((-score, _row_tiebreak(row), row))
                scored.sort(key=lambda t: (t[0], t[1]))
                best = scored[0][2]
                remaining = [r for r in remaining if r is not best]
            per_edition[edition_idx].append((minigame, best))
            if benchmark:
                bench_seen.add(best["target_grammar_id"] or "")

    # A sentence may only be reused for the same minigame in another edition when
    # the authentic supply is smaller than the edition count. Say so on the row
    # instead of letting two editions look like independent corpus hits.
    anaphora_counts = Counter(row["external_sentence_id"]
                              for group in per_edition
                              for minigame, row in group if minigame == "anaphora")

    curated: list[dict] = []
    for edition_idx, spec in enumerate(specs):
        chosen = sorted(per_edition[edition_idx], key=lambda pair: MINIGAMES.index(pair[0]))
        if not chosen:
            continue
        title_row = min((row for _, row in chosen),
                        key=lambda r: (len(r["target_text"]), _row_tiebreak(r)))
        for order, (minigame, source_row) in enumerate(chosen, start=1):
            # Copy: the curated row must not mutate the pre-curation pool that
            # `candidate_blocks_pool.jsonl` promises to keep pristine.
            row = dict(source_row)
            if minigame == "anaphora" and anaphora_counts[
                    row["external_sentence_id"]] > 1:
                row["gate_reasons"] = list(row.get("gate_reasons") or []) + [
                    "anaphora: authentic Tatoeba row reused across editions "
                    "(N5 G1-G2 anaphora supply < edition count)"]
            grammar_id = row["target_grammar_id"] or assign_grammar_id(row["target_text"])
            row.update({
                "edition_key": spec["key"],
                "edition_number": spec["edition_number"],
                "section_type": spec["section_type"],
                "title_target": title_row["target_text"],
                "title_gloss": spec["title_gloss"],
                "is_benchmark_test": 1 if edition_idx == len(specs) - 1 else 0,
                "block_order": order,
                "minigame_type": minigame,
                "target_grammar_id": grammar_id,
                "interactive_payload_json": None,
            })
            # Edition metadata (section_type / edition_key) must be on the row
            # before the payload is built: it drives sceneBadgeId.
            payload = build_payload(minigame, row, grammar_id, distractor_pool)
            failures = [r for r in run_payload_gates(
                payload, row["target_text"], row.get("phonetic_markup")) if not r.ok]
            if failures:
                # A payload gate failure is a pipeline defect, never a learner
                # row: keep the row out of the release path and say why.
                row["gate_status"] = "FLAG"
                row["gate_reasons"] = [
                    f"{r.gate}: {r.detail}" for r in failures
                ] + list(row.get("gate_reasons") or [])
                log(f"payload FLAG {minigame} {row['target_text']!r}: "
                    + "; ".join(r.detail for r in failures))
            row["interactive_payload_json"] = payload
            curated.append(row)
    return curated, remaining


# --------------------------------------------------------------------------- #
# JLPT tier assignment for dictionary rows.
#
# A character's tier is the EASIEST JLPT level allowed to show it, taken from the
# ruling already encoded in validators/gates.py (JlptGradeCeilingGate.CAPS =
# {"N5": 2, "N4": 4, "N3": 6, "N2": 8, "N1": 8}): G1-G2 -> N5, G3-G4 -> N4,
# G5-G6 -> N3. Grades 9-10 stay out of the release ladder entirely (spec 01
# "exclude 9-10 ... from N5-N2"), as does any character KANJIDIC2 does not grade.
#
# KANJIDIC2 grade 8 is the whole secondary (name-kanji) jōyō block, and both N2
# and N1 admit it, so grade alone cannot split it. The split follows
# Project Specs/project_monolith_master_specification.md, where N2 targets
# ~1,200-1,500 cumulative kanji and N1 the full 2,136 jōyō ("G8 secondary jōyō
# (top 1,500 freq)"). Grade-8 characters are ranked by how many attested JMdict
# headwords contain them - a deterministic frequency proxy computed only from
# data we already ingest, so nothing is asserted beyond the sources - and the
# top slice fills the remaining N2 budget; the tail becomes N1.
TIER_LADDER = ("N5", "N4", "N3", "N2", "N1")
N2_CUMULATIVE_KANJI_BUDGET = 1500


def _tier_of_grade(grade):
    """'N5'..'N3' for school grades, 'G8' for the secondary block, else None."""
    if grade is None or grade in (9, 10):
        return None
    if grade <= 2:
        return "N5"
    if grade <= 4:
        return "N4"
    if grade <= 6:
        return "N3"
    return "G8"


def assign_tiers(kanji_meta, lexical):
    """Return ({character: 'N5'..'N1'}, {kanji: jmdict_headword_count})."""
    counts: dict[str, int] = {}
    for r in lexical:
        for ch in set(r.get("headword_script") or ""):
            if is_kanji(ch):
                counts[ch] = counts.get(ch, 0) + 1
    tier: dict[str, str] = {}
    g8: list[tuple[int, str]] = []
    for r in kanji_meta:
        ch = r["character"]
        t = _tier_of_grade(r.get("grade"))
        if t is None:
            continue
        if t == "G8":
            g8.append((-counts.get(ch, 0), ch))
        else:
            tier[ch] = t
    g8.sort()  # attestation count desc, then codepoint asc: fully deterministic
    n2_slots = max(0, N2_CUMULATIVE_KANJI_BUDGET - len(tier))
    for i, (_, ch) in enumerate(g8):
        tier[ch] = "N2" if i < n2_slots else "N1"
    return tier, counts


def _word_tier(text, tier_by_char):
    """A word belongs to the hardest tier demanded by any of its kanji."""
    worst = 0
    for ch in text:
        if not is_kanji(ch):
            continue
        t = tier_by_char.get(ch)
        if t is None:
            return None  # hyōgai / ungraded kanji: not release material
        worst = max(worst, TIER_LADDER.index(t))
    return TIER_LADDER[worst]


def build_lexical(items, tier_by_char, row_limit):
    rows = []
    for it in items:
        hw = it.get("headword_script") or ""
        jlpt = _word_tier(hw, tier_by_char) if hw else "N5"
        if jlpt is None:
            jlpt = "ungraded"
        rows.append({**it, "jlpt_tag": jlpt, "source_id": "jmdict",
                     "gate_status": "PASS" if (jlpt != "ungraded"
                                               and it["gloss_en"] != "(gloss pending)")
                     else "FLAG"})
        if row_limit and len(rows) >= row_limit:
            break
    return rows


def build_characters(strokes, kanji_meta, tier_by_char):
    rows = []
    for s in strokes:
        ch = s["character"]
        cp = ord(ch)
        # Canonical 92 base kana only (mirrors parse_kanjivg emit-time guard).
        from parsers.parse_kanjivg import KANA_SET  # local import keeps startup cheap
        if cp in range(0x3041, 0x3100) or cp == 0x30FC:
            if ch not in KANA_SET:
                continue
            rows.append({
                "character_literal": ch, "script_type": "kana",
                "grade": None, "classical_radical": None, "skip_code": None,
                "accepted_stroke_count": s["stroke_count"], "target_level": "kana",
                "stroke_paths_json": {"canvas": s["canvas"], "paths": s["paths"]},
                "source_id": "kanjivg",
            })
    by_grade = {r["character"]: r for r in kanji_meta}
    for s in strokes:
        ch = s["character"]
        meta = by_grade.get(ch)
        if meta is None:
            continue
        level = tier_by_char.get(ch)
        if level is None:
            continue  # grade 9-10 / ungraded: outside the N5-N1 ladder
        rows.append({
            "character_literal": ch, "script_type": "kanji",
            "grade": meta.get("grade"), "classical_radical": meta.get("classical_radical"),
            "skip_code": meta.get("skip_code"),
            # The accepted count must be what the learner actually draws, so the
            # shipped KanjiVG geometry is authoritative and KANJIDIC2 is only the
            # fallback: the two disagree on 107 glyphs (KANJIDIC2 records the
            # Chinese variant count, e.g. 5 for the 4-path 牙).
            "accepted_stroke_count": s["stroke_count"] or meta.get("stroke_count"),
            "target_level": level,
            "stroke_paths_json": {"canvas": s["canvas"], "paths": s["paths"]},
            "source_id": "kanjidic2+kanjivg",
        })
    return rows


def corpus_frequencies(pairs, lexical, max_form_len=8):
    """How many times each dictionary form occurs as a word in the sentence bank.

    The release lexicon needs a frequency ranking and JMdict ent_seq order is not
    one: this dump starts at 1000000 (the EDICT-era additions block), so its first
    rows are ヽ, ヾ, ゝ, ゞ and 1000210/あおば (a retired Shinkansen stop) rather than
    core vocabulary. Counting real corpus occurrences uses only data the laboratory
    already ingests and is fully deterministic.

    Matching is greedy longest-match: at each position the longest dictionary form
    (up to max_form_len) is taken and scanning resumes after it. Plain substring
    counting is useless here because Japanese has no word boundaries - measuring
    substrings gave 歯, 葉 and 波 all exactly 162,444 hits (the count of は) and put
    刃 at the head of the N1 lexicon.

    Known limitation, stated rather than hidden: longest-match can mis-segment an
    unknown compound, so a rare long form may take a count away from the common
    short word inside it. This is a ranking signal for a bounded release lexicon,
    not a corpus statistics product.
    """
    forms = set()
    for r in lexical:
        for key in ("headword_script", "primary_reading"):
            v = r.get(key)
            if v and 1 <= len(v) <= max_form_len:
                forms.add(v)
    counts = {f: 0 for f in forms}
    if not counts:
        return counts
    lengths = sorted({len(f) for f in forms}, reverse=True)
    for p in pairs:
        text = p.get("target_text") or ""
        n = len(text)
        i = 0
        while i < n:
            for ln in lengths:
                if i + ln > n:
                    continue
                s = text[i:i + ln]
                if s in counts:
                    counts[s] += 1
                    i += ln
                    break
            else:
                i += 1
    return counts


def dump_dictionary_handoff(kanji_meta, strokes, lexical, pairs, row_limit, label,
                            annotate_freq):
    """Write candidate_script_characters.jsonl + candidate_lexical_items.jsonl.

    Shared by --smoke/--full and the standalone --dictionaries-only refresh that
    build_full_jlpt.py runs after the full dumps are parsed, so the two hand-off
    files always describe the parse that is actually on disk.

    `annotate_freq` adds the corpus_freq ranking key (see corpus_frequencies) that
    build_verified_db.py uses to budget the release lexicon; it stays off for
    --smoke so the certified M6 artifact remains byte-identical.
    """
    tier_by_char, _attested = assign_tiers(kanji_meta, lexical)
    lex_rows = build_lexical(lexical, tier_by_char, row_limit)
    if annotate_freq:
        # Only the full-mode hand-off carries corpus_freq: it is the ranking key the
        # verifier uses to budget the release lexicon. Smoke rows stay byte-identical
        # to the certified M6 artifact.
        freq = corpus_frequencies(pairs, lex_rows)
        for r in lex_rows:
            r["corpus_freq"] = max(
                freq.get(r.get("headword_script") or "", 0),
                freq.get(r.get("primary_reading") or "", 0))
    # The capped smoke slice truncates 人 to its suffix reading only; guarantee
    # the corrected headword row exists (DEF-11/16 invariant test).
    lex_rows = [{**sup, "jlpt_tag": "N5", "source_id": "jmdict",
                 "gate_status": "PASS"} for sup in LEXICAL_SUPPLEMENTS] + \
        [r for r in lex_rows if r.get("headword_script") != "人"]
    char_rows = build_characters(strokes, kanji_meta, tier_by_char)
    with (OUT_DIR / "candidate_lexical_items.jsonl").open(
            "w", encoding="utf-8", newline="\n") as f:
        for r in lex_rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    with (OUT_DIR / "candidate_script_characters.jsonl").open(
            "w", encoding="utf-8", newline="\n") as f:
        for r in char_rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    n_pass = sum(1 for r in lex_rows if r["gate_status"] == "PASS")
    by_tier: dict[str, int] = {}
    for r in char_rows:
        by_tier[r["target_level"]] = by_tier.get(r["target_level"], 0) + 1
    lex_by_tier: dict[str, int] = {}
    for r in lex_rows:
        if r["gate_status"] == "PASS":
            lex_by_tier[r["jlpt_tag"]] = lex_by_tier.get(r["jlpt_tag"], 0) + 1
    log(f"dictionaries[{label}]: characters {len(char_rows)} "
        f"({', '.join(f'{t}={by_tier[t]}' for t in sorted(by_tier))}) | "
        f"lexical {len(lex_rows)} rows, {n_pass} PASS "
        f"({', '.join(f'{t}={lex_by_tier[t]}' for t in sorted(lex_by_tier))})")
    return lex_rows, char_rows


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--smoke", action="store_true")
    mode.add_argument("--full", action="store_true")
    mode.add_argument("--dictionaries-only", action="store_true",
                      help="Refresh only candidate_script_characters.jsonl and "
                           "candidate_lexical_items.jsonl from the full dumps; "
                           "candidate_blocks.jsonl and the sentence gates are "
                           "left untouched.")
    ap.add_argument("--force-parsers", action="store_true")
    args = ap.parse_args(argv)
    mode_name = "smoke" if args.smoke else "full"

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    # Switching --smoke <-> --full must never silently reuse the other mode's
    # parser output (M1 reused stale kanji_meta/lexical/sentence slices).
    marker = OUT_DIR / ".build_mode"
    previous = marker.read_text(encoding="utf-8").strip() if marker.exists() else ""
    force = args.force_parsers or previous != mode_name
    if force and previous and previous != mode_name:
        log(f"parser mode changed {previous}->{mode_name}; rebuilding parsed out/")

    # The smoke slice has to know grade-3 kanji: the Reference Linker ceiling
    # widens to G1-G3, but an unparsed grade is quarantined as "unknown to
    # KANJIDIC2" and would silently cap the pool at G1-G2 again. The frozen M6
    # dictionary hand-off stays G1-G2 (see handoff_meta below).
    grades = "1,2,3" if args.smoke else ""
    run_parser("parsers/parse_kanjidic2.py", *([f"--grades={grades}"] if grades else []),
               force=force, out_name="kanji_meta.jsonl")
    run_parser("parsers/parse_jmdict.py", "--limit", "2000" if args.smoke else "0",
               force=force, out_name="lexical_items.jsonl")
    run_parser("parsers/parse_tatoeba.py", "--max-sentences", "0",
               force=force, out_name="sentence_pairs.jsonl")
    run_parser("parsers/parse_kanjivg.py", "--kana", "--from-kanji-meta", "--from-sentences",
               force=force, out_name="stroke_paths.jsonl")
    marker.write_text(mode_name + "\n", encoding="utf-8")

    attribution = load_ledger_attribution()
    valid_sources = {a["source_id"] for a in attribution}
    kanji_meta = list(read_jsonl(OUT_DIR / "kanji_meta.jsonl"))
    grade_by_char = {r["character"]: r.get("grade") for r in kanji_meta}
    # The anaphora ceiling sees every parsed grade; the general N5 pool and the
    # dictionary hand-off keep the certified G1-G2 slice so `--smoke` artifacts
    # (240 kanji / 332 characters / 163 words) stay byte-identical.
    handoff_meta = kanji_meta
    pool_grade_by_char = grade_by_char
    if args.smoke:
        handoff_meta = [r for r in kanji_meta if r.get("grade") in (1, 2)]
        pool_grade_by_char = {c: g for c, g in grade_by_char.items() if g in (1, 2)}
    strokes = list(read_jsonl(OUT_DIR / "stroke_paths.jsonl"))
    # The parser always writes the complete linked-sentence bank; --smoke only
    # narrows the *general* N5 pool to the historical 20k prefix, so curation still
    # starts from the same 361-row M6 slice. The anaphora pool below reads the full
    # list instead.
    pairs_all = list(read_jsonl(OUT_DIR / "sentence_pairs.jsonl"))
    pairs = pairs_all[:SMOKE_SENTENCE_LIMIT] if args.smoke else pairs_all
    lexical = list(read_jsonl(OUT_DIR / "lexical_items.jsonl"))

    if args.dictionaries_only:
        # Dictionary hand-off only: no sentence gates, no edition curation, so the
        # block files a previous stage produced stay exactly as they are.
        with (OUT_DIR / "attribution.jsonl").open("w", encoding="utf-8", newline="\n") as f:
            for a in attribution:
                f.write(json.dumps(a, ensure_ascii=False) + "\n")
        dump_dictionary_handoff(kanji_meta, strokes, lexical, pairs, 0,
                                "dictionaries-only", annotate_freq=True)
        return 0

    readings: dict[str, tuple] = {}
    with (OUT_DIR / "headword_readings.tsv").open(encoding="utf-8") as f:
        for line in f:
            surface, joined = line.rstrip("\n").split("\t")
            readings.setdefault(surface, tuple(joined.split("|")))

    def kun_prefix_map(meta_rows):
        m: dict[str, set[str]] = {}
        for r in meta_rows:
            prefixes = set()
            for kun in r.get("kunyomi", []):
                head = kun.rstrip("-").split(".")[0]
                if head and all(0x3041 <= ord(c) <= 0x309F for c in head):
                    prefixes.add(head)
            m[r["character"]] = prefixes
        return m

    kun_prefixes = kun_prefix_map(kanji_meta)
    # v5.1 audit fixes: merge the standalone 人/ひと reading (DEF-11) into the
    # headword index the aligner sees, and publish the full index + kunyomi
    # prefixes for the payload builder (distractor harvest, ruby attestation).
    for surface, extra in SUPPLEMENTAL_READINGS.items():
        merged = list(dict.fromkeys(list(extra) + list(readings.get(surface, ()))))
        readings[surface] = tuple(merged)
    ATTESTED_READINGS.update(readings)
    KUN_PREFIXES.update(kun_prefixes)
    row_limit = 300 if args.smoke else 0
    passed, flagged = build_blocks(pairs, readings, kun_prefixes, pool_grade_by_char,
                                   valid_sources)
    tile_pool = _japanese_tile_pool(passed)
    anaphora_pool = authentic_anaphora_pool(
        pairs_all, readings, kun_prefixes, grade_by_char, valid_sources)
    curated, leftover = curate_editions(passed, tile_pool, anaphora_pool)
    blocks = curated + flagged

    def dump(name, rows):
        with (OUT_DIR / name).open("w", encoding="utf-8", newline="\n") as f:
            for r in rows:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")

    dump("candidate_blocks.jsonl", blocks)
    # Full N5 candidate pool (all machine-PASS rows before editorial curation),
    # kept for tutor sampling and future edition expansion. Not ingested into
    # the release DB directly; only curated editions carry payloads.
    dump("candidate_blocks_pool.jsonl", passed)
    dump("attribution.jsonl", attribution)
    lex_rows, char_rows = dump_dictionary_handoff(handoff_meta, strokes, lexical, pairs,
                                                 row_limit, mode_name,
                                                 annotate_freq=not args.smoke)

    n_pass = sum(1 for b in blocks if b["gate_status"] == "PASS")
    editions = sorted({b["edition_key"] for b in blocks if b["edition_key"]})
    kana_n = sum(1 for c in char_rows if c["script_type"] == "kana")
    kanji_n = sum(1 for c in char_rows if c["script_type"] == "kanji")
    log(f"build_candidates[{mode_name}]: "
        f"blocks {len(blocks)} ({n_pass} PASS) | editions {len(editions)} "
        f"({sum(1 for b in blocks if b.get('is_benchmark_test'))} benchmark blocks) | "
        f"lexical {len(lex_rows)} | characters {kana_n} kana + {kanji_n} kanji | "
        f"attribution {len(attribution)} | candidate pool {len(passed)} PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
