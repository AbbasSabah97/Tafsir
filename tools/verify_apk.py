#!/usr/bin/env python3
"""Verify that the built APK actually contains the complete offline Quran payload."""
import json
import sys
import zipfile
from pathlib import Path

APK = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("app/build/outputs/apk/debug/app-debug.apk")
EXPECTED_AYAHS = 6236

def fail(message):
    raise SystemExit(f"APK VALIDATION FAILED: {message}")

if not APK.is_file():
    fail(f"APK not found: {APK}")

try:
    with zipfile.ZipFile(APK) as archive:
        names = set(archive.namelist())
        required = {
            "AndroidManifest.xml",
            "classes.dex",
            "assets/content/quran.json",
            "assets/content/tabari.json",
        }
        missing = required - names
        if missing:
            fail("missing APK entries: " + ", ".join(sorted(missing)))

        quran = json.loads(archive.read("assets/content/quran.json"))
        tabari = json.loads(archive.read("assets/content/tabari.json"))
except (zipfile.BadZipFile, json.JSONDecodeError, KeyError) as exc:
    fail(f"cannot inspect APK payload: {exc}")

if len(quran.get("surahs", [])) != 114:
    fail("Quran payload does not contain 114 surahs")
ayahs = quran.get("ayahs", [])
if len(ayahs) != EXPECTED_AYAHS:
    fail(f"Quran payload has {len(ayahs)} ayahs; expected {EXPECTED_AYAHS}")
if len({(row.get("surah"), row.get("ayah")) for row in ayahs}) != EXPECTED_AYAHS:
    fail("Quran payload contains duplicate or missing ayah references")

metadata = tabari.get("metadata", {})
if metadata.get("bookId") != 4:
    fail("tafsir payload is not the approved Quranpedia Tabari book 4")
entries = tabari.get("entries", [])
if len(entries) != EXPECTED_AYAHS:
    fail(f"Tabari payload has {len(entries)} entries; expected {EXPECTED_AYAHS}")
references = {(row.get("surah"), row.get("ayah")) for row in entries}
if len(references) != EXPECTED_AYAHS:
    fail("Tabari payload contains duplicate or missing ayah references")
if any(not isinstance(row.get("text"), str) or not row["text"].strip() for row in entries):
    fail("Tabari payload contains an empty passage")

print(f"APK VALIDATION PASSED: {APK} ({APK.stat().st_size} bytes)")
print("Embedded payload: 114 surahs, 6,236 Quran ayahs, 6,236 Tabari mappings.")
