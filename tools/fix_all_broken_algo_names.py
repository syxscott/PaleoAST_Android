#!/usr/bin/env python3
"""
修复所有被 fix_algo_names.py 误改的 PaleoResult.of(...) 调用, 并补完剩余迁移.

被破坏的模式:
1. 两个不同行被压成一行:  `PaleoResult.of("X.run") {Y_var_xxx = ...`  (algo 名称错, { 后面不是换行而是直接写代码)
2. 重复追加:               `PaleoResult.of("clustering.run") {algo_name.runos = ...`  (algo 名称前被插入额外)
3. 字符串被压到下一行:     `PaleoResult.of(majority_consensus.runn") {` (引号被截断)
4. 跨行:                  `PaleoResult.of("clusarma.run\n` (无 { 收尾)

策略: 根据每个 `fun X.run(...): PaleoResult<Y> = ...` 上下文, 把对应的 PaleoResult.of 改回正确 algo name,
并补上 { 结尾 (如果丢了), 把误删的换行恢复 (如果行被合并了).
"""
import re
from pathlib import Path

ROOT = Path("app/src/main/java/com/paleoast/android/algorithms")

# (file, old_substring, new_substring) tuples, 顺序无所谓
# 用 raw substring replace 避免正则复杂
FIXES = [
    # === Pic.kt ===
    (
        "Pic.kt",
        '): PaleoResult<BlombergKResult> = PaleoResult.of("diversity.compute") {',
        '): PaleoResult<BlombergKResult> = PaleoResult.of("blomberg_k") {',
    ),
    (
        "Pic.kt",
        'fun compute(treeRoot: NewickNode, traits: List<Double>): PaleoResult<PagelLambdaResult> = PaleoResult.of("diversity.compute") {',
        'fun compute(treeRoot: NewickNode, traits: List<Double>): PaleoResult<PagelLambdaResult> = PaleoResult.of("pagel_lambda") {',
    ),
    # === Morpho3D.kt ===
    (
        "Morpho3D.kt",
        'fun load(): PaleoResult<DemoIrisResult> = PaleoResult.of("csv_load") {',
        'fun load(): PaleoResult<DemoIrisResult> = PaleoResult.of("demo_iris_load") {',
    ),
    # === PhyloLongTail.kt ===
    # StrictConsensus.run: 2 行被压成 1 行
    (
        "PhyloLongTail.kt",
        'fun run(trees: List<NewickNode>): PaleoResult<StrictConsensusResult> = PaleoResult.of("cluststrict_consensus.run        if (trees.isEmpty()) return StrictConsensusResult("", 0)',
        'fun run(trees: List<NewickNode>): PaleoResult<StrictConsensusResult> = PaleoResult.of("strict_consensus.run") {\n        if (trees.isEmpty()) return StrictConsensusResult("", 0)',
    ),
    # MajorityConsensus.run: 引号错误
    (
        "PhyloLongTail.kt",
        'fun run(trees: List<NewickNode>, threshold: Double = 0.5): PaleoResult<MajorityConsensusResult> = PaleoResult.of(majority_consensus.runn") {',
        'fun run(trees: List<NewickNode>, threshold: Double = 0.5): PaleoResult<MajorityConsensusResult> = PaleoResult.of("majority_consensus.run") {',
    ),
    # HeuristicSearch.run
    (
        "PhyloLongTail.kt",
        'fun run(startTree: NewickNode, alignment: List<String>, maxIter: Int = 10): PaleoResult<HeuristicSearchResult> = PaleoResult.of("clustering.run") {',
        'fun run(startTree: NewickNode, alignment: List<String>, maxIter: Int = 10): PaleoResult<HeuristicSearchResult> = PaleoResult.of("heuristic_search.run") {',
    ),
    # AncestralStates.run
    (
        "PhyloLongTail.kt",
        'fun run(tree: NewickNode, traits: List<Double>, method: String = "pic"): PaleoResult<AncestralStatesResult> = PaleoResult.of("clustering.run") {',
        'fun run(tree: NewickNode, traits: List<Double>, method: String = "pic"): PaleoResult<AncestralStatesResult> = PaleoResult.of("ancestral_states.run") {',
    ),
    # PhyloAnova.run
    (
        "PhyloLongTail.kt",
        '): PaleoResult<PhyloAnovaResult> = PaleoResult.of("clustering.run") {',
        '): PaleoResult<PhyloAnovaResult> = PaleoResult.of("phylo_anova.run") {',
    ),
    # === Stratigraphy.kt ===
    # Arma.run
    (
        "Stratigraphy.kt",
        'fun run(series: List<Double>, p: Int = 2, nForecast: Int = 5): PaleoResult<ArmaResult> = PaleoResult.of("clusarma.run',
        'fun run(series: List<Double>, p: Int = 2, nForecast: Int = 5): PaleoResult<ArmaResult> = PaleoResult.of("arma.run") {',
    ),
    # Spectral.run
    (
        "Stratigraphy.kt",
        'fun run(series: List<Double>, sampleRate: Double = 1.0): PaleoResult<SpectralResult> = PaleoResult.of("clusteringspectral.run   val n = series.size',
        'fun run(series: List<Double>, sampleRate: Double = 1.0): PaleoResult<SpectralResult> = PaleoResult.of("spectral.run") {\n        val n = series.size',
    ),
    # StratigraphicCorrelation.run
    (
        "Stratigraphy.kt",
        'fun run(sectionA: List<Double>, sectionB: List<Double>): PaleoResult<CorrelationResult> = PaleoResult.of("clustering.run") {',
        'fun run(sectionA: List<Double>, sectionB: List<Double>): PaleoResult<CorrelationResult> = PaleoResult.of("stratigraphic_correlation.run") {',
    ),
    # CircularMean.run
    (
        "Stratigraphy.kt",
        'fun run(anglesDeg: List<Double>): PaleoResult<CircularMeanResult> = PaleoResult.of("clustering.rcircular_mean.run if (anglesDeg.isEmpty()) return CircularMeanResult(0.0, 0.0, 0.0)',
        'fun run(anglesDeg: List<Double>): PaleoResult<CircularMeanResult> = PaleoResult.of("circular_mean.run") {\n        if (anglesDeg.isEmpty()) return CircularMeanResult(0.0, 0.0, 0.0)',
    ),
    # NullModel.run (RipleyK's permutation test)
    (
        "Stratigraphy.kt",
        'fun run(matrix: List<List<Int>>, nPermutations: Int = 999, seed: Long = 42L): PaleoResult<NullModelResult> = PaleoResult.of("clustering.run") {',
        'fun run(matrix: List<List<Int>>, nPermutations: Int = 999, seed: Long = 42L): PaleoResult<NullModelResult> = PaleoResult.of("null_model.run") {',
    ),
    # RipleyK.run
    (
        "Stratigraphy.kt",
        'fun run(points: List<Pair<Double, Double>>, radii: List<Double>): PaleoResult<RipleyKResult> = PaleoResult.of("clustering.run") {',
        'fun run(points: List<Pair<Double, Double>>, radii: List<Double>): PaleoResult<RipleyKResult> = PaleoResult.of("ripley_k.run") {',
    ),
    # RoseDiagram.run
    (
        "Stratigraphy.kt",
        'fun run(anglesDeg: List<Double>, nBins: Int = 16): PaleoResult<RoseDiagramResult> = PaleoResult.of("clustering.run") {',
        'fun run(anglesDeg: List<Double>, nBins: Int = 16): PaleoResult<RoseDiagramResult> = PaleoResult.of("rose_diagram.run") {',
    ),
    # Eigenshape.run
    (
        "Stratigraphy.kt",
        'fun run(outlines: List<List<Pair<Double, Double>>>, nComponents: Int = 2): PaleoResult<EigenshapeResult> = PaleoResult.of("clustering.run") {',
        'fun run(outlines: List<List<Pair<Double, Double>>>, nComponents: Int = 2): PaleoResult<EigenshapeResult> = PaleoResult.of("eigenshape.run") {',
    ),
    # === MacroEvolution.kt ===
    # ImputeMissing.run
    (
        "MacroEvolution.kt",
        'fun run(data: List<List<Double>>, method: String = "mean"): PaleoResult<ImputeResult> = PaleoResult.of("clusteimpute.run       val p = if (data.isEmpty()) 0 else data[0].size',
        'fun run(data: List<List<Double>>, method: String = "mean"): PaleoResult<ImputeResult> = PaleoResult.of("impute_missing.run") {\n        val p = if (data.isEmpty()) 0 else data[0].size',
    ),
    # Transform.run
    (
        "MacroEvolution.kt",
        'fun run(data: List<List<Double>>, method: String = "zscore"): PaleoResult<TransformResult> = PaleoResult.of("clusteringtransform.run   val p = if (data.isEmpty()) 0 else data[0].size',
        'fun run(data: List<List<Double>>, method: String = "zscore"): PaleoResult<TransformResult> = PaleoResult.of("transform.run") {\n        val p = if (data.isEmpty()) 0 else data[0].size',
    ),
    # She.run
    (
        "MacroEvolution.kt",
        'fun run(abundances: List<Double>): PaleoResult<SheResult> = PaleoResult.of("clustering.she.run  val pos = abundances.filter { it > 0 }',
        'fun run(abundances: List<Double>): PaleoResult<SheResult> = PaleoResult.of("she.run") {\n        val pos = abundances.filter { it > 0 }',
    ),
    # AbundanceModels.run
    (
        "MacroEvolution.kt",
        'fun run(abundances: List<Double>): PaleoResult<AbundanceModelsResult> = PaleoResult.of("clustering.run") {abundance_models.runos = abundances.filter { it > 0 }.sortedDescending()',
        'fun run(abundances: List<Double>): PaleoResult<AbundanceModelsResult> = PaleoResult.of("abundance_models.run") {\n        val pos = abundances.filter { it > 0 }.sortedDescending()',
    ),
    # Dtw.run
    (
        "MacroEvolution.kt",
        'fun run(a: List<Double>, b: List<Double>): PaleoResult<DtwResult> = PaleoResult.of("clustering.rdtw.run val n = a.size; val m = b.size',
        'fun run(a: List<Double>, b: List<Double>): PaleoResult<DtwResult> = PaleoResult.of("dtw.run") {\n        val n = a.size; val m = b.size',
    ),
    # Paleoenv.run
    (
        "MacroEvolution.kt",
        'fun run(fossilSample: List<Double>, modernSamples: List<List<Double>>): PaleoResult<PaleoenvResult> = PaleoResult.of("clustering.run") {\npaleoenv.runsts = modernSamples.map { s ->',
        'fun run(fossilSample: List<Double>, modernSamples: List<List<Double>>): PaleoResult<PaleoenvResult> = PaleoResult.of("paleoenv.run") {\n        val dists = modernSamples.map { s ->',
    ),
    # Markov.run
    (
        "MacroEvolution.kt",
        'fun run(sequence: List<String>): PaleoResult<MarkovResult> = PaleoResult.of("clustering.run") {\n  markov.runes = sequence.distinct()',
        'fun run(sequence: List<String>): PaleoResult<MarkovResult> = PaleoResult.of("markov.run") {\n        val states = sequence.distinct()',
    ),
]


def main():
    # group by file
    by_file: dict[str, list[tuple[str, str]]] = {}
    for fname, old, new in FIXES:
        by_file.setdefault(fname, []).append((old, new))

    for fname, ops in by_file.items():
        p = ROOT / fname
        text = p.read_text(encoding="utf-8")
        applied = 0
        for old, new in ops:
            if old not in text:
                print(f"  [SKIP] {fname}: not found - {old[:80]!r}")
                continue
            text = text.replace(old, new)
            applied += 1
        if applied:
            p.write_text(text, encoding="utf-8")
            print(f"[OK] {fname}: {applied}/{len(ops)} fix(es) applied")


if __name__ == "__main__":
    main()
