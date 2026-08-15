#!/usr/bin/env python3
"""
修正错误的 PaleoResult.of 名字: 把文件内所有错的 (用第一个 algo_name 命名的) 替换为正确名字
策略: 对每个文件, 读其所有 class/object 里的 fun X.fn 签名, 用 class.fn 找正确的 algo_name
"""
import re
from pathlib import Path

ALGO_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\algorithms")

# 正确的 algo_name 映射: 必须是 class.function 名 + 我们设置的 algo_name
# 这里直接 hardcode 所有正确的 (从 ALGOS_TO_MIGRATE)
ALGOS = {
    "Clustering.run": "clustering.run",
    "Clustering.kMeans": "clustering.kmeans",
    "Gpa2D.run": "gpa2d.run",
    "Tps2D.fit": "tps2d.fit",
    "Gpa3D.run": "gpa3d.run",
    "Tps3D.fit": "tps3d.fit",
    "Coniss.run": "coniss.run",
    "Biostrat.ua": "biostrat.ua",
    "Arma.run": "arma.run",
    "Spectral.run": "spectral.run",
    "StratigraphicCorrelation.run": "stratcorr.run",
    "CircularMean.run": "circular_mean.run",
    "Fbd.run": "fbd.run",
    "DiversityDynamics.run": "diversity_dynamics.run",
    "ExtinctionConfidence.run": "extinction.run",
    "IsotopeSeries.run": "isotope.run",
    "Allometry.run": "allometry.run",
    "Efa.run": "efa.run",
    "RelativeWarps.run": "relative_warps.run",
    "EvolutionRate.run": "evolution_rate.run",
    "TwoBlockPls.run": "twoblock_pls.run",
    "MissingSummary.run": "missing_summary.run",
    "ImputeMissing.run": "impute.run",
    "Transform.run": "transform.run",
    "SubsetData.run": "subset.run",
    "She.run": "she.run",
    "AbundanceModels.run": "abundance_models.run",
    "Dtw.run": "dtw.run",
    "Paleoenv.run": "paleoenv.run",
    "Markov.run": "markov.run",
    "Diversity.compute": "diversity.compute",
    "Rarefaction.compute": "rarefaction.compute",
    "BetaDiversity.compute": "beta_diversity.compute",
    "Cca.run": "cca.run",
    "Lda.run": "lda.run",
    "Anosim.test": "anosim.run",
    "Permanova.test": "permanova.run",
    "Simper.compute": "simper.run",
    "Pic.compute": "pic.compute",
    "Pic.blombergK": "pcm.blomberg_k",
    "Pic.pagelLambda": "pagel_lambda.run",
    "AncestralStates.run": "ancestral_states.run",
    "PhyloAnova.run": "phylo_anova.run",
    "Fitch.run": "fitch.run",
    "StrictConsensus.run": "strict_consensus.run",
    "MajorityConsensus.run": "majority_consensus.run",
    "HeuristicSearch.run": "heuristic_search.run",
    "TreeBuilders.upgma": "distance_upgma",
    "TreeBuilders.neighborJoining": "nj.run",
    "KaplanMeier.compute": "kaplan_meier.run",
    "LogRank.test": "log_rank.run",
    "CohortSurvivorship.compute": "cohort.run",
    "Newick.parse": "newick_parse",
    "Newick.parseFile": "newick_parse_file",
    "TpsParser.parse": "tps_parse",
    "FastaParser.parse": "fasta_parse",
    "FastaParser.parseFile": "fasta_parse_file",
    "GeoJsonParser.parse": "geojson_parse",
    "NexusParser.parse": "nexus_parse",
    "NexusParser.parseFile": "nexus_parse_file",
    "CsvLoader.load": "csv_load",
    "CsvLoader.parse": "csv_parse",
}

def process_file(path: Path):
    text = path.read_text(encoding="utf-8")
    # 找所有 class/object 块, 找其下的 fun X.fn 签名
    # 用 regex: object ClassName { ... fun fn(...) ...
    class_pattern = re.compile(r"(?:object|data class|class)\s+(\w+)(?:\([^)]*\))?\s*\{")
    current_class = None
    fixed = 0
    # 一次扫描替换
    # 找所有 "fun fn(...)":  -> PaleoResult<...> = PaleoResult.of("WRONG")
    fun_pattern = re.compile(
        r"object\s+(\w+)[^{]*\{[^}]*?fun\s+(\w+)\s*\([^)]*\)[^=]*=\s*PaleoResult\.of\(\"([^\"]+)\"\)\s*\{",
        re.DOTALL
    )
    # 这 regex 太复杂, 改用更简单的方式:
    # 1. 先把文件按 object/class 块切分
    # 2. 对每个块, 找 fun X.fn 的名字, 然后替换块内的 PaleoResult.of 名字

    # 简化: 用更精确的 regex 找 (object X { ... fun fn(...) ... PaleoResult.of("Y") {)
    # 用 lookahead 找最靠近 fun 的 object
    for m in list(re.finditer(r"fun\s+(\w+)\s*\([^)]*\)\s*:[^=]*=\s*PaleoResult\.of\(\"([^\"]+)\"\)", text, re.DOTALL)):
        fn_name = m.group(1)
        current_name = m.group(2)
        # 找最近的 object/class 名称
        # 在 m.start() 之前最近的 "object X" 或 "class X" 声明
        prefix = text[:m.start()]
        # 找最后一个 object/class 声明
        class_match = None
        for cm in re.finditer(r"(?:object|data class|class)\s+(\w+)", prefix):
            class_match = cm
        if class_match:
            cls_name = class_match.group(1)
            key = f"{cls_name}.{fn_name}"
            if key in ALGOS and ALGOS[key] != current_name:
                # 替换
                start = m.start(2)
                end = m.end(2)
                text = text[:start] + ALGOS[key] + text[end:]
                fixed += 1
                print(f"  {path.name}: {fn_name} ({current_name} -> {ALGOS[key]})")
    if fixed > 0:
        path.write_text(text, encoding="utf-8")
    return fixed

if __name__ == "__main__":
    total = 0
    for f in sorted(ALGO_DIR.glob("*.kt")):
        n = process_file(f)
        total += n
    print(f"\nTotal fixed: {total}")
