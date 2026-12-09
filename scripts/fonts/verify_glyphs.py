#!/usr/bin/env python3
"""Fail if any bundled display font is missing a Hungarian glyph (ő ű Ő Ű and friends).

Usage: python3 scripts/fonts/verify_glyphs.py App/KretaPlus/Resources/Fonts/*.ttf
Requires fontTools (pip install fonttools).
"""
import sys
from fontTools.ttLib import TTFont

REQUIRED = "aábcdeéfghiíjklmnoóöőpqrstuúüűvwxyzAÁBCDEÉFGHIÍJKLMNOÓÖŐPQRSTUÚÜŰVWXYZ0123456789.,:;!?–—„”'’()%+-/"


def main(paths):
    bad = False
    for path in paths:
        cmap = TTFont(path).getBestCmap()
        missing = [c for c in REQUIRED if ord(c) not in cmap]
        if missing:
            bad = True
            print(f"FAIL {path}: missing {''.join(missing)}")
        else:
            print(f"ok   {path}: all {len(REQUIRED)} glyphs present (ő ű Ő Ű included)")
    return 1 if bad or not paths else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
