#!/usr/bin/env python3
"""
修复所有 PaleoResult.of("...") { ... } 块中的 `return X` 语句.
- 非末尾的 return X → return@of X
- 最后一个 return X → X (作为 lambda 最后表达式)

简单方法: 找到每个 PaleoResult.of 块 (用花括号匹配), 把里面的 `return X` 改写.
"""
import re
from pathlib import Path

ROOT = Path("app/src/main/java/com/paleoast/android/algorithms")
FILES = [
    "MacroEvolution.kt",
    "PhyloLongTail.kt",
    "Stratigraphy.kt",
    "Pic.kt",
    "Morpho3D.kt",
    "Parsers.kt",
    "Survival.kt",
    "Rarefaction.kt",
    "Diversity.kt",
    "DistanceStats.kt",
    "CanonicalAnalysis.kt",
    "CsvLoader.kt",
    "GeoJsonParser.kt",
]


def fix_file(path: Path) -> int:
    text = path.read_text(encoding="utf-8")
    lines = text.split("\n")
    out_lines = []
    inside_of = False
    of_block_start = -1
    brace_depth = 0
    of_line_idx = -1  # index in out_lines where we wrote the PaleoResult.of line
    pending_lambda_open_line = -1  # the line with `{` (might be same as of_line or next)
    n_fixed = 0
    i = 0
    while i < len(lines):
        line = lines[i]
        if not inside_of:
            out_lines.append(line)
            # detect entering of(...)  { ... }
            if "PaleoResult.of(" in line:
                inside_of = True
                of_line_idx = len(out_lines) - 1
                brace_depth = line.count("{") - line.count("}")
                # the { may be on the same line OR on a later line (we need to keep consuming)
                if brace_depth <= 0:
                    # next non-empty line should have {
                    pass
            i += 1
        else:
            # consume lines until matching close brace
            # First, look ahead: we need to know whether the `return X` is the LAST return before the closing brace
            opens = line.count("{")
            closes = line.count("}")
            new_depth = brace_depth + opens - closes
            # Process this line: convert "return FooResult(" → "return@of FooResult(" or just "FooResult("
            stripped = line.strip()
            if re.match(r"^return\s+[A-Z][A-Za-z0-9_]*Result(\s|\(|$)", stripped) and "return@of" not in stripped:
                # Determine if this is the LAST return-before-close
                # Heuristic: peek ahead from next non-empty line until close brace
                is_last = True
                depth = new_depth
                for j in range(i + 1, len(lines)):
                    nl = lines[j]
                    depth += nl.count("{") - nl.count("}")
                    if depth <= 0:
                        break
                    nstripped = nl.strip()
                    if re.match(r"^return\s+[A-Z][A-Za-z0-9_]*Result(\s|\(|$)", nstripped) and "return@of" not in nstripped:
                        is_last = False
                        break
                if is_last:
                    # replace `return X` with just `X`
                    new_line = re.sub(r"^(\s*)return\s+", r"\1", line, count=1)
                else:
                    new_line = re.sub(r"^(\s*)return\s+", r"\1return@of ", line, count=1)
                out_lines.append(new_line)
                n_fixed += 1
            else:
                out_lines.append(line)
            brace_depth = new_depth
            if brace_depth <= 0:
                inside_of = False
            i += 1
    if n_fixed:
        path.write_text("\n".join(out_lines), encoding="utf-8")
    return n_fixed


def main():
    total = 0
    for fname in FILES:
        p = ROOT / fname
        if not p.exists():
            continue
        n = fix_file(p)
        if n:
            print(f"[OK] {fname}: fixed {n} return(s)")
            total += n
    print(f"Total: {total} return(s) fixed")


if __name__ == "__main__":
    main()
