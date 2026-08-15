#!/usr/bin/env python3
"""
给测试代码中的 PaleoResult.of 调用加 .orFail("algo_name") 解包.
模式: `val r = Algo.run(...)` → `val r = Algo.run(...).orFail("algo")`
      但如果下一行已经是 `assertXxx(r.isFailure)`, 跳过.
"""
import re
from pathlib import Path

ROOT = Path("app/src/test/java/com/paleoast/android/algorithms")
FILES = [
    "StratigraphyTest.kt",
    "PhyloLongTailTest.kt",
    "PicTest.kt",
    "MacroEvolutionTest.kt",
    "Morpho3DTest.kt",
    "ParsersTest.kt",
    "SurvivalTest.kt",
    "RarefactionTest.kt",
    "DiversityTest.kt",
    "DistanceStatsTest.kt",
    "CanonicalAnalysisTest.kt",
    "CsvLoaderTest.kt",
    "GeoJsonParserTest.kt",
]

# 算法名映射 (类名 → algo_name)
ALGO_NAME = {
    "Coniss": "coniss",
    "Biostrat": "biostrat",  # both ua and rasc
    "Arma": "arma",
    "Spectral": "spectral",
    "StratCorrelation": "stratigraphic_correlation",
    "CircularMean": "circular_mean",
    "NullModel": "null_model",
    "RipleyK": "ripley_k",
    "RoseDiagram": "rose_diagram",
    "Eigenshape": "eigenshape",
    "Fitch": "fitch",
    "StrictConsensus": "strict_consensus",
    "MajorityConsensus": "majority_consensus",
    "HeuristicSearch": "heuristic_search",
    "AncestralStates": "ancestral_states",
    "PhyloAnova": "phylo_anova",
    "Pic": "pic",
    "BlombergK": "blomberg_k",
    "PagelLambda": "pagel_lambda",
    "Fbd": "fbd",
    "DiversityDynamics": "diversity_dynamics",
    "ExtinctionConfidence": "extinction",
    "IsotopeSeries": "isotope",
    "Allometry": "allometry",
    "Efa": "efa",
    "RelativeWarps": "relative_warps",
    "EvolutionRate": "evolution_rate",
    "TwoBlockPls": "twoblock_pls",
    "MissingSummary": "missing_summary",
    "ImputeMissing": "impute_missing",
    "Transform": "transform",
    "SubsetData": "subset_data",
    "She": "she",
    "AbundanceModels": "abundance_models",
    "Dtw": "dtw",
    "Paleoenv": "paleoenv",
    "Markov": "markov",
    "Gpa3D": "gpa3d",
    "Tps3D": "tps3d",
    "DemoIris": "demo_iris",
    "Newick": "newick",
    "TpsParser": "tps",
}


def fix_file(path: Path) -> int:
    text = path.read_text(encoding="utf-8")
    lines = text.split("\n")
    n_fixed = 0
    for i, line in enumerate(lines):
        stripped = line.strip()
        # Match "val r = Algo.run(...)" or "val r = Algo.X(...)" pattern
        m = re.match(r"^(\s*)val\s+(\w+)\s*=\s*(\w+)\.(run|compute|fit|test|load|parse|parseFile|ua|rasc|blombergK|pagelLambda|fitch|ancestralStates|strictConsensus|majorityConsensus|heuristicSearch|phyloAnova|compute)\b", line)
        if not m:
            continue
        indent = m.group(1)
        var_name = m.group(2)
        class_name = m.group(3)
        # Skip if already has .orFail
        if ".orFail" in line:
            continue
        # Get algo name
        algo = ALGO_NAME.get(class_name, class_name.lower())
        # Find the end of this statement (matching parens) and insert .orFail
        # Simple: find the last ")" on the line and append after it
        # But there might be continuation on next lines. For now, just append .orFail before the trailing newline
        # The end of the call is the LAST ")" on this line
        last_paren = line.rfind(")")
        if last_paren == -1:
            # Multi-line call - find next line with ")" at end
            for j in range(i + 1, min(i + 20, len(lines))):
                if ")" in lines[j]:
                    last_paren_idx = j
                    last_paren = lines[j].rfind(")")
                    break
            else:
                continue  # give up
        # Insert .orFail
        if last_paren + 1 == len(line) or line[last_paren + 1:].strip() == "":
            # Last char of line is ")"
            lines[i] = line[:last_paren + 1] + f'.orFail("{algo}")'
            n_fixed += 1
    if n_fixed:
        path.write_text("\n".join(lines), encoding="utf-8")
    return n_fixed


def main():
    total = 0
    for fname in FILES:
        p = ROOT / fname
        if not p.exists():
            continue
        n = fix_file(p)
        if n:
            print(f"[OK] {fname}: fixed {n} test call(s)")
            total += n
    print(f"Total: {total} test call(s) fixed")


if __name__ == "__main__":
    main()
