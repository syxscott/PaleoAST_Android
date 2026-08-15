#!/usr/bin/env python3
"""
Fix all `if (cond) return X` → `if (cond) return@of X` patterns in PaleoResult.of blocks.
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
    brace_depth = 0
    n_fixed = 0
    for line in lines:
        if not inside_of:
            out_lines.append(line)
            if "PaleoResult.of(" in line:
                inside_of = True
                brace_depth = line.count("{") - line.count("}")
            continue
        # We're inside an of block
        # Look for "if (cond) return X" (no return@of)
        new_line = line
        # Pattern: "return X" where X is [A-Z][A-Za-z0-9_]*Result or other capital-identifier
        # We want to convert "return FooResult(" → "return@of FooResult("
        if re.search(r"return\s+[A-Z][A-Za-z0-9_]*(\s|\(|$)", line) and "return@of" not in line:
            # Replace "return X" with "return@of X" — only the LAST occurrence on the line (or all?)
            # If the line is like "if (cond) return X" or "} catch (e) { return X }"
            # Just convert " return X" → " return@of X" (with leading space to avoid matching return@of)
            new_line = re.sub(r"(\s)return\s+([A-Z])", r"\1return@of \2", line)
            if new_line != line:
                n_fixed += 1
        out_lines.append(new_line)
        brace_depth += line.count("{") - line.count("}")
        if brace_depth <= 0:
            inside_of = False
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
