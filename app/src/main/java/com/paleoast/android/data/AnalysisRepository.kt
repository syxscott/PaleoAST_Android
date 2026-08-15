package com.paleoast.android.data

import com.paleoast.android.bridge.ApiResult
import com.paleoast.android.bridge.PaleoPython

/**
 * AnalysisRepository — 对 UI 暴露的高层 API, 把 ApiResult 转为强类型结果
 *
 * UI 层只需:
 *   val repo = AnalysisRepository()
 *   val r = repo.pcaRun(data, nComponents = 2)
 *   when (r) {
 *     is AnalysisResult.Success -> { val pca = r.data }
 *     is AnalysisResult.Failure -> { showError(r.error) }
 *   }
 */
class AnalysisRepository {

    /**
     * 探测 Python kernel 是否已初始化
     * @return true 如果 Chaquopy 启动成功 (返回非 null "pong" 字符串)
     */
    suspend fun ping(): Boolean = PaleoPython.ping() != null

    /**
     * 获取当前 kernel 的版本信息 (Python / numpy / scipy / sklearn / paleoast)
     * @return KernelInfo 或 null (kernel 未启动)
     */
    suspend fun kernelInfo(): KernelInfo? {
        val m = PaleoPython.kernelInfo() ?: return null
        return KernelInfo.fromMap(m)
    }

    /**
     * 矩阵摘要
     * @param data List<List<Double>> (n × p)
     */
    suspend fun matrixSummary(data: List<List<Double>>): AnalysisResult<MatrixSummary> {
        return call("matrix_summary", data) { MatrixSummary.fromMap(it) }
    }

    /**
     * 主成分分析
     */
    suspend fun pcaRun(
        data: List<List<Double>>,
        nComponents: Int = 2,
        standardize: Boolean = true,
    ): AnalysisResult<PCAResult> {
        return call("pca_run", data, nComponents, standardize) { PCAResult.fromMap(it) }
    }

    /**
     * 主坐标分析
     */
    suspend fun pcoaRun(
        data: List<List<Double>>,
        distanceMetric: String = "bray",
        nComponents: Int = 2,
    ): AnalysisResult<PCoAResult> {
        return call("pcoa_run", data, distanceMetric, nComponents) { PCoAResult.fromMap(it) }
    }

    /**
     * 非度量多维标度
     */
    suspend fun nmdsRun(
        data: List<List<Double>>,
        distanceMetric: String = "bray",
        nDimensions: Int = 2,
        nInit: Int = 4,
        seed: Int = 42,
    ): AnalysisResult<NMDSResult> {
        return call("nmds_run", data, distanceMetric, nDimensions, nInit, seed) { NMDSResult.fromMap(it) }
    }

    /**
     * 多样性指数 (1D 或 2D 输入)
     */
    suspend fun diversityCompute(values: List<List<Double>>): AnalysisResult<List<DiversityResult>> {
        return call("diversity_compute", values) { list ->
            (list as? List<*>)?.map { item ->
                DiversityResult.fromMap(item as? Map<String, Any?> ?: emptyMap())
            } ?: emptyList()
        }
    }

    /**
     * 稀疏化曲线
     */
    suspend fun rarefactionCompute(values: List<Double>, nSteps: Int = 20): AnalysisResult<RarefactionCurve> {
        return call("rarefaction_compute", values, nSteps) { RarefactionCurve.fromMap(it) }
    }

    // ============ 9 个新分析 API（阶段 A 修复后接入） ============

    /** ANOSIM — 组间相似性分析 */
    suspend fun anosimRun(
        data: List<List<Double>>,
        groups: List<Int>,
        distanceMetric: String = "bray_curtis",
        nPermutations: Int = 999,
    ): AnalysisResult<Map<String, Any?>> = callMap("anosim_run", data, groups, distanceMetric, nPermutations)

    /** PERMANOVA — 置换多元方差分析 */
    suspend fun permanovaRun(
        data: List<List<Double>>,
        groups: List<Int>,
        distanceMetric: String = "bray_curtis",
        nPermutations: Int = 999,
    ): AnalysisResult<Map<String, Any?>> = callMap("permanova_run", data, groups, distanceMetric, nPermutations)

    /** CCA — 典范对应分析 */
    suspend fun ccaRun(
        species: List<List<Double>>,
        environmental: List<List<Double>>,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("cca_run", species, environmental, nComponents)

    /** LDA — 线性判别分析 */
    suspend fun ldaRun(
        data: List<List<Double>>,
        groups: List<Int>,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("lda_run", data, groups, nComponents)

    /** Univariate 描述统计 */
    suspend fun univariateSummary(data: List<List<Double>>): AnalysisResult<Map<String, Any?>> =
        callMap("univariate_summary", data)

    /** t 检验 (2 组) */
    suspend fun univariateTTest(
        data: List<List<Double>>,
        groups: List<Int>,
        column: Int = 0,
    ): AnalysisResult<Map<String, Any?>> = callMap("univariate_t_test", data, groups, column)

    /** 单因素 ANOVA */
    suspend fun univariateAnova(
        data: List<List<Double>>,
        groups: List<Int>,
        column: Int = 0,
    ): AnalysisResult<Map<String, Any?>> = callMap("univariate_anova", data, groups, column)

    /** Kruskal-Wallis 非参数检验 */
    suspend fun univariateKruskal(
        data: List<List<Double>>,
        groups: List<Int>,
        column: Int = 0,
    ): AnalysisResult<Map<String, Any?>> = callMap("univariate_kruskal", data, groups, column)

    /** 正态性检验 */
    suspend fun univariateNormality(
        data: List<List<Double>>,
        column: Int = 0,
    ): AnalysisResult<Map<String, Any?>> = callMap("univariate_normality", data, column)

    /** Allometry 异速生长分析 (3D landmarks) */
    suspend fun allometryRun(
        landmarks3d: List<List<List<Double>>>,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("allometry_run", landmarks3d, nComponents)

    /** 演化速率分析 (BM/OU/Directional + AIC) */
    suspend fun evolutionRateRun(
        times: List<Double>,
        traits: List<Double>,
    ): AnalysisResult<Map<String, Any?>> = callMap("evolution_rate_run", times, traits)

    /** Beta 多样性分解 */
    suspend fun betaDiversity(
        abundance: List<List<Double>>,
        method: String = "jaccard",
    ): AnalysisResult<Map<String, Any?>> = callMap("beta_diversity", abundance, method)

    /** 零模型 C-score */
    suspend fun nullModelCscore(
        presence: List<List<Double>>,
        nPermutations: Int = 999,
    ): AnalysisResult<Map<String, Any?>> = callMap("null_model_cscore", presence, nPermutations)

    /** CONISS 约束增量聚类 */
    suspend fun conissRun(
        values: List<List<Double>>,
        nZones: Int = 4,
    ): AnalysisResult<Map<String, Any?>> = callMap("coniss_run", values, nZones)

    /** 方向统计 (Circular mean) */
    suspend fun circularMean(anglesDeg: List<Double>): AnalysisResult<Map<String, Any?>> =
        callMap("circular_mean", anglesDeg)

    /** 同位素序列分析 */
    suspend fun isotopeSeries(
        times: List<Double>,
        d13c: List<Double>,
        d18o: List<Double>? = null,
    ): AnalysisResult<Map<String, Any?>> = callMap("isotope_series", times, d13c, d18o)

    /** 马尔可夫链状态转移 */
    suspend fun markovRun(sequence: List<Int>): AnalysisResult<Map<String, Any?>> =
        callMap("markov_run", sequence)

    /** 群组存活曲线 */
    suspend fun cohortSurvivorship(
        fossilRecords: List<List<Double>>,
        intervals: List<List<Double>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("cohort_survivorship", fossilRecords, intervals)

    /** 多样性动态 (Exponential / Logistic 拟合) */
    suspend fun diversityDynamics(
        times: List<Double>,
        diversities: List<Double>,
        model: String = "logistic",
    ): AnalysisResult<Map<String, Any?>> = callMap("diversity_dynamics", times, diversities, model)

    /** 灭绝置信区间 */
    suspend fun extinctionConfidence(
        ladPositions: List<Double>,
        samplingInterval: Double = 1.0,
        detectionProbability: Double = 1.0,
        confidenceLevel: Double = 0.95,
    ): AnalysisResult<Map<String, Any?>> = callMap(
        "extinction_confidence", ladPositions, samplingInterval, detectionProbability, confidenceLevel
    )

    // ============ 阶段 100% 移植 (B 阶段 B7) ============

    /** 椭圆傅里叶分析 (EFA) */
    suspend fun efaRun(
        contour: List<List<Double>>,
        nHarmonics: Int = 10,
    ): AnalysisResult<Map<String, Any?>> = callMap("efa_run", contour, nHarmonics)

    /** 特征形状分析 */
    suspend fun eigenshapeRun(
        efaCoefficientsList: List<List<List<Double>>>,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("eigenshape_run", efaCoefficientsList, nComponents)

    /** 相对扭曲分析 */
    suspend fun relativeWarpsRun(
        alignedConfigurations: List<List<List<Double>>>,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("relative_warps_run", alignedConfigurations, nComponents)

    /** 祖先状态重建 (BM/OU) */
    suspend fun ancestralStatesRun(
        newick: String,
        traits: Any,
        model: String = "bm",
    ): AnalysisResult<Map<String, Any?>> = callMap("ancestral_states_run", newick, traits, model)

    /** 系统发育 ANOVA */
    suspend fun phyloAnovaRun(
        newick: String,
        traits: Any,
        groupLabels: Any,
        nPermutations: Int = 999,
    ): AnalysisResult<Map<String, Any?>> = callMap("phylo_anova_run", newick, traits, groupLabels, nPermutations)

    /** PIC — Felsenstein 1985 独立对照
     *
     * @param newick  Newick 树
     * @param traits  Map<tipName, Double> 或 List<Double> (按叶节点顺序)
     */
    suspend fun pcmPic(
        newick: String,
        traits: Any,
    ): AnalysisResult<Map<String, Any?>> = callMap("pcm_pic", newick, traits)

    /** Blomberg's K — 谱系信号 (Blomberg et al. 2003)
     *
     * @param newick         Newick 树
     * @param traits         Map<tipName, Double> 或 List<Double> (按叶节点顺序)
     * @param nPermutations  置换检验次数 (默认 999)
     */
    suspend fun pcmBlombergK(
        newick: String,
        traits: Any,
        nPermutations: Int = 999,
    ): AnalysisResult<Map<String, Any?>> = callMap("pcm_blomberg_k", newick, traits, nPermutations)

    /** SHE 分析 (S=种丰度, H=香农, E=均匀度) */
    suspend fun sheRun(abundances: List<List<Double>>): AnalysisResult<Map<String, Any?>> =
        callMap("she_run", abundances)

    /** 种多度分布拟合 (log-normal / geometric / broken-stick / log-series) */
    suspend fun abundanceModelsRun(abundances: List<Double>): AnalysisResult<Map<String, Any?>> =
        callMap("abundance_models_run", abundances)

    /** SIMPER (组间贡献物种识别) */
    suspend fun simperRun(
        values: List<List<Double>>,
        groups: List<Int>,
        variableNames: List<String>? = null,
        metric: String = "bray_curtis",
    ): AnalysisResult<Map<String, Any?>> = callMap("simper_run", values, groups, variableNames, metric)

    /** Lomb-Scargle 频谱分析 (真) */
    suspend fun spectralRun(
        times: List<Double>,
        values: List<Double>,
        nFrequencies: Int = 1000,
    ): AnalysisResult<Map<String, Any?>> = callMap("spectral_run", times, values, null, nFrequencies)

    /** Ripley K 函数 (空间点格局) */
    suspend fun ripleyKRun(
        coords: List<List<Double>>,
        nRValues: Int = 50,
        nSimulations: Int = 99,
    ): AnalysisResult<Map<String, Any?>> = callMap("ripley_k_run", coords, null, nRValues, nSimulations)

    /** 玫瑰图分箱 */
    suspend fun roseDiagramRun(
        anglesDeg: List<Double>,
        nBins: Int = 12,
    ): AnalysisResult<Map<String, Any?>> = callMap("rose_diagram_run", anglesDeg, nBins)

    /** 缺失值插补 */
    suspend fun imputeMissingRun(
        values: List<List<Double?>>,
        method: String = "knn",
        k: Int = 5,
    ): AnalysisResult<Map<String, Any?>> = callMap("impute_missing_run", values, method, k)

    /** 数据变换 (Hellinger / Z-score / Log / Sqrt / Wisconsin / Box-Cox) */
    suspend fun transformRun(
        values: List<List<Double>>,
        method: String = "hellinger",
    ): AnalysisResult<Map<String, Any?>> = callMap("transform_run", values, method)

    /** 数据切片 */
    suspend fun subsetDataRun(
        values: List<List<Double>>,
        rowIndices: List<Int>? = null,
        colIndices: List<Int>? = null,
    ): AnalysisResult<Map<String, Any?>> = callMap("subset_data_run", values, rowIndices, colIndices)

    /** 缺失值统计 */
    suspend fun missingSummaryRun(values: List<List<Double?>>): AnalysisResult<Map<String, Any?>> =
        callMap("missing_summary_run", values)

    // ---- private ------------------------------------------------------------

    private suspend fun callMap(
        funcName: String,
        vararg args: Any?,
    ): AnalysisResult<Map<String, Any?>> = call(funcName, *args) { it }

    /**
     * FBD (化石生灭过程) Gillespie 模拟。
     * 用户可在 MacroEvoScreen FbdTab 配 timeSpan/birthRate/deathRate/fossilRate/seed。
     */
    suspend fun fbdDemo(
        timeSpan: Double = 30.0,
        birthRate: Double = 0.8,
        deathRate: Double = 0.4,
        fossilRate: Double = 0.1,
        seed: Int = 42,
    ): AnalysisResult<Map<String, Any?>> = callMap("fbd_demo", timeSpan, birthRate, deathRate, fossilRate, seed)

    /** UPGMA 距离法建树 (用户提供 n×n 距离矩阵 + 标签) */
    suspend fun phyloDistanceUpgma(
        distanceMatrix: List<List<Double>>,
        labels: List<String>,
    ): AnalysisResult<Map<String, Any?>> = callMap("distance_upgma", distanceMatrix, labels)

    /** Neighbor-Joining 距离法建树 */
    suspend fun phyloNj(
        distanceMatrix: List<List<Double>>,
        labels: List<String>,
    ): AnalysisResult<Map<String, Any?>> = callMap("nj_run", distanceMatrix, labels)

    /** Newick 文本解析 (返回树形结构 + leaf 名) */
    suspend fun newickParse(text: String): AnalysisResult<Map<String, Any?>> = callMap("newick_parse", text)

    // ============================================================
    // v0.8.0 P2 补全 — 移植自桌面 Python 的算法 API
    // ============================================================

    /** DTW 动态时间规整 */
    suspend fun dtwRun(
        seq1: List<Double>,
        seq2: List<Double>,
        metric: String = "euclidean",
        window: Int? = null,
    ): AnalysisResult<Map<String, Any?>> = callMap("dtw_run", seq1, seq2, metric, window)

    /** 古环境重建 (CA/CCA) */
    suspend fun paleoenvRun(
        speciesMatrix: List<List<Double>>,
        envData: List<List<Double>>? = null,
        nComponents: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("paleoenv_run", speciesMatrix, envData, nComponents)

    /** Fitch 简约性算法 */
    suspend fun fitchParsimonyRun(
        newick: String,
        sequences: Map<String, String>,
    ): AnalysisResult<Map<String, Any?>> = callMap("fitch_parsimony_run", newick, sequences)

    /** 启发式搜索 (NNI/TBR) 建树 */
    suspend fun heuristicSearchRun(
        leafNames: List<String>,
        sequences: Map<String, String>,
        algorithm: String = "parsimony",
        maxIterations: Int = 200,
    ): AnalysisResult<Map<String, Any?>> = callMap("heuristic_search_run", leafNames, sequences, algorithm, maxIterations)

    /** 严格一致树 */
    suspend fun strictConsensusRun(
        newicks: List<String>,
    ): AnalysisResult<Map<String, Any?>> = callMap("strict_consensus_run", newicks)

    /** 多数一致树 */
    suspend fun majorityRuleConsensusRun(
        newicks: List<String>,
        threshold: Double = 0.5,
    ): AnalysisResult<Map<String, Any?>> = callMap("majority_rule_consensus_run", newicks, threshold)

    /** Kaplan-Meier 生存曲线 */
    suspend fun kaplanMeierRun(
        times: List<Double>,
        events: List<Int>,
    ): AnalysisResult<Map<String, Any?>> = callMap("kaplan_meier_run", times, events)

    /** Log-rank 检验 */
    suspend fun logRankTestRun(
        times1: List<Double>, events1: List<Int>,
        times2: List<Double>, events2: List<Int>,
    ): AnalysisResult<Map<String, Any?>> = callMap("log_rank_test_run", times1, events1, times2, events2)

    /** Cox 比例风险回归 */
    suspend fun coxPhRun(
        times: List<Double>,
        events: List<Int>,
        covariates: List<List<Double>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("cox_ph_run", times, events, covariates)

    /** 地层对比 */
    suspend fun stratigraphicCorrelationRun(
        sections: List<List<Double>>,
        tiePoints: List<List<Double>>? = null,
    ): AnalysisResult<Map<String, Any?>> = callMap("stratigraphic_correlation_run", sections, tiePoints)

    /** 生物地层学 Unitary Associations */
    suspend fun biostratUaRun(
        ranges: List<List<Double>>,
        nZones: Int = 4,
    ): AnalysisResult<Map<String, Any?>> = callMap("biostrat_ua_run", ranges, nZones)

    /** RASC 生物地层排序 */
    suspend fun biostratRascRun(
        ranges: List<List<Double>>,
        nZones: Int = 4,
    ): AnalysisResult<Map<String, Any?>> = callMap("biostrat_rasc_run", ranges, nZones)

    /** ARMA 时间序列预测 */
    suspend fun armaForecastRun(
        series: List<Double>,
        p: Int = 1,
        q: Int = 1,
        nForecast: Int = 10,
    ): AnalysisResult<Map<String, Any?>> = callMap("arma_forecast_run", series, p, q, nForecast)

    /** 3D GPA 形态学 */
    suspend fun gpa3dRun(
        configs3d: List<List<List<Double>>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("gpa3d_run", configs3d)

    /** 2D GPA 普氏分析 */
    suspend fun gpaRun2d(
        landmarks: List<List<List<Double>>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("gpa_run_2d", landmarks)

    /** 3D GPA 普氏分析 */
    suspend fun gpaRun3d(
        landmarks: List<List<List<Double>>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("gpa_run_3d", landmarks)

    /** 2D TPS 形变 */
    suspend fun tpsRun2d(
        sourceLandmarks: List<List<Double>>,
        targetLandmarks: List<List<Double>>,
        gridShape: Int = 20,
    ): AnalysisResult<Map<String, Any?>> = callMap("tps_run_2d", sourceLandmarks, targetLandmarks, gridShape)

    /** 层次聚类 (Ward/Average/Complete/Single) */
    suspend fun clusterRun(
        values: List<List<Double>>,
        method: String = "ward",
        metric: String = "euclidean",
        nClusters: Int = 2,
    ): AnalysisResult<Map<String, Any?>> = callMap("cluster_run", values, method, metric, nClusters)

    /** Pagel's λ 谱系信号 */
    suspend fun pagelLambdaRun(
        newick: String,
        traits: Any,
    ): AnalysisResult<Map<String, Any?>> = callMap("pagel_lambda_run", newick, traits)

    /** 2B-PLS 形态整合分析 */
    suspend fun twoblockPlsRun(
        blockA: List<List<Double>>,
        blockB: List<List<Double>>,
        nComponents: Int = 0,
    ): AnalysisResult<Map<String, Any?>> = callMap("twoblock_pls_run", blockA, blockB, nComponents)

    /** 3D TPS 变形 */
    suspend fun tps3dRun(
        sourceLandmarks: List<List<Double>>,
        targetLandmarks: List<List<Double>>,
    ): AnalysisResult<Map<String, Any?>> = callMap("tps3d_run", sourceLandmarks, targetLandmarks)

    private suspend fun <T> call(
        funcName: String,
        vararg args: Any?,
        mapper: (Map<String, Any?>) -> T,
    ): AnalysisResult<T> {
        // 输入校验: 防御性, 防止空数据/单样本/单组导致算法返回无意义结果
        // 任何 List 参数为空 → 返回 Failure
        for ((i, arg) in args.withIndex()) {
            if (arg is List<*>) {
                if (arg.isEmpty()) {
                    return AnalysisResult.Failure(
                        error = "${funcName} 第 ${i + 1} 个参数为空",
                        errorType = "EmptyInput",
                        traceback = "",
                    )
                }
                // 矩阵参数 (List<List<*>>) 行数 < 2 → 不足以做统计推断
                if (arg[0] is List<*> && arg.size < 2 && needsMultipleSamples(funcName)) {
                    return AnalysisResult.Failure(
                        error = "${funcName} 至少需要 2 个样本, 当前只有 ${arg.size}",
                        errorType = "InsufficientData",
                        traceback = "",
                    )
                }
            }
        }
        // 分组参数 (groups) 唯一值 < 2 → 无法做组间比较
        if (needsMultipleGroups(funcName)) {
            val groupsIdx = groupsArgIndex(funcName, args)
            if (groupsIdx >= 0) {
                @Suppress("UNCHECKED_CAST")
                val groups = (args[groupsIdx] as? List<Int>) ?: (args[groupsIdx] as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                if (groups != null && groups.distinct().size < 2) {
                    return AnalysisResult.Failure(
                        error = "${funcName} 至少需要 2 个组, 当前只有 ${groups.distinct().size}",
                        errorType = "InsufficientGroups",
                        traceback = "",
                    )
                }
            }
        }
        return when (val res = PaleoPython.callApi(funcName, *args)) {
            is ApiResult.Success -> AnalysisResult.Success(mapper(res.data))
            is ApiResult.Failure -> AnalysisResult.Failure(
                error = res.error,
                errorType = res.errorType,
                traceback = res.traceback,
            )
        }
    }

    /** 至少需要 2 个样本的算法 (矩阵输入做统计推断) */
    private fun needsMultipleSamples(funcName: String): Boolean = when (funcName) {
        "anosim_run", "permanova_run", "cca_run", "simper_run",
        "phylo_anova_run", "phylo_distance_upgma", "phylo_nj",
        "coniss_run", "biostrat_ua_run", "biostrat_rasc_run",
        "abundance_models_run", "she_run", "pca_run", "pcoa_run", "nmds_run",
        "twoblock_pls_run", "eigenshape_run", "relative_warps_run", "efa_run",
        "cluster_run", "spectral_run", "ripley_k_run",
        -> true
        else -> false
    }

    /** 需要多组输入的算法 (有 groups 参数且需 >= 2 组) */
    private fun needsMultipleGroups(funcName: String): Boolean = when (funcName) {
        "anosim_run", "permanova_run", "lda_run", "simper_run",
        "univariate_t_test", "univariate_anova", "univariate_kruskal",
        "phylo_anova_run",
        -> true
        else -> false
    }

    /** 返回 groups 参数在 args 中的索引; 没有则返回 -1 */
    private fun groupsArgIndex(funcName: String, args: Array<out Any?>): Int = when (funcName) {
        "anosim_run", "permanova_run", "simper_run" -> 1
        "lda_run" -> 1
        "univariate_t_test", "univariate_anova", "univariate_kruskal" -> 1
        "phylo_anova_run" -> 2
        else -> -1
    }
}

sealed class AnalysisResult<out T> {
    data class Success<T>(val data: T) : AnalysisResult<T>()
    data class Failure(
        val error: String,
        val errorType: String,
        val traceback: String = "",
        /** i18n key (e.g. "err_insufficient_data") — UI 层用这个在 strings.xml 查找本地化消息. */
        val i18nErrorKey: String? = null,
        /** 格式化 i18n 字符串模板的参数. */
        val errorArgs: List<Any?> = emptyList(),
    ) : AnalysisResult<Nothing>()

    val isOk: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    /**
     * 提取 Success.data, Failure 时返回 null
     *
     * 常用作: `val x = r.getOrNull() ?: defaultValue`
     */
    fun getOrNull(): T? = (this as? Success)?.data
}

inline fun <T, R> AnalysisResult<T>.map(transform: (T) -> R): AnalysisResult<R> = when (this) {
    is AnalysisResult.Success -> AnalysisResult.Success(transform(data))
    is AnalysisResult.Failure -> this
}
