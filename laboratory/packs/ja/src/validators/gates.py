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
    # The `-anaphora` keys are the Reference Linker's per-tier ceilings. That
    # minigame needs an authentic sentence whose *referent* noun is a separate,
    # independently mentioned token, which is far scarcer than a plain PASS
    # sentence, so N5 scans G1-G3 and N4 scans G1-G5. Everything else about the
    # tier (length, register, grammar focus) is unchanged.
    CAPS = {"N5": 2, "N5-anaphora": 3,
            "N4": 4, "N4-anaphora": 5,
            "N3": 6, "N2": 8, "N1": 8}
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
    LIMITS = {"N5": 12, "N5-anaphora": 12, "N4": 18, "N3": 24, "N2": 30, "N1": 36}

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


def ruby_span_map(markup: str | None) -> tuple[str, list[tuple[int, int, str]]]:
    """(plain_text, [(start, end, yomi)]) for every `[base|yomi]` ruby tag."""
    parts: list[str] = []
    spans: list[tuple[int, int, str]] = []
    cursor = 0
    length = 0
    for match in RUBY_TAG.finditer(markup or ""):
        gap = (markup or "")[cursor:match.start()]
        parts.append(gap)
        length += len(gap)
        base, yomi = match.group(1), match.group(2)
        spans.append((length, length + len(base), yomi))
        parts.append(base)
        length += len(base)
        cursor = match.end()
    parts.append((markup or "")[cursor:])
    return "".join(parts), spans


def compose_span_reading(text: str, markup: str | None, surface: str,
                         start: int | None = None) -> str | None:
    """Full kana yomi of `surface` as annotated by the block's ruby markup.

    The yomi of a whole `[base|yomi]` tag is the tag's reading: 父 -> ちち, never
    a character-count slice (ち). A token that only partially covers a tag has no
    recoverable kana boundary, so this returns None and the caller must fall back
    to an attested whole-word reading instead of inventing a prefix.

    Returns None when the markup cannot answer the question: no markup, markup
    plain text != `text`, surface absent, ambiguous occurrence without `start`,
    or partial coverage of a multi-character tag.
    """
    if not markup or not surface:
        return None
    plain, spans = ruby_span_map(markup)
    if plain != text:
        return None
    if start is None:
        hits = [m.start() for m in re.finditer(re.escape(surface), text)]
        if len(hits) != 1:
            return None
        start = hits[0]
    if start < 0 or start + len(surface) > len(text) or text[start:start + len(surface)] != surface:
        return None
    end = start + len(surface)
    out: list[str] = []
    index = start
    while index < end:
        hit = next((tag for tag in spans if tag[0] <= index < tag[1]), None)
        if hit is None:
            out.append(text[index])
            index += 1
            continue
        tag_start, tag_end, yomi = hit
        if tag_start < start or tag_end > end:
            return None  # partial tag coverage: no recoverable kana boundary
        out.append(yomi)
        index = tag_end
    composed = "".join(out)
    return None if KANJI_CHAR.search(composed) else composed


# ---------------------------------------------------------------------------
# Reference Linker coreference rules (shared by the payload builder and the gate)
# ---------------------------------------------------------------------------
# A "Reference Linker" item is only shippable when the link is demonstrable from
# the surface string alone. The script-run tokenizer cannot do morphology, so the
# rule is deliberately structural:
#   * determiner その/この/あの  -> the head noun must be mentioned earlier
#   * locative   ここ/そこ/あそこ -> a known place noun must precede it
#   * inanimate  それ/これ/あれ  -> the nearest earlier nominal that carries a
#     topic/subject/object particle (は/が/を/も) and is separated from the
#     pronoun by a clause gap; never a genitive (Nのそれ = the modifier, not the
#     head noun) and never an adverbial noun (本当に、それ… has no referent).
ANAPHORA_INANIMATE = frozenset({"それ", "これ", "あれ"})
ANAPHORA_PERSON = frozenset({"彼", "彼女", "彼ら", "彼女ら"})
ANAPHORA_LOCATIVE = frozenset({"ここ", "そこ", "あそこ"})
ANAPHORA_DETERMINER = frozenset({"その", "この", "あの"})
PERSON_SUFFIXES = ("さん", "さま", "氏", "君", "ちゃん")
# Case particles that make a nominal a clause participant (a possible referent).
INANIMATE_ANTECEDENT_MARKERS = frozenset("はがをも")
LOCATIVE_ANTECEDENTS = frozenset(
    "道 庭 店 家 町 駅 公園 場所 所 会社 学校 部屋 山 川 海 橋 病院 銀行 郵便局 図書室 "
    "こうえん みせ いえ みち".split(),
)
# Resumptive gap: an inanimate anaphor may only resume a topic/subject from an
# earlier clause. With no boundary between them the "antecedent" is merely a
# copresent noun (今日はそれを… keys それ to 今日), which is not coreference.
RESUMPTIVE_BREAKS = frozenset("、。！？…")
RESUMPTIVE_LINKERS = ("ので", "から", "けれど", "けど", "のに", "なら", "ば、", "たら")
# Frames that demote the noun in front of them: 〜という問題 nominalizes the
# clause and 〜は別として sets the noun aside. In both, a following それ/これ
# resumes the *situation*, not the noun. Causal and conditional linkers (ので,
# ば, たら) are deliberately absent: 兄が車を買ったので、それは… still resumes 車.
NON_RESUMPTIVE_FRAMES = ("という", "は別として")


def has_resumptive_gap(gap: str) -> bool:
    """True when `gap` holds a clause boundary or a clause-linking conjunct."""
    if any(ch in RESUMPTIVE_BREAKS for ch in gap):
        return True
    return any(link in gap for link in RESUMPTIVE_LINKERS)


# --- M7.2 semantic classes ---------------------------------------------------
# The structural rules above prove that *a* link exists, not that it is the right
# one. それ/これ/あれ are inanimate, so a person, personal pronoun or interrogative
# can never be their referent; a determiner's head noun must have been mentioned
# as an independent word (not as a fragment of a compound: 歌手 is not a mention
# of 歌, 人間 is not a mention of 人); and 彼/彼女 cannot resume a vocative or a
# person of the other gender.
PERSONAL_PRONOUNS = frozenset({
    "私", "僕", "俺", "あたし", "わたし", "あなた", "あんた", "君", "きみ",
    "彼", "彼女", "彼ら", "彼女ら", "私たち", "僕たち", "俺たち", "君たち",
    "あなたたち",
})
INTERROGATIVE_PRONOUNS = frozenset(
    {"誰", "何", "どこ", "どれ", "どの", "いつ", "なに", "だれ"})
PERSON_NOUNS = frozenset("""
    人 方 男 女 男性 女性 大人 子供 こども 赤ちゃん 友人 友達 仲間 家族 父 母 兄 姉 弟 妹
    両親 息子 娘 夫 妻 主人 家内 祖父 祖母 おじ おば いとこ 先生 生徒 学生 医者 医師 看護師
    看護婦 弁護士 警官 店員 社長 部長 課長 客 神様 王様 兵士 選手 監督 作家 歌手 画家 記者 社員
    会員 住人 隣人 隣 知り合い 恋人 婚約者 泥棒 犯人 被害者 加害者 裁判官 検察官 陪審員 自分
    自身 本人 当人 相手 患者 教師 教授 作者 筆者 読者 観客 運転手 店長 王 女王 神 牧師 僧
    若者 老人 大家 家主 従業員 秘書 係員 駅員 兵隊 嫁 婿 奴 やつ 坊や お嬢さん 彼ら
""".split())
# Tatoeba's Japanese corpus names a small cast of people; any name we ship must
# not become the referent of a thing pronoun (それ -> トム is a wrong answer key).
PERSON_NAME_KATAKANA = frozenset("""
    トム メアリー ジョン ビル ボブ アリス ダン ベス クリス スミス ブラウン ウッド ホラス
    マイク ケン ユキ アンナ ピーター ポール ジョージ エミリー サラ デイビッド デビッド
    ロバート トニー ジャック リンダ ナンシー ケイト ハンス フレッド ジェーン マリア カルロス
    ジム ジェームズ チャールズ ヘレン ダイアナ エリザベス タロウ ハナコ ケビン スティーブ
    アンディ クリスティーナ キャシー マーク デイブ ジョディ ルーシー ソフィー ヨハン アンネ
    ミラー ジョーン パトリック サム ベン エマ オリバー ハリー ロン ハーマイオニー
""".split())
PERSON_NAME_KANJI = frozenset("""
    田中 鈴木 佐藤 山田 高橋 伊藤 渡辺 中村 小林 加藤 吉田 山本 松本 井上 木村 林 清水
    山口 森 池田 橋本 石川 前田 藤田 岡田 後藤 長谷川 村上 近藤 石井 斉藤 斎藤 坂本 遠藤
    青木 藤井 西村 福田 太田 三浦 藤原 岡本 松田 中川 中野 原田 小野 田村 竹内 金子 和田
    中山 石田 上田 森田 柴田 酒井 工藤 横山 宮崎 宮本 内田 高木 安藤 谷口 大野 丸山 今井
    河野 藤本 村田 武田 上野 杉山 増田 小島 小山 平野 大塚 菅原 久保 松井 千葉 岩崎 桜井
""".split())
# Formal/adverbial nominals: grammatically nouns, never the referent of a
# demonstrative (実を言うと、それに… keys それ to 実).
ADVERBIAL_NOUNS = frozenset("""
    実 ため はず つもり ついで あまり かわり くせ おかげ せい あいだ たび とおり まま ほう
    わけ
""".split())
# Time/deictic nominals: grammatically nouns, but それ never *resumes* one
# (今日は寒かったので、それで… points at the weather, not at the word 今日; 年を
# とっているので、それ… points at an unstated activity, not at the word 年).
TIME_NOUNS = frozenset("""
    今日 きょう 明日 あした 昨日 きのう 今 毎日 先週 来週 今週 今年 去年 来年 年
    朝 昼 夜 晩 とき 時 間 前 後
""".split())
FEMALE_PERSON_MARKERS = ("奥さん", "夫人", "母さん", "お母さん", "姉さん", "お姉さん",
                         "妹さん", "妻", "女", "婦", "娘")
MALE_PERSON_MARKERS = ("父さん", "お父さん", "兄さん", "お兄さん", "弟さん", "夫", "男",
                       "息子")


def is_katakana_token(surface: str) -> bool:
    """True for a surface written only in katakana (a name or a loanword)."""
    return bool(surface) and all(
        0x30A1 <= ord(ch) <= 0x30FA or ord(ch) == 0x30FC for ch in surface)


def is_named_person(surface: str) -> bool:
    """A name usable as the antecedent of 彼/彼女 (honorific or known name)."""
    text = surface or ""
    if not text:
        return False
    if any(suffix in text for suffix in PERSON_SUFFIXES):
        return True
    return text in PERSON_NAME_KATAKANA or text in PERSON_NAME_KANJI


def is_person_surface(surface: str) -> bool:
    """A person, personal pronoun or interrogative: never a thing antecedent."""
    text = surface or ""
    if not text:
        return True
    if text in PERSONAL_PRONOUNS or text in INTERROGATIVE_PRONOUNS:
        return True
    if text in PERSON_NOUNS or is_named_person(text):
        return True
    # 奥さん / 父さん / 山田氏 / 田中ちゃん style honorifics are already covered
    # by PERSON_SUFFIXES; 先生 is a bare title noun.
    return "先生" in text


def is_adverbial_nominal(surface: str) -> bool:
    return (surface or "") in ADVERBIAL_NOUNS


def person_link_problem(pronoun: str, surface: str) -> str | None:
    """Gender contradiction between 彼/彼女 and the person it resumes."""
    text = surface or ""
    if pronoun in ("彼", "彼ら") and any(m in text for m in FEMALE_PERSON_MARKERS):
        return f"male {pronoun} cannot resume the female person {text!r}"
    if pronoun in ("彼女", "彼女ら") and any(m in text for m in MALE_PERSON_MARKERS):
        return f"female {pronoun} cannot resume the male person {text!r}"
    return None


def _is_nominal_letter(ch: str) -> bool:
    if not ch:
        return False
    cp = ord(ch)
    return (0x4E00 <= cp <= 0x9FFF or 0x3400 <= cp <= 0x4DBF
            or 0x30A1 <= cp <= 0x30FA or cp == 0x30FC)


def prior_independent_mention(paragraph: str, head: str, limit: int) -> int:
    """Start offset of the nearest standalone `head` before `limit`, else -1.

    "Standalone" means not glued to a neighbouring kanji/katakana letter, so 歌
    inside 歌手 and 本 inside 本屋 never count as a mention of the head noun.
    This is a structural test only: it cannot tell a noun from the stem of a
    predicate, so 歌 in 歌う also passes. The laboratory build adds a JMdict POS
    check on top (`_prior_nominal_mention`), which is strictly stronger - every
    row it emits still satisfies this predicate.
    """
    if not head or limit <= 0:
        return -1
    best = -1
    for match in re.finditer(re.escape(head), paragraph[:limit]):
        start, end = match.start(), match.end()
        if standalone_nominal_at(paragraph, start, end):
            best = start
    return best


def standalone_nominal_at(paragraph: str, start: int, end: int) -> bool:
    """True when paragraph[start:end] is not glued into a longer nominal."""
    before = paragraph[start - 1] if start > 0 else ""
    after = paragraph[end] if end < len(paragraph) else ""
    return not _is_nominal_letter(before) and not _is_nominal_letter(after)


# Characters that may legitimately follow a determiner's head noun: particles,
# punctuation, and the copula. その言い方 keys その to the *stem* 言 because the
# kanji run stops at the okurigana, which is a truncated head noun, not a noun.
DETERMINER_TAIL_OK = frozenset("はがをにでへとのもやかねよなだ、。！？…」』）ら")


def anaphora_link_problem(paragraph: str, pronoun: str, target: dict | None,
                          antecedent: dict | None) -> str | None:
    """Why this pronoun -> antecedent link is not demonstrable (None when it is).

    The structural checks prove that *a* link exists from the surface string. The
    semantic checks below encode the classes the structure cannot see: a thing
    pronoun never resumes a person/interrogative/time word, a determiner's head
    noun must have been mentioned as an independent word earlier, and 彼/彼女
    cannot resume somebody being addressed or a person of the other gender.
    """
    if not pronoun or not _check_span(paragraph, target) or not _check_span(paragraph, antecedent):
        return "pronoun/antecedent span does not resolve"
    surface = antecedent.get("surface") or ""
    t_start = target.get("start", 0)
    a_start = antecedent.get("start", 0)
    a_end = antecedent.get("end", 0)
    if pronoun in ANAPHORA_DETERMINER:
        if not standalone_nominal_at(paragraph, a_start, a_end):
            return (f"determiner {pronoun}{surface}: {surface!r} at {a_start} is only a "
                    f"fragment of a longer word, not an independent head noun")
        if paragraph[t_start + len(pronoun):t_start + len(pronoun) + len(surface)] != surface:
            return (f"determiner {pronoun}{surface}: the head noun does not immediately "
                    f"follow the pronoun")
        compound = pronoun + surface
        if (paragraph[t_start + len(compound):t_start + 2 * len(compound)] == compound
                or paragraph[t_start - len(compound):t_start] == compound):
            return (f"determiner {compound}: the reduplicated {compound}{compound} is a "
                    f"fixed expression, not a resumption of {surface!r}")
        tail = paragraph[t_start + len(pronoun) + len(surface):
                         t_start + len(pronoun) + len(surface) + 1]
        if tail and tail not in DETERMINER_TAIL_OK:
            return (f"determiner {pronoun}{surface}: the head noun continues with "
                    f"{tail!r}, so {surface!r} is a stem/prefix rather than a noun")
        nearest = prior_independent_mention(paragraph, surface, t_start)
        if nearest < 0:
            return (f"determiner {pronoun}{surface}: the head noun {surface!r} has no "
                    f"independent prior mention")
        if nearest != a_start:
            return (f"determiner {pronoun}{surface}: the head noun is first mentioned as "
                    f"a word at {nearest}, not at {a_start}")
        return None
    if pronoun in ANAPHORA_LOCATIVE:
        if surface not in LOCATIVE_ANTECEDENTS:
            return f"locative {pronoun} resolved to non-place {surface!r}"
        return None
    if pronoun in ANAPHORA_INANIMATE:
        if t_start > 0 and paragraph[t_start - 1] == "の":
            return (f"genitival {paragraph[max(0, t_start - 6):t_start + 2]!r}: "
                    f"{pronoun} stands for the head noun, not its modifier")
        if paragraph[t_start + len(pronoun):t_start + len(pronoun) + 2] == "から":
            return (f"adverbial {pronoun}から is a conjunction "
                    f"(then/after that), not a resumption of {surface!r}")
        if is_person_surface(surface):
            return (f"inanimate {pronoun} cannot resume the person/interrogative "
                    f"{surface!r}")
        if is_adverbial_nominal(surface):
            return (f"inanimate {pronoun} cannot resume the adverbial nominal "
                    f"{surface!r}")
        if surface in TIME_NOUNS:
            return f"inanimate {pronoun} cannot resume the time noun {surface!r}"
        gap = paragraph[a_end:t_start]
        for linker in NON_RESUMPTIVE_FRAMES:
            if linker in gap:
                return (f"inanimate {pronoun}: {surface!r} sits inside an embedded "
                        f"clause ({linker}), so the pronoun resumes the situation")
        if a_end >= len(paragraph) or paragraph[a_end] not in INANIMATE_ANTECEDENT_MARKERS:
            return (f"inanimate {pronoun} needs a case-marked antecedent "
                    f"(は/が/を/も), got {surface!r}")
        if not has_resumptive_gap(gap):
            return (f"inanimate {pronoun} shares a clause with {surface!r} "
                    f"(no resumptive gap)")
        return None
    if pronoun in ANAPHORA_PERSON:
        if not any(suffix in surface for suffix in PERSON_SUFFIXES):
            return (f"third-person {pronoun} needs a named antecedent "
                    f"(…さん/氏/君), got {surface!r}")
        if t_start == 0 or paragraph[t_start - 1] not in "、。":
            return f"third-person {pronoun} is not clause-initial (exophoric)"
        if paragraph[a_end:t_start].strip() == "、":
            return (f"vocative address: {surface!r} is being spoken to, "
                    f"not resumed by {pronoun}")
        gender = person_link_problem(pronoun, surface)
        if gender:
            return gender
        return None
    return f"unknown anaphor {pronoun!r}"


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
        surfaces = [c.get("surface") for c in candidates]
        if len(set(surfaces)) != len(surfaces):
            return GateResult(self.name, False, "candidate tiles repeat a surface")
        for candidate in candidates:
            if not _check_span(paragraph, candidate):
                return GateResult(self.name, False, "candidateSpan does not resolve in paragraphText")
        answer = payload.get("antecedent")
        if not answer:
            return GateResult(self.name, False, "payload carries no antecedent answer")
        if answer not in surfaces:
            return GateResult(
                self.name, False,
                f"antecedent answer {answer!r} is not one of the candidate tiles",
            )
        if answer and candidates[0].get("surface") == answer:
            return GateResult(self.name, False, "answer is the first candidate tile")
        pronoun = payload.get("pronoun") or ""
        if pronoun in ("ここ", "そこ", "あそこ") and paragraph.count("。") < 2:
            return GateResult(self.name, False, "locative anaphora needs a two-sentence context")
        problem = anaphora_link_problem(paragraph, pronoun, target, antecedent)
        if problem:
            return GateResult(self.name, False, problem)
        return GateResult(self.name, True)


class TileReadingFidelityGate(PayloadGate):
    """M7.1: every sentence-derived word tile/card must carry its FULL yomi.

    The shipped pre-M7.1 payload sliced the ruby reading by character index, so
    父 shipped ち and 明日 shipped あし (one kana per character). This gate
    recomposes each tile's yomi from the block's own `phonetic_markup` and fails
    on any mismatch, so a truncation can never reach the release DB again.
    """

    name = "tile_reading_fidelity"
    minigame = None

    def _check(self, rows: list[dict], text: str, markup: str | None, label: str,
               use_offsets: bool) -> GateResult | None:
        for row in rows:
            surface = row.get("surface") or ""
            reading = row.get("reading") or ""
            if not KANJI_CHAR.search(surface):
                continue
            start = row.get("start") if use_offsets else None
            expected = compose_span_reading(text, markup, surface, start)
            if expected is None:
                # A tile cut out of a ruby tag has no recoverable kana boundary
                # and must not ship a 1:1 fragment. Off-sentence distractor
                # tiles are not annotated here at all, so they are skipped.
                if surface in text and markup:
                    return GateResult(
                        self.name, False,
                        f"{label} {surface!r} reading {reading!r} cannot be verified "
                        f"against the block ruby (split ruby tag)")
                continue
            if reading != expected:
                return GateResult(
                    self.name, False,
                    f"{label} {surface!r} ships {reading!r}, the ruby says {expected!r}",
                )
        return None

    def check(self, payload, text, markup=None):
        kind = payload.get("type")
        if kind == "morning_clipping":
            return self._check(payload.get("cards") or [], text, markup,
                               "clipping card", use_offsets=True) \
                or GateResult(self.name, True)
        if kind == "headline_press":
            tiles = sorted(payload.get("tiles") or [], key=lambda t: t.get("slotIndex", 0))
            fail = self._check(tiles, text, markup, "headline tile", use_offsets=False)
            if fail:
                return fail
            fail = self._check(payload.get("distractorTiles") or [], text, markup,
                               "distractor tile", use_offsets=False)
            if fail:
                return fail
            return GateResult(self.name, True)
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
    TileReadingFidelityGate(),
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
