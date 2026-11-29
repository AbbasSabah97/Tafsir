#!/usr/bin/env python3
"""Regression tests for Quranpedia's ayah-indexed Tabari dump mapping."""
import unittest

from build_content_assets import collect_tafsir


class TabariMappingTests(unittest.TestCase):
    def test_parent_ayah_is_authoritative_when_nested_annotation_is_compact(self):
        payload = {
            "book": {"id": 4},
            "ayahs": [
                {"surah": 1, "ayah": 1, "content": [
                    {"text": "تفسير الآية الأولى", "ayahs": "1"}
                ]},
                {"surah": 10, "ayah": 1, "content": [
                    {"text": "تفسير يونس الأولى", "ayahs": "1365"}
                ]},
            ],
        }
        result = {}
        collect_tafsir(payload, result)
        self.assertEqual(result[(1, 1)], ["تفسير الآية الأولى"])
        self.assertEqual(result[(10, 1)], ["تفسير يونس الأولى"])
        self.assertNotIn((10, 1365), result)

    def test_duplicate_parent_ayah_is_rejected(self):
        row = {"surah": 1, "ayah": 1, "content": [{"text": "نص", "ayahs": "1"}]}
        with self.assertRaisesRegex(ValueError, "Duplicate Tabari source row"):
            collect_tafsir({"book": {"id": 4}, "ayahs": [row, row]}, {})

    def test_invalid_parent_ayah_is_rejected(self):
        row = {"surah": 1, "ayah": 8, "content": [{"text": "نص", "ayahs": "8"}]}
        with self.assertRaisesRegex(ValueError, "Invalid Tabari row ayah"):
            collect_tafsir({"book": {"id": 4}, "ayahs": [row]}, {})

    def test_missing_content_is_rejected(self):
        row = {"surah": 1, "ayah": 1, "content": []}
        with self.assertRaisesRegex(ValueError, "Missing Tabari content list"):
            collect_tafsir({"book": {"id": 4}, "ayahs": [row]}, {})


if __name__ == "__main__":
    unittest.main()
