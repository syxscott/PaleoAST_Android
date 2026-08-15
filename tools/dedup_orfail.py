#!/usr/bin/env python3
"""去重 .orFail("X").orFail("X") 链"""
import re
from pathlib import Path

TEST_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\test\java\com\paleoast\android\algorithms")

# 匹配 .orFail("X") 紧跟 1+ 个 .orFail("X") 链
# 用 named group 拿到 X, 后续 (?P=n) 引用
pattern = re.compile(r'\.orFail\("(?P<n>[^"]+)"\)(?:\.orFail\("(?P=n)"\))+')

total = 0
for f in sorted(TEST_DIR.glob("*Test.kt")):
    text = f.read_text(encoding="utf-8")
    new_text, _ = pattern.subn(lambda m: f'.orFail("{m.group("n")}")', text)
    if new_text != text:
        f.write_text(new_text, encoding="utf-8")
        n_dedup = text.count(".orFail(") - new_text.count(".orFail(")
        total += n_dedup
        print(f"  {f.name}: {n_dedup} duplicates removed")
print(f"\nTotal duplicates removed: {total}")
