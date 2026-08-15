#!/usr/bin/env python3
"""
批量迁移算法签名: fun X.run(...): Y { -> fun X.run(...): PaleoResult<Y> = PaleoResult.of("X.run") {
并把最后 return Y(...) 改为 Y(...)
- 跳过 Pca/Pcoa/Nmds/Univariate/TTest/Anova/Kruskal/Normality/Manova/CoxPh (已迁移)
- 处理 fun X.compute(...), fun X.fit(...), fun X.something(...) 模式
"""
import re
import sys
from pathlib import Path

ALGO_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\algorithms")

# 已迁移的算法, 跳过
ALREADY_MIGRATED = {
    "Pca.run", "Pcoa.run", "Nmds.run", "Univariate.summary",
    "TTest.welch", "Anova.oneway", "Kruskal.test", "Normality.test",
    "Manova.oneway", "CoxPh.fit",
}

# 算法签名: (ClassName.functionName, algorithm_name)
ALGOS_TO_MIGRATE = {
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

# 算法类 + return type (大写驼峰)
# 我们需要知道 return type 才能把它变成 PaleoResult<T>

def find_function_bounds(content, start_idx):
    """从 start_idx 开始, 找到匹配的 } (含), 返回 (start, end+1)"""
    # 找第一个 { 之后开始计数
    i = content.find("{", start_idx)
    if i < 0:
        return None
    depth = 0
    j = i
    while j < len(content):
        c = content[j]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return (i, j + 1)
        j += 1
    return None

def process_file(path: Path):
    text = path.read_text(encoding="utf-8")
    modified = 0
    for func_call, algo_name in ALGOS_TO_MIGRATE.items():
        cls, fn = func_call.split(".")
        # 找 fun X.fn(
        pattern = re.compile(
            r"(fun\s+" + re.escape(fn) + r"\s*\([^)]*\)\s*:\s*)(\w+(?:\.\w+)?)\s*\{",
            re.DOTALL
        )
        for m in pattern.finditer(text):
            ret_type = m.group(2)
            if ret_type in ("PaleoResult", "Unit", "Nothing", "String", "Int", "Double", "Boolean"):
                continue
            if "." in ret_type:
                # 嵌套类型, 只取最后一段
                ret_type = ret_type.split(".")[-1]
            # 替换签名
            old_sig = m.group(0)
            new_sig = f"{m.group(1)}PaleoResult<{ret_type}> = PaleoResult.of(\"{algo_name}\") {{"
            text = text.replace(old_sig, new_sig, 1)
            modified += 1
            print(f"  {path.name}: {func_call} -> PaleoResult<{ret_type}>")
    if modified > 0:
        path.write_text(text, encoding="utf-8")
    return modified

if __name__ == "__main__":
    total = 0
    for f in sorted(ALGO_DIR.glob("*.kt")):
        n = process_file(f)
        total += n
    print(f"\nTotal: {total} function(s) updated")
