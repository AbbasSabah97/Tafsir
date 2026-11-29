#!/usr/bin/env python3
"""Validate normalized Quran/Tafsir JSONL before importing it into Room.

Quran JSONL fields: surah, ayah, text, source
Tafsir JSONL fields: surah, ayah, text, source, edition
This script intentionally rejects missing/duplicate Quran ayahs and duplicate
Tabari mappings. It does not attempt to guess ayah boundaries in raw prose.
"""
import argparse
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

AYAH_COUNTS = [
    7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,
    112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,
    89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,
    12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,
    30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6
]

def read_jsonl(path):
    rows = []
    for line_no, line in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip():
            continue
        try:
            rows.append(json.loads(line))
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path}:{line_no}: invalid JSON: {exc}") from exc
    return rows

def validate_quran(path):
    rows = read_jsonl(path)
    seen = Counter()
    errors = []
    for row in rows:
        key = (row.get("surah"), row.get("ayah"))
        seen[key] += 1
        if not isinstance(row.get("text"), str) or not row["text"].strip():
            errors.append(f"empty Quran text at {key}")
        if not row.get("source"):
            errors.append(f"missing source at {key}")
    expected = {(s, a) for s, count in enumerate(AYAH_COUNTS, 1) for a in range(1, count + 1)}
    actual = set(seen)
    errors += [f"missing ayah {key}" for key in sorted(expected - actual)]
    errors += [f"unexpected ayah {key}" for key in sorted(actual - expected)]
    errors += [f"duplicate ayah {key} ({n} rows)" for key, n in seen.items() if n > 1]
    return len(rows), errors

def validate_tafsir(path):
    rows = read_jsonl(path)
    seen = Counter()
    errors = []
    for row in rows:
        key = (row.get("surah"), row.get("ayah"))
        seen[key] += 1
        if not isinstance(row.get("text"), str) or not row["text"].strip():
            errors.append(f"empty Tabari passage at {key}")
        if row.get("source_id") != "tabari":
            errors.append(f"non-Tabari source at {key}: {row.get('source_id')!r}")
        if not row.get("edition") or not row.get("source"):
            errors.append(f"missing edition/source metadata at {key}")
        if not (isinstance(key[0], int) and 1 <= key[0] <= 114 and isinstance(key[1], int) and 1 <= key[1] <= AYAH_COUNTS[key[0]-1]):
            errors.append(f"invalid ayah mapping {key}")
    expected = {(s, a) for s, count in enumerate(AYAH_COUNTS, 1) for a in range(1, count + 1)}
    actual = set(seen)
    errors += [f"missing Tabari mapping {key}" for key in sorted(expected - actual)]
    errors += [f"unexpected Tabari mapping {key}" for key in sorted(actual - expected)]
    errors += [f"duplicate Tabari mapping {key} ({n} rows)" for key, n in seen.items() if n > 1]
    return len(rows), errors

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--quran", required=True)
    parser.add_argument("--tafsir", required=True)
    args = parser.parse_args()
    q_count, q_errors = validate_quran(args.quran)
    t_count, t_errors = validate_tafsir(args.tafsir)
    print(f"Quran rows: {q_count}; expected ayahs: {sum(AYAH_COUNTS)}")
    print(f"Tabari mapped passages: {t_count}")
    errors = q_errors + t_errors
    if errors:
        print(f"VALIDATION FAILED: {len(errors)} issue(s)", file=sys.stderr)
        for error in errors[:200]:
            print(f"- {error}", file=sys.stderr)
        return 1
    print("CONTENT VALIDATION PASSED")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
