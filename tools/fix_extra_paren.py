#!/usr/bin/env python3
"""修上次 dedup 留下的 .orFail("X")) 多余括号 → .orFail("X")"""
import re
from pathlib import Path

TEST_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\test\java\com\paleoast\android\algorithms")
pattern = re.compile(r'\.orFail\("([^"]+)"\)\)')

total = 0
for f in sorted(TEST_DIR.glob("*Test.kt")):
    text = f.read_text(encoding="utf-8")
    new_text, n = pattern.subn(lambda m: f'.orFail("{m.group(1)}")', text)
    if n > 0:
        f.write_text(new_text, encoding="utf-8")
        total += n
        print(f"  {f.name}: {n} extra paren fixed")
print(f"\nTotal fixed: {total}")
