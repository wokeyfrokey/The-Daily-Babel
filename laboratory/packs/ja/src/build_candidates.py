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
import re
import subprocess
import sys
from pathlib import Path

SRC = Path(__file__).resolve().parent
sys.path.insert(0, str(SRC))
from lab_common import (  # noqa: E402
    OUT_DIR, RAW_DIR, log, read_jsonl, read_ledger,
)
from validators.gates import (  # noqa: E402
    AttributionCompletenessGate, DialectSlangGate, EditorialRegisterGate,
    JlptGradeCeilingGate, PragmaticModalGate, SentenceLengthGate, SovOrderGate,
    ZeroRomajiGate, run_gates,
)

LEVEL = "N5"
MAX_SURFACE = 4  # longest kanji-run surface we attempt to match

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
    rows.append({
        "source_id": "babel-grammar-n5-core",
        "dataset_name": "The Daily Babel N5 core grammar (verifier draft)",
        "license_spdx": "NOASSERTION",
        "attribution_text": (
            "Original pedagogical descriptions citing Genki I (3rd ed.), "
            "Tae Kim's Guide to Learning Japanese, and IKY reference grammar; "
            "pending native-tutor sign-off (see n5_core.json review_status)."
        ),
        "source_url": "verifier/packs/ja/grammar_rules/n5_core.json",
        "retrieved_date": rows[0]["retrieved_date"],
        "sha256": None,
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
            # 2) whole-run noun match at a safe particle boundary
            if matched is None and len(run) <= MAX_SURFACE:
                safe_boundary = not tail_run or tail_run[0] in SAFE_PARTICLE_HEADS
                if safe_boundary:
                    for r in readings.get(run, ()):
                        if all_kana(r):
                            matched = (r, 0)
                            break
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


def build_blocks(pairs, readings, kun_prefixes, grade_by_char, valid_sources):
    """Return (PASS rows, FLAG rows). Hard N5 failures are not candidates."""
    hard_gates = [
        JlptGradeCeilingGate(grade_by_char, LEVEL),
        ZeroRomajiGate(("target_text",)),
        SentenceLengthGate(LEVEL),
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


def build_payload(minigame: str, cand: dict, grammar_id: str, distractor_pool: list[str]):
    text = cand["target_text"]
    markup = cand.get("phonetic_markup") or ""
    tokens = _tokens(text)
    ruby = RUBY.findall(markup)
    if minigame == "headline_press":
        tile_rows = [
            {"surface": tok, "reading": "", "slotIndex": i}
            for i, tok in enumerate(tokens)
        ]
        target = max(range(len(tokens)), key=lambda i: (len(tokens[i]), -i)) if tokens else 0
        distractor_tiles = [
            {"surface": g, "reading": ""}
            for g in distractor_pool[:3]
        ]
        return {
            "schema_version": 1,
            "minigame": "headline_press",
            "tiles": tile_rows,
            "targetSlotIndex": target,
            "correctOrder": list(range(len(tokens))),
            "distractorTiles": distractor_tiles,
            "ruleId": grammar_id,
        }
    if minigame == "kanji_magnifier":
        focus = ruby[0] if ruby else (tokens[0] if tokens else text[:1])
        span = _span(text, focus[0]) if isinstance(focus, tuple) else _span(text, focus)
        reading = focus[1] if isinstance(focus, tuple) else ""
        distractors = [c for c in "日月火水木金土大小上下" if c not in text][:4]
        return {
            "schema_version": 1,
            "minigame": "kanji_magnifier",
            "targetSpan": (span or {"start": 0, "end": 1, "surface": text[:1]}),
            "reading": reading,
            "distractors": distractors,
            "reveal": "dict_form",
            "ruleId": grammar_id,
        }
    if minigame == "red_pen":
        particles = ("は", "が", "を", "に", "で", "へ", "と", "も", "の")
        found = next(((p, text.find(p)) for p in particles if p in text), None)
        if found:
            particle, idx = found
            options = [particle] + [p for p in ("は", "が", "を", "に", "で", "へ", "と", "も") if p != particle][:3]
            return {
                "schema_version": 1,
                "minigame": "red_pen",
                "mode": "particle_choice",
                "errorSpan": {"start": idx, "end": idx + 1, "surface": particle, "expected": particle},
                "options": options,
                "ruleId": grammar_id,
            }
        tok = tokens[0] if tokens else text[:1]
        span = _span(text, tok) or {"start": 0, "end": 1, "surface": text[:1]}
        return {
            "schema_version": 1,
            "minigame": "red_pen",
            "mode": "token_choice",
            "errorSpan": {**span, "expected": tok},
            "options": [tok, "は", "が", "を"],
            "ruleId": grammar_id,
        }
    if minigame == "quote_vs_column":
        m = re.search(r"[「『](.*?)[」』]", text)
        if m:
            inner = m.group(1)
            quote_span = _span(text, inner, m.start(1)) or {"start": 0, "end": len(text), "surface": text}
            answer = "quote"
        else:
            quote_span = None
            answer = "column"
        a, b = _first_clause(text)
        return {
            "schema_version": 1,
            "minigame": "quote_vs_column",
            "quoteSpan": quote_span,
            "columnClaim": cand["english_translation"],
            "evidenceSpan": {"start": a, "end": b, "surface": text[a:b]},
            "answer": answer,
            "ruleId": grammar_id,
        }
    if minigame == "anaphora":
        pronoun = next((p for p in ("これ", "それ", "あれ", "この", "その", "あの", "彼女", "彼", "ここ", "そこ", "あそこ") if p in text), None)
        if pronoun:
            pidx = text.find(pronoun)
            before = [t for t in tokens if text.find(t) < pidx and t != pronoun]
            antecedent = before[-1] if before else None
            return {
                "schema_version": 1,
                "minigame": "anaphora",
                "pronoun": pronoun,
                "pronounSpan": {"start": pidx, "end": pidx + len(pronoun), "surface": pronoun},
                "antecedent": antecedent,
                "antecedentSpan": _span(text, antecedent) if antecedent else None,
                "answer": antecedent,
                "ruleId": grammar_id,
            }
        tok = tokens[0] if tokens else text[:1]
        return {
            "schema_version": 1,
            "minigame": "anaphora",
            "pronoun": None,
            "pronounSpan": None,
            "antecedent": tok,
            "antecedentSpan": _span(text, tok),
            "answer": tok,
            "ruleId": grammar_id,
        }
    # morning_clipping
    a, b = _first_clause(text)
    return {
        "schema_version": 1,
        "minigame": "morning_clipping",
        "clippingSpan": {"start": a, "end": b, "surface": text[a:b]},
        "headlineGloss": cand["english_translation"],
        "summarySlots": [{"surface": t, "slotIndex": i} for i, t in enumerate(tokens)],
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


def _minigame_fit(minigame: str, row: dict) -> int:
    """Content affinity used to place a real sentence into the best game slot."""
    text = row["target_text"]
    has_quote = bool(re.search(r"[「『].*?[」』]", text)) or bool(re.search(r"(?:と言|と思|と聞|と答)", text))
    has_pronoun = any(p in text for p in ("これ", "それ", "あれ", "この", "その", "あの", "彼女", "彼", "ここ", "そこ", "あそこ"))
    has_particle = any(p in text for p in ("は", "が", "を", "に", "で", "へ", "と", "も", "の"))
    has_kanji = any(is_kanji(c) for c in text)
    tokens = _tokens(text)
    if minigame == "quote_vs_column":
        return 20 if has_quote else 2 + _politeness_bonus(text) // 3
    if minigame == "anaphora":
        return 20 if has_pronoun else 2
    if minigame == "kanji_magnifier":
        return 10 if has_kanji else 0
    if minigame == "red_pen":
        return 8 if has_particle else 0
    if minigame == "headline_press":
        return 6 if 2 <= len(tokens) <= 8 else 2
    # morning_clipping
    return 6 if ("、" in text or len(text) <= 20) else 2


def _assign_minigames(chosen: list[dict]) -> list[tuple[str, dict]]:
    """Greedy affinity assignment; every edition still receives all six games."""
    remaining = list(chosen)
    ordered: list[tuple[str, dict]] = []
    for minigame in MINIGAMES:
        if not remaining:
            break
        best = max(remaining, key=lambda r: (
            _minigame_fit(minigame, r), _politeness_bonus(r["target_text"]),
            -len(r["target_text"])))
        remaining.remove(best)
        ordered.append((minigame, best))
    return ordered


def curate_editions(passed: list[dict], distractor_pool: list[str]) -> tuple[list[dict], list[dict]]:
    """Select five editions + one benchmark from real PASS rows, deterministically."""
    remaining = sorted(passed, key=lambda r: int(r["external_sentence_id"]) if str(r["external_sentence_id"]).isdigit() else 0)
    curated: list[dict] = []

    def pick(spec: dict) -> list[dict]:
        nonlocal remaining
        if not remaining:
            return []
        scored = []
        for row in remaining:
            score = sum(8 for kw in spec["keywords"] if kw in row["target_text"])
            score += _politeness_bonus(row["target_text"])
            score -= _informal_penalty(row["target_text"])
            score += 2 if len(row["target_text"]) <= 22 else 0
            scored.append((-score, int(row["external_sentence_id"]) if str(row["external_sentence_id"]).isdigit() else 0, row))
        scored.sort(key=lambda t: (t[0], t[1]))
        chosen = [t[2] for t in scored[:BLOCKS_PER_EDITION]]
        chosen_ids = {id(r) for r in chosen}
        remaining = [r for r in remaining if id(r) not in chosen_ids]
        return chosen

    def materialise(spec: dict, chosen: list[dict], benchmark: bool) -> list[dict]:
        if not chosen:
            return []
        title_row = min(chosen, key=lambda r: (len(r["target_text"]), r["external_sentence_id"]))
        out = []
        for order, (minigame, row) in enumerate(_assign_minigames(chosen), start=1):
            grammar_id = row["target_grammar_id"] or assign_grammar_id(row["target_text"])
            row.update({
                "edition_key": spec["key"],
                "edition_number": spec["edition_number"],
                "section_type": spec["section_type"],
                "title_target": title_row["target_text"],
                "title_gloss": spec["title_gloss"],
                "is_benchmark_test": 1 if benchmark else 0,
                "block_order": order,
                "minigame_type": minigame,
                "target_grammar_id": grammar_id,
                "interactive_payload_json": build_payload(minigame, row, grammar_id, distractor_pool),
            })
            out.append(row)
        return out

    for spec in EDITIONS:
        curated.extend(materialise(spec, pick(spec), benchmark=False))

    # Placement benchmark: diverse grammar focus, one block per frozen minigame.
    benchmark_spec = {
        "key": "n5_placement_benchmark",
        "edition_number": 6,
        "section_type": "benchmark",
        "title_gloss": "N5 Placement Benchmark",
        "keywords": (),
    }
    bench_pool = sorted(
        remaining,
        key=lambda r: (-_politeness_bonus(r["target_text"]),
                       r["target_grammar_id"] or "",
                       int(r["external_sentence_id"]) if str(r["external_sentence_id"]).isdigit() else 0),
    )
    seen_grammar: set[str] = set()
    bench: list[dict] = []
    for row in bench_pool:
        gid = row["target_grammar_id"]
        if gid in seen_grammar:
            continue
        seen_grammar.add(gid)
        bench.append(row)
        if len(bench) == BLOCKS_PER_EDITION:
            break
    if len(bench) < BLOCKS_PER_EDITION:
        bench_ids = {id(r) for r in bench}
        for row in bench_pool:
            if id(row) not in bench_ids:
                bench.append(row)
                bench_ids.add(id(row))
            if len(bench) == BLOCKS_PER_EDITION:
                break
    chosen_ids = {id(r) for r in bench}
    remaining = [r for r in remaining if id(r) not in chosen_ids]
    curated.extend(materialise(benchmark_spec, bench, benchmark=True))
    return curated, remaining


def build_lexical(items, grade_by_char, cap):
    rows = []
    for it in items:
        hw = it.get("headword_script") or ""
        kanji = [c for c in hw if is_kanji(c)]
        ok = all(grade_by_char.get(c) is not None
                 and grade_by_char[c] not in (8, 9, 10)
                 and grade_by_char[c] <= cap for c in kanji) if kanji else True
        if kanji and not ok:
            jlpt = "ungraded"
        else:
            jlpt = "N5"
        rows.append({**it, "jlpt_tag": jlpt, "source_id": "jmdict",
                     "gate_status": "PASS" if (jlpt == "N5" and it["gloss_en"] != "(gloss pending)") else "FLAG"})
        if cap and len(rows) >= cap:
            break
    return rows


def build_characters(strokes, kanji_meta, grade_by_char):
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
        g = meta.get("grade")
        if g in (8, 9, 10):
            level = "N2+" if g == 8 else "excluded"
        else:
            level = "unlisted" if g is None else ("N5" if g <= 2 else "N4" if g <= 4 else "N3" if g <= 6 else "N2+")
        rows.append({
            "character_literal": ch, "script_type": "kanji",
            "grade": g, "classical_radical": meta.get("classical_radical"),
            "skip_code": meta.get("skip_code"),
            "accepted_stroke_count": meta.get("stroke_count") or s["stroke_count"],
            "target_level": level,
            "stroke_paths_json": {"canvas": s["canvas"], "paths": s["paths"]},
            "source_id": "kanjidic2+kanjivg",
        })
    return rows


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--smoke", action="store_true")
    mode.add_argument("--full", action="store_true")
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

    grades = "1,2" if args.smoke else ""
    run_parser("parsers/parse_kanjidic2.py", *([f"--grades={grades}"] if grades else []),
               force=force, out_name="kanji_meta.jsonl")
    run_parser("parsers/parse_jmdict.py", "--limit", "2000" if args.smoke else "0",
               force=force, out_name="lexical_items.jsonl")
    run_parser("parsers/parse_tatoeba.py", "--max-sentences", "20000" if args.smoke else "0",
               force=force, out_name="sentence_pairs.jsonl")
    run_parser("parsers/parse_kanjivg.py", "--kana", "--from-kanji-meta", "--from-sentences",
               force=force, out_name="stroke_paths.jsonl")
    marker.write_text(mode_name + "\n", encoding="utf-8")

    attribution = load_ledger_attribution()
    valid_sources = {a["source_id"] for a in attribution}
    kanji_meta = list(read_jsonl(OUT_DIR / "kanji_meta.jsonl"))
    grade_by_char = {r["character"]: r.get("grade") for r in kanji_meta}
    strokes = list(read_jsonl(OUT_DIR / "stroke_paths.jsonl"))
    pairs = list(read_jsonl(OUT_DIR / "sentence_pairs.jsonl"))
    lexical = list(read_jsonl(OUT_DIR / "lexical_items.jsonl"))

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
    cap_lex = 300 if args.smoke else 0
    pool_glosses = [p["translation_gloss"] for p in pairs]
    passed, flagged = build_blocks(pairs, readings, kun_prefixes, grade_by_char, valid_sources)
    curated, leftover = curate_editions(passed, pool_glosses)
    blocks = curated + flagged
    lex_rows = build_lexical(lexical, grade_by_char, cap_lex)
    char_rows = build_characters(strokes, kanji_meta, grade_by_char)

    def dump(name, rows):
        with (OUT_DIR / name).open("w", encoding="utf-8", newline="\n") as f:
            for r in rows:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")

    dump("candidate_blocks.jsonl", blocks)
    # Full N5 candidate pool (all machine-PASS rows before editorial curation),
    # kept for tutor sampling and future edition expansion. Not ingested into
    # the release DB directly; only curated editions carry payloads.
    dump("candidate_blocks_pool.jsonl", passed)
    dump("candidate_lexical_items.jsonl", lex_rows)
    dump("candidate_script_characters.jsonl", char_rows)
    dump("attribution.jsonl", attribution)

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
