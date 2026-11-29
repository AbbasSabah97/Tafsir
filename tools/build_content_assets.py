#!/usr/bin/env python3
"""Fetch and validate the exact Quran/Tabari content used by the offline Android app.

Outputs compact JSON assets. Sacred text is copied verbatim; no normalization or
rewriting is performed on the Quran text.
"""
from __future__ import annotations
import gzip, hashlib, json, os, re, sys, urllib.parse, urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "content"
ASSETS.mkdir(parents=True, exist_ok=True)

TANZIL_URL = "https://tanzil.net/pub/download/index.php"
TABARI_URL = "https://api.quranpedia.net/dumps/tafsir-book-4.json.gz"
TANZIL_NOTICE = """Tanzil Quran Text (Uthmani, Version 1.1)
Copyright (C) 2007-2021 Tanzil Project
License: Creative Commons Attribution 3.0
Permission is granted to copy and distribute verbatim copies of this text, but changing the text is not allowed.
Source: https://tanzil.net
"""

SURAH_NAMES = [
"الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس",
"هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج",
"المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب",
"سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف",
"محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة",
"الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة",
"المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
"التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد",
"الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة",
"التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص",
"الفلق","الناس"
]
AYAH_COUNTS = [7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6]

# Conventional surah-level revelation classification used by the app.
# Several surahs have scholarly disagreements; this is a commonly used classification.
MEDINAN_SURAHS = {
    2, 3, 4, 5, 8, 9, 13, 22, 24, 33, 47, 48, 49, 55,
    57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 76, 98, 99, 110
}

def fetch(url: str, data: bytes | None = None) -> bytes:
    req = urllib.request.Request(url, data=data, headers={"User-Agent":"Tafsir-Android-Offline-Builder/1.0"})
    with urllib.request.urlopen(req, timeout=180) as response:
        return response.read()

def parse_tanzil(raw: bytes):
    text = raw.decode("utf-8-sig")
    rows = {}
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|", 2)
        if len(parts) != 3 or not parts[0].isdigit() or not parts[1].isdigit():
            continue
        s, a = int(parts[0]), int(parts[1])
        if not (1 <= s <= 114 and 1 <= a <= AYAH_COUNTS[s-1]):
            raise ValueError(f"Invalid Quran reference {s}:{a}")
        if (s, a) in rows:
            raise ValueError(f"Duplicate Quran reference {s}:{a}")
        rows[(s, a)] = parts[2]
    expected = sum(AYAH_COUNTS)
    if len(rows) != expected:
        raise ValueError(f"Tanzil coverage mismatch: expected {expected}, got {len(rows)}")
    for s, count in enumerate(AYAH_COUNTS, 1):
        if [a for ss, a in rows if ss == s] != list(range(1, count+1)):
            raise ValueError(f"Non-contiguous ayah sequence in surah {s}")
    return [{"surah":s,"ayah":a,"text":rows[(s,a)]}
            for s,c in enumerate(AYAH_COUNTS,1) for a in range(1,c+1)]

def expand_ayah_range(value: str):
    # Quranpedia uses references such as 1:1-1:7, optionally comma-separated.
    result = set()
    for token in re.split(r"[,،;]", value or ""):
        token = token.strip()
        m = re.fullmatch(r"(\d{1,3}):(\d{1,3})(?:-(?:(\d{1,3}):)?(\d{1,3}))?", token)
        if not m:
            continue
        s, a = int(m.group(1)), int(m.group(2))
        end_s = int(m.group(3)) if m.group(3) else s
        end_a = int(m.group(4)) if m.group(4) else a
        if s == end_s and 1 <= s <= 114 and 1 <= a <= end_a <= AYAH_COUNTS[s-1]:
            result.update((s, n) for n in range(a, end_a+1))
    return result

def expand_local_ayah_range(value: str, surah: int):
    """Parse Quranpedia's content.ayahs values, which are local to the
    containing surah (for example '1', '1-7', or comma-separated ranges)."""
    result = set()
    for token in re.split(r"[,،;]", value or ""):
        token = token.strip()
        if not token:
            continue
        # Some dump revisions may use fully-qualified references.
        full = expand_ayah_range(token)
        if full:
            result.update((s, a) for s, a in full if s == surah)
            continue
        m = re.fullmatch(r"(\d{1,3})(?:\s*-\s*(\d{1,3}))?", token)
        if not m:
            continue
        start = int(m.group(1))
        end = int(m.group(2)) if m.group(2) else start
        if 1 <= surah <= 114 and 1 <= start <= end <= AYAH_COUNTS[surah - 1]:
            result.update((surah, a) for a in range(start, end + 1))
    return result


def _add_content_item(item, out, surah=None):
    """Add one Quranpedia content fragment using its documented ayah range."""
    if not isinstance(item, dict):
        return
    text = item.get("text")
    refs = item.get("ayahs")
    if not isinstance(text, str) or not text.strip() or not isinstance(refs, str):
        return
    references = expand_ayah_range(refs) if ":" in refs else (
        expand_local_ayah_range(refs, surah) if surah is not None else set()
    )
    for ref in references:
        parts = out.setdefault(ref, [])
        if text.strip() not in parts:
            parts.append(text.strip())


def collect_tafsir(node, out):
    """Read Quranpedia's documented /v1/ayah/{s}/{a}/book/{id} dump schema.

    The official per-book dump is an object with book metadata and a top-level
    content[] array. Each content item contains text and an ayahs range such
    as '1:1-1:7'. Retain support for the older nested ayahs[] representation.
    """
    if isinstance(node, dict):
        book = node.get("book")
        if isinstance(book, dict) and book.get("id") not in (None, 4):
            raise ValueError(f"Unexpected Quranpedia book id: {book.get('id')}; expected Tabari book 4")
        content = node.get("content")
        if isinstance(content, list):
            for item in content:
                _add_content_item(item, out)
            return
        rows = node.get("ayahs")
        if isinstance(rows, list):
            for row in rows:
                if not isinstance(row, dict):
                    continue
                surah = row.get("surah")
                ayah = row.get("ayah")
                if not isinstance(surah, int) or not 1 <= surah <= 114:
                    continue
                content_items = row.get("content")
                if not isinstance(content_items, list):
                    continue
                # The official dump is ayah-indexed: each row already identifies
                # the exact surah and ayah. Its nested content[].ayahs value is
                # a relative/local annotation and must not be treated as the
                # row's global lookup key.
                if isinstance(ayah, int) and 1 <= ayah <= AYAH_COUNTS[surah - 1]:
                    # The dump is ayah-indexed. Validate every content fragment's
                    # own ayahs annotation against its containing row before
                    # associating it with that exact ayah. This prevents silently
                    # attaching a fragment to the wrong row if the dump is malformed.
                    row_ref = (surah, ayah)
                    for item in content_items:
                        if not isinstance(item, dict):
                            raise ValueError(f"Malformed Tabari content item at {surah}:{ayah}")
                        text = item.get("text")
                        refs = item.get("ayahs")
                        if not isinstance(text, str) or not text.strip():
                            raise ValueError(f"Empty Tabari content fragment at {surah}:{ayah}")
                        if not isinstance(refs, str) or not refs.strip():
                            raise ValueError(f"Missing ayah annotation in Tabari fragment at {surah}:{ayah}")
                        annotated = expand_ayah_range(refs) if ":" in refs else expand_local_ayah_range(refs, surah)
                        if row_ref not in annotated:
                            raise ValueError(
                                f"Tabari row/content reference mismatch: row {surah}:{ayah}, "
                                f"fragment ayahs={refs!r}"
                            )
                        parts = out.setdefault(row_ref, [])
                        if text.strip() not in parts:
                            parts.append(text.strip())
                else:
                    for item in content_items:
                        _add_content_item(item, out, surah)
            return
        raise ValueError("Quranpedia dump has neither documented content[] nor legacy ayahs[]")
    if isinstance(node, list):
        for item in node:
            _add_content_item(item, out)
        return
    raise ValueError(f"Unsupported Quranpedia dump root: {type(node).__name__}")

def main():
    form = urllib.parse.urlencode({
        "quranType":"uthmani", "outType":"txt-2", "marks":"true",
        "sajdah":"true", "tatweel":"true", "agree":"true"
    }).encode()
    print("Downloading Tanzil Uthmani 1.1…", flush=True)
    quran_raw = fetch(TANZIL_URL, form)
    quran = parse_tanzil(quran_raw)
    (ASSETS / "quran.json").write_text(
        json.dumps({"source":"Tanzil Project","version":"Uthmani 1.1","notice":TANZIL_NOTICE,
                    "surahs":[{"number":i+1,"nameArabic":SURAH_NAMES[i],"ayahCount":AYAH_COUNTS[i],
                               "revelationType":("medinan" if i + 1 in MEDINAN_SURAHS else "meccan")} for i in range(114)],
                    "ayahs":quran}, ensure_ascii=False, separators=(",",":")), encoding="utf-8")
    print(f"Quran validated: 114 surahs, {len(quran)} ayahs", flush=True)

    print("Downloading official Quranpedia Tabari dump (book 4)…", flush=True)
    compressed = fetch(TABARI_URL)
    raw = gzip.decompress(compressed)
    payload = json.loads(raw.decode("utf-8"))
    tafsir = {}
    if isinstance(payload, dict):
        print(f"Quranpedia dump root keys: {list(payload.keys())[:20]}", flush=True)
        print(f"Quranpedia top-level content type/count: {type(payload.get('content')).__name__}/{len(payload.get('content', [])) if isinstance(payload.get('content'), list) else 'n/a'}", flush=True)
        print(f"Quranpedia ayahs type/count: {type(payload.get('ayahs')).__name__}/{len(payload.get('ayahs', [])) if isinstance(payload.get('ayahs'), list) else 'n/a'}", flush=True)
        if isinstance(payload.get("ayahs"), list):
            print("Quranpedia first ayah-row samples: " + json.dumps(payload["ayahs"][:3], ensure_ascii=False)[:5000], flush=True)
        if isinstance(payload.get("content"), list):
            print("Quranpedia first content samples: " + json.dumps(payload["content"][:3], ensure_ascii=False)[:3500], flush=True)
    elif isinstance(payload, list):
        print(f"Quranpedia dump root list count: {len(payload)}", flush=True)
        print("Quranpedia first samples: " + json.dumps(payload[:3], ensure_ascii=False)[:3500], flush=True)
    collect_tafsir(payload, tafsir)
    if not tafsir:
        print("Unrecognized Quranpedia JSON root:", type(payload).__name__, flush=True)
        if isinstance(payload, dict):
            print("Root keys:", list(payload.keys())[:40], flush=True)
            print("Root sample:", json.dumps(payload, ensure_ascii=False)[:5000], flush=True)
        elif isinstance(payload, list) and payload:
            print("First record:", json.dumps(payload[0], ensure_ascii=False)[:5000], flush=True)
        raise ValueError("Could not recognize Quranpedia book-4 content schema; refusing to package unparsed tafsir.")
    entries = [{"surah":s,"ayah":a,"text":"\n\n".join(parts)}
               for (s,a),parts in sorted(tafsir.items())]
    expected_ayahs = sum(AYAH_COUNTS)
    expected_refs = {(s, a) for s, count in enumerate(AYAH_COUNTS, 1) for a in range(1, count + 1)}
    actual_refs = {(entry["surah"], entry["ayah"]) for entry in entries}
    if len(entries) != len(actual_refs):
        raise ValueError(f"Duplicate Tabari ayah mappings: {len(entries)} rows, {len(actual_refs)} unique references.")
    missing_refs = expected_refs - actual_refs
    unexpected_refs = actual_refs - expected_refs
    empty_entries = [(entry["surah"], entry["ayah"]) for entry in entries if not entry["text"].strip()]
    if missing_refs or unexpected_refs or empty_entries:
        raise ValueError(
            "Tabari exact ayah coverage validation failed: "
            f"missing={len(missing_refs)}, unexpected={len(unexpected_refs)}, empty={len(empty_entries)}. "
            f"Examples: missing={sorted(missing_refs)[:10]}, unexpected={sorted(unexpected_refs)[:10]}, "
            f"empty={empty_entries[:10]}"
        )
    print(f"Tabari exact ayah coverage: {len(actual_refs)}/{expected_ayahs}; no gaps, duplicates, or empty passages.", flush=True)
    meta = {
        "source":"Quranpedia / OsoulCenter",
        "bookId":4,
        "title":"جامع البيان في تأويل آي القرآن",
        "author":"محمد بن جرير الطبري",
        "version":"2026-11-24",
        "downloadUrl":TABARI_URL,
        "sha256Gzip":hashlib.sha256(compressed).hexdigest(),
        "rawBytes":len(raw),
        "ayahCoverage":len(entries)
    }
    (ASSETS / "tabari.json").write_text(
        json.dumps({"metadata":meta,"entries":entries},ensure_ascii=False,separators=(",",":")),
        encoding="utf-8")
    print(f"Tabari coverage validated: {len(entries)} ayah references; raw={len(raw)} bytes", flush=True)
    print("Content asset preparation completed.", flush=True)

if __name__ == "__main__":
    main()
