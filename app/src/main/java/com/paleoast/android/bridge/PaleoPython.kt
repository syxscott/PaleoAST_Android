package com.paleoast.android.bridge

import com.paleoast.android.algorithms.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PaleoPython — v0.9.0+ Phase 1-4 全部算法 Kotlin 化完成
 *
 * 历史:
 *  - v0.7.x ~ v0.8.x: 通过 Chaquopy 调 Python 内核 (numpy/scipy/sklearn)
 *  - v0.9.0+: 弃 Chaquopy, 全部 80+ 算法 Kotlin 化 (Apache Commons Math + 自研)
 */
object PaleoPython {

    @Volatile
    private var kernelInitialized = false

    /** Phase 1-4 已实装的 API (Kotlin 实现) */
    private val implemented: Set<String> = setOf(
        // 基础
        "diversity_compute", "csv_load", "matrix_summary",
        "demo_iris", "missing_summary_run", "impute_missing_run",
        "transform_run", "subset_data_run",
        // 排序 / 降维
        "pca_run", "pcoa_run", "nmds_run",
        // 生态
        "rarefaction_compute", "beta_diversity", "null_model_cscore",
        "she_run", "abundance_models_run", "paleoenv_run", "dtw_run",
        // 系统发育 (parsers + tree)
        "newick_parse", "newick_load", "tps_parse",
        "nj_run", "distance_upgma", "fitch_parsimony_run",
        "heuristic_search_run", "strict_consensus_run", "majority_rule_consensus_run",
        // 系统发育 (compare)
        "pcm_pic", "pcm_blomberg_k", "pagel_lambda_run",
        "ancestral_states_run", "phylo_anova_run",
        // 生存 / 宏演化
        "kaplan_meier_run", "log_rank_test_run", "cox_ph_run",
        "cohort_survivorship", "diversity_dynamics", "extinction_confidence",
        "fbd", "fbd_demo", "spectral_demo", "spectral_run",
        // 形态计量 (2D)
        "gpa_run_2d", "tps_run_2d", "allometry_run", "efa_run",
        "evolution_rate_run", "relative_warps_run", "eigenshape_run",
        "twoblock_pls_run",
        // 形态计量 (3D)
        "gpa3d_run", "tps3d_run",
        // 多元统计
        "anosim_run", "permanova_run", "simper_run",
        "cca_run", "lda_run",
        // 单变量
        "univariate_summary", "univariate_normality", "univariate_t_test",
        "univariate_anova", "univariate_kruskal",
        // 地层
        "coniss_run", "biostrat_ua_run", "biostrat_rasc_run",
        "arma_forecast_run", "markov_run",
        "stratigraphic_correlation_run", "circular_mean", "isotope_series",
        // 空间
        "ripley_k_run", "rose_diagram_run",
        // 聚类 + 导出 (v0.9.2 补完)
        "cluster_run", "export_csv", "export_pca_png", "export_report_html",
        // 3D GPA 别名 (Python 同时有 gpa3d_run 和 gpa_run_3d)
        "gpa_run_3d",
    )

    @Synchronized
    fun initKernel() { if (kernelInitialized) return; kernelInitialized = true }
    @Synchronized
    fun init() { initKernel() }
    fun ping(): String? = "kotlin-core-v0.9.0"
    fun kernelInfo(): Map<String, Any?> = mapOf(
        "ok" to true, "kernel" to "kotlin-core", "version" to "0.9.0",
        "pythonVersion" to "n/a (Kotlin 重构)",
        "numpyVersion" to "n/a", "scipyVersion" to "n/a", "sklearnVersion" to "n/a",
        "implementedApis" to implemented.toList(),
        "pendingApis" to TOTAL_PALEOAST_APIS - implemented.size,
    )

    suspend fun callApi(funcName: String, vararg args: Any?): ApiResult = withContext(Dispatchers.IO) {
        try {
            val r: ApiResult = when (funcName) {
                // 基础
                "diversity_compute" -> dispatchDiversity(args)
                "csv_load" -> dispatchCsvLoad(args)
                "matrix_summary" -> dispatchMatrixSummary(args)
                "demo_iris" -> dispatchDemoIris()
                "missing_summary_run" -> dispatchMissingSummary(args)
                "impute_missing_run" -> dispatchImpute(args)
                "transform_run" -> dispatchTransform(args)
                "subset_data_run" -> dispatchSubset(args)
                // 排序
                "pca_run" -> dispatchPca(args)
                "pcoa_run" -> dispatchPcoa(args)
                "nmds_run" -> dispatchNmds(args)
                // 生态
                "rarefaction_compute" -> dispatchRarefaction(args)
                "beta_diversity" -> dispatchBetaDiv(args)
                "null_model_cscore" -> dispatchNullModel(args)
                "she_run" -> dispatchShe(args)
                "abundance_models_run" -> dispatchAbundanceModels(args)
                "paleoenv_run" -> dispatchPaleoenv(args)
                "dtw_run" -> dispatchDtw(args)
                // 系统发育
                "newick_parse" -> dispatchNewickParse(args)
                "newick_load" -> dispatchNewickLoad(args)
                "tps_parse" -> dispatchTpsParse(args)
                "nj_run" -> dispatchNj(args)
                "distance_upgma" -> dispatchUpgma(args)
                "fitch_parsimony_run" -> dispatchFitch(args)
                "heuristic_search_run" -> dispatchHeuristic(args)
                "strict_consensus_run" -> dispatchStrictConsensus(args)
                "majority_rule_consensus_run" -> dispatchMajorityConsensus(args)
                "pcm_pic" -> dispatchPic(args)
                "pcm_blomberg_k" -> dispatchBlombergK(args)
                "pagel_lambda_run" -> dispatchPagelLambda(args)
                "ancestral_states_run" -> dispatchAncestral(args)
                "phylo_anova_run" -> dispatchPhyloAnova(args)
                // 生存
                "kaplan_meier_run" -> dispatchKaplanMeier(args)
                "log_rank_test_run" -> dispatchLogRank(args)
                "cox_ph_run" -> dispatchCoxPh(args)
                "cohort_survivorship" -> dispatchCohort(args)
                "diversity_dynamics" -> dispatchDiversityDynamics(args)
                "extinction_confidence" -> dispatchExtinction(args)
                "fbd" -> dispatchFbd(args)
                "fbd_demo" -> dispatchFbdDemo()
                "spectral_demo" -> dispatchSpectralDemo()
                "spectral_run" -> dispatchSpectral(args)
                // 形态
                "gpa_run_2d" -> dispatchGpa2D(args)
                "tps_run_2d" -> dispatchTps2D(args)
                "allometry_run" -> dispatchAllometry(args)
                "efa_run" -> dispatchEfa(args)
                "evolution_rate_run" -> dispatchEvolutionRate(args)
                "relative_warps_run" -> dispatchRelativeWarps(args)
                "eigenshape_run" -> dispatchEigenshape(args)
                "twoblock_pls_run" -> dispatchTwoBlockPls(args)
                "gpa3d_run" -> dispatchGpa3D(args)
                "tps3d_run" -> dispatchTps3D(args)
                // 多元
                "anosim_run" -> dispatchAnosim(args)
                "permanova_run" -> dispatchPermanova(args)
                "simper_run" -> dispatchSimper(args)
                "cca_run" -> dispatchCca(args)
                "lda_run" -> dispatchLda(args)
                // 单变量
                "univariate_summary" -> dispatchUnivariate(args)
                "univariate_normality" -> dispatchNormality(args)
                "univariate_t_test" -> dispatchTTest(args)
                "univariate_anova" -> dispatchAnova(args)
                "univariate_kruskal" -> dispatchKruskal(args)
                // 地层
                "coniss_run" -> dispatchConiss(args)
                "biostrat_ua_run" -> dispatchBiostratUa(args)
                "biostrat_rasc_run" -> dispatchBiostratRasc(args)
                "arma_forecast_run" -> dispatchArma(args)
                "markov_run" -> dispatchMarkov(args)
                "stratigraphic_correlation_run" -> dispatchStratCorr(args)
                "circular_mean" -> dispatchCircularMean(args)
                "isotope_series" -> dispatchIsotope(args)
                // 空间
                "ripley_k_run" -> dispatchRipleyK(args)
                "rose_diagram_run" -> dispatchRose(args)
                // 聚类 + 导出 (v0.9.2 补完)
                "cluster_run" -> dispatchCluster(args)
                "export_csv" -> dispatchExportCsv(args)
                "export_pca_png" -> dispatchExportPcaPng(args)
                "export_report_html" -> dispatchExportReportHtml(args)
                // 3D GPA 别名
                "gpa_run_3d" -> dispatchGpa3D(args)
                else -> notImplemented(funcName)
            }
            r
        } catch (c: kotlinx.coroutines.CancellationException) {
            // P1.6.3 fix: 协程取消必须向上传播, 不能吞 (破坏结构化并发契约).
            // PhyloPicIcon.kt 等已显式 re-throw, 这里也要 re-throw 让 withContext 正确取消.
            throw c
        } catch (t: Throwable) {
            ApiResult.Failure(error = t.message ?: t.javaClass.simpleName,
                errorType = t.javaClass.simpleName, traceback = "")
        }
    }

    private fun notImplemented(funcName: String) = ApiResult.Failure(
        error = "$funcName 尚未 Kotlin 化 (Phase 进度: ${implemented.size}/$TOTAL_PALEOAST_APIS)",
        errorType = "NotImplemented", traceback = ""
    )

    fun getVersion(): String = "0.9.0-kotlin-core"

    // ---- 类型转换工具 (v0.9.0 弃 Chaquopy 后保留, 防御性: 历史 PyObject / Java Map 转 Kotlin) ----
    /**
     * 把任意 Java/Chaquopy 值转成 Kotlin 干净类型.
     *  v0.9.0+ 实际不调 (dispatcher 直接拿 Kotlin 算法结果), 但保留作为
     *  公共转换工具, 也给 BridgeConversionTest 一个稳定测试目标.
     *  关键不变量:
     *   - Boolean 不能被吞成 "true" 字符串
     *   - Number 必须保留 is Number 关系 (Int/Long/Double 都行)
     *   - null 必须保留
     *   - Map<*,*> → Map<String, Any?> 键强制 toString
     *   - List<*> 递归
     */
    @JvmStatic
    fun toKotlinValue(v: Any?): Any? = when (v) {
        null -> null
        is Boolean, is Number, is String, is Char -> v
        is Map<*, *> -> toKotlinMap(v)
        is List<*> -> v.map { toKotlinValue(it) }
        is Array<*> -> v.map { toKotlinValue(it) }
        is IntArray -> v.map { toKotlinValue(it) }
        is LongArray -> v.map { toKotlinValue(it) }
        is DoubleArray -> v.map { toKotlinValue(it) }
        is FloatArray -> v.map { toKotlinValue(it) }
        else -> v.toString()
    }

    @JvmStatic
    fun toKotlinMap(m: Map<*, *>): Map<String, Any?> = m.entries
        .associate { (k, v) -> (k?.toString() ?: "__null_key__") to toKotlinValue(v) }

    // ---- arg helpers ----
    private fun toDoubleList(arg: Any?, name: String): List<Double> {
        val raw = arg as? List<Any?> ?: error("$name must be List<Double>")
        return raw.map { (it as? Number)?.toDouble() ?: error("$name element must be number") }
    }
    private fun toDoubleMatrix(arg: Any?, name: String): List<List<Double>> {
        val raw = arg as? List<Any?> ?: error("$name must be List<List<Double>>")
        return raw.map { row ->
            (row as? List<Any?> ?: error("$name row must be List<Double>")).map {
                (it as? Number)?.toDouble() ?: error("$name element must be number")
            }
        }
    }
    private fun toStringList(arg: Any?, name: String, default: List<String> = emptyList()): List<String> {
        if (arg == null) return default
        val raw = arg as? List<Any?> ?: error("$name must be List<String>")
        return raw.map { it?.toString() ?: "" }
    }
    private fun toIntList(arg: Any?, name: String): List<Int> {
        val raw = arg as? List<Any?> ?: error("$name must be List<Int>")
        return raw.map { (it as? Number)?.toInt() ?: error("$name element must be int") }
    }
    private fun toString(arg: Any?, name: String, default: String? = null): String {
        if (arg == null) {
            if (default != null) return default
            error("$name must be String")
        }
        return arg.toString()
    }

    // ---- dispatchers ----
    private fun dispatchDiversity(args: Array<out Any?>) = Diversity.compute(toDoubleList(args[0], "abundances"), (args.getOrNull(1) as? String) ?: "Sample").toApiResult { it.toMap() }
    private fun dispatchCsvLoad(args: Array<out Any?>) = CsvLoader.load(
            (args[0] as? String) ?: error("path"),
            (args.getOrNull(1) as? String) ?: ",",
            (args.getOrNull(2) as? Boolean) ?: true,
            (args.getOrNull(3) as? Boolean) ?: false,
            (args.getOrNull(4) as? String) ?: ""
        ).toApiResult { it.toMap() }
    private fun dispatchMatrixSummary(args: Array<out Any?>): ApiResult {
        val data = args.getOrNull(0) ?: return ApiResult.Failure("data is required", "IllegalArgument", "")
        return ApiResult.Success(matrixSummaryMap(toDoubleMatrix(data, "data")))
    }
    private fun matrixSummaryMap(data: List<List<Double>>): Map<String, Any?> {
        if (data.isEmpty()) return mapOf("n_rows" to 0, "n_cols" to 0, "total_cells" to 0,
            "nan_count" to 0, "min" to Double.NaN, "max" to Double.NaN, "mean" to Double.NaN, "std" to 0.0)
        val flat = data.flatten()
        val finite = flat.filter { !it.isNaN() && !it.isInfinite() }
        val nanCount = flat.size - finite.size
        val mean = if (finite.isEmpty()) Double.NaN else finite.average()
        val variance = if (finite.size < 2) 0.0 else finite.sumOf { (it - mean).let { d -> d * d } } / (finite.size - 1)
        return mapOf("n_rows" to data.size, "n_cols" to data[0].size,
            "total_cells" to flat.size, "nan_count" to nanCount,
            "min" to (finite.minOrNull() ?: Double.NaN), "max" to (finite.maxOrNull() ?: Double.NaN),
            "mean" to mean, "std" to kotlin.math.sqrt(variance))
    }
    private fun dispatchDemoIris() = DemoIris.load().toApiResult { it.toMap() }
    private fun dispatchMissingSummary(args: Array<out Any?>) = MissingSummary.run(toDoubleMatrix(args[0], "data"), toStringList(args.getOrNull(1), "names")).toApiResult { it.toMap() }
    private fun dispatchImpute(args: Array<out Any?>) = ImputeMissing.run(toDoubleMatrix(args[0], "data"), (args.getOrNull(1) as? String) ?: "mean").toApiResult { it.toMap() }
    private fun dispatchTransform(args: Array<out Any?>) = Transform.run(toDoubleMatrix(args[0], "data"), (args.getOrNull(1) as? String) ?: "zscore").toApiResult { it.toMap() }
    private fun dispatchSubset(args: Array<out Any?>) = SubsetData.run(
            toDoubleMatrix(args[0], "data"),
            toIntList(args.getOrNull(1), "rows"),
            toIntList(args.getOrNull(2), "cols")
        ).toApiResult { it.toMap() }

    private fun dispatchPca(args: Array<out Any?>) = Pca.run(
        toDoubleMatrix(args[0], "data"),
        (args.getOrNull(1) as? Number)?.toInt() ?: 2,
        (args.getOrNull(2) as? Boolean) ?: true
    ).toApiResult { it.toMap() }
    private fun dispatchPcoa(args: Array<out Any?>) = Pcoa.run(
        toDoubleMatrix(args[0], "dist"),
        toStringList(args.getOrNull(1), "labels"),
        (args.getOrNull(2) as? Number)?.toInt() ?: 2
    ).toApiResult { it.toMap() }
    private fun dispatchNmds(args: Array<out Any?>) = Nmds.run(
        distanceMatrix = toDoubleMatrix(args[0], "dist"),
        nDimensions = (args.getOrNull(1) as? Number)?.toInt() ?: 2,
        maxIterations = (args.getOrNull(2) as? Number)?.toInt() ?: 100,
        stressFormula = (args.getOrNull(3) as? String) ?: "raw_stress",
        nRestarts = (args.getOrNull(4) as? Number)?.toInt() ?: 1,
    ).toApiResult { it.toMap() }

    private fun dispatchRarefaction(args: Array<out Any?>) = Rarefaction.compute(toDoubleList(args[0], "abundances"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 20).toApiResult { it.toMap() }
    private fun dispatchBetaDiv(args: Array<out Any?>) = BetaDiversity.compute(toDoubleMatrix(args[0], "data"),
            toStringList(args.getOrNull(1), "labels"),
            (args.getOrNull(2) as? String) ?: "bray_curtis").toApiResult { it.toMap() }
    private fun dispatchNullModel(args: Array<out Any?>): ApiResult {
        val matrix: List<List<Int>> = try {
            (args.getOrNull(0) as? List<List<Int>>)
                ?: (args.getOrNull(0) as? List<Any?>)?.mapNotNull { (it as? List<Any?>)?.mapNotNull { v -> (v as? Number)?.toInt() } }
                ?: return ApiResult.Failure("matrix must be List<List<Int>>", "ClassCastException", "")
        } catch (e: ClassCastException) {
            return ApiResult.Failure("matrix must be List<List<Int>>: ${e.message}", "ClassCastException", "")
        }
        return NullModelCscore.run(matrix, (args.getOrNull(1) as? Number)?.toInt() ?: 999).toApiResult { it.toMap() }
    }
    private fun dispatchShe(args: Array<out Any?>) = She.run(toDoubleList(args[0], "abundances")).toApiResult { it.toMap() }
    private fun dispatchAbundanceModels(args: Array<out Any?>) = AbundanceModels.run(toDoubleList(args[0], "abundances")).toApiResult { it.toMap() }
    private fun dispatchPaleoenv(args: Array<out Any?>) = Paleoenv.run(toDoubleList(args[0], "fossil"), toDoubleMatrix(args[1], "modern")).toApiResult { it.toMap() }
    private fun dispatchDtw(args: Array<out Any?>) = Dtw.run(toDoubleList(args[0], "a"), toDoubleList(args[1], "b")).toApiResult { it.toMap() }

    private fun dispatchNewickParse(args: Array<out Any?>) = Newick.parse(
        (args[0] as? String) ?: ""
    ).let { trees -> ApiResult.Success(NewickParseResult(trees, 0, emptyList()).toMap()) }
    private fun dispatchNewickLoad(args: Array<out Any?>) = NewickFile.load((args[0] as? String) ?: error("path")).toApiResult { it.toMap() }
    private fun dispatchTpsParse(args: Array<out Any?>) = TpsParser.parse((args[0] as? String) ?: error("path")).toApiResult { it.toMap() }
    private fun dispatchNj(args: Array<out Any?>) = TreeBuilders.neighborJoining(
        toDoubleMatrix(args[0], "dist"), toStringList(args[1], "labels")
    ).toApiResult { it.toMap() }
    private fun dispatchUpgma(args: Array<out Any?>) = TreeBuilders.upgma(
        toDoubleMatrix(args[0], "dist"), toStringList(args[1], "labels")
    ).toApiResult { it.toMap() }
    private fun dispatchFitch(args: Array<out Any?>) = Fitch.run(parseNewickString((args[0] as? String) ?: ""), toStringList(args[1], "alignment")).toApiResult { it.toMap() }
    private fun dispatchHeuristic(args: Array<out Any?>) = HeuristicSearch.run(parseNewickString((args[0] as? String) ?: ""), toStringList(args[1], "alignment")).toApiResult { it.toMap() }
    private fun dispatchStrictConsensus(args: Array<out Any?>) = StrictConsensus.run(parseNewickStrings((args[0] as? List<*>) ?: emptyList<Any>())).toApiResult { it.toMap() }
    private fun dispatchMajorityConsensus(args: Array<out Any?>) = MajorityConsensus.run(parseNewickStrings((args[0] as? List<*>) ?: emptyList<Any>()),
            (args.getOrNull(1) as? Number)?.toDouble() ?: 0.5).toApiResult { it.toMap() }
    private fun dispatchPic(args: Array<out Any?>) = Pic.compute(parseNewickString((args[0] as? String) ?: ""), toDoubleList(args[1], "traits")).toApiResult { it.toMap() }
    private fun dispatchBlombergK(args: Array<out Any?>) = BlombergK.compute(parseNewickString((args[0] as? String) ?: ""), toDoubleList(args[1], "traits"),
            (args.getOrNull(2) as? Number)?.toInt() ?: 999).toApiResult { it.toMap() }
    private fun dispatchPagelLambda(args: Array<out Any?>) = PagelLambda.compute(parseNewickString((args[0] as? String) ?: ""), toDoubleList(args[1], "traits")).toApiResult { it.toMap() }
    private fun dispatchAncestral(args: Array<out Any?>) = AncestralStates.run(parseNewickString((args[0] as? String) ?: ""), toDoubleList(args[1], "traits")).toApiResult { it.toMap() }
    private fun dispatchPhyloAnova(args: Array<out Any?>) = PhyloAnova.run(parseNewickString((args[0] as? String) ?: ""), toDoubleList(args[1], "traits"),
            toStringList(args[2], "groups")).toApiResult { it.toMap() }

    private fun dispatchKaplanMeier(args: Array<out Any?>) = KaplanMeier.compute(
        toDoubleList(args[0], "durations"), toIntList(args[1], "events")
    ).toApiResult { it.toMap() }
    private fun dispatchLogRank(args: Array<out Any?>) = LogRank.test(
        toDoubleList(args[0], "durations"), toIntList(args[1], "events"), toStringList(args[2], "groups")
    ).toApiResult { it.toMap() }
    private fun dispatchCoxPh(args: Array<out Any?>) = CoxPh.fit(
        toDoubleList(args[0], "durations"),
        toIntList(args[1], "events"),
        toDoubleMatrix(args[2], "covariates")
    ).toApiResult { it.toMap() }
    private fun dispatchCohort(args: Array<out Any?>) = CohortSurvivorship.compute(toDoubleList(args[0], "ages"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 10).toApiResult { it.toMap() }
    private fun dispatchDiversityDynamics(args: Array<out Any?>) = DiversityDynamics.run(toDoubleList(args[0], "times"), toDoubleList(args[1], "diversity"),
            (args.getOrNull(2) as? String) ?: "logistic").toApiResult { it.toMap() }
    private fun dispatchExtinction(args: Array<out Any?>) = ExtinctionConfidence.run(toDoubleList(args[0], "occurrences")).toApiResult { it.toMap() }
    private fun dispatchFbd(args: Array<out Any?>) = Fbd.run(toDoubleList(args[0], "occurrences"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 50).toApiResult { it.toMap() }
    private fun dispatchFbdDemo() = Fbd.run(listOf(1.0, 5.0, 10.0, 20.0, 50.0, 100.0)).toApiResult { it.toMap() }
    private fun dispatchSpectral(args: Array<out Any?>) = Spectral.run(toDoubleList(args[0], "series"),
            (args.getOrNull(1) as? Number)?.toDouble() ?: 1.0).toApiResult { it.toMap() }
    private fun dispatchSpectralDemo() = Spectral.run(listOf(1.0, 2.0, 1.5, 0.8, 1.2, 2.1, 1.7, 0.9, 1.1, 2.0)).toApiResult { it.toMap() }

    private fun dispatchGpa2D(args: Array<out Any?>) = Gpa2D.run(
        toDoubleMatrix(args[0], "landmarks")
    ).toApiResult { it.toMap() }
    private fun dispatchTps2D(args: Array<out Any?>) = Tps2D.fit(
        toDoubleMatrix(args[0], "source"), toDoubleMatrix(args[1], "target"),
        if (args.size > 2) toDoubleMatrix(args[2], "query") else emptyList()
    ).toApiResult { it.toMap() }
    private fun dispatchAllometry(args: Array<out Any?>) = Allometry.run(toDoubleList(args[0], "x"), toDoubleList(args[1], "y")).toApiResult { it.toMap() }
    private fun dispatchEfa(args: Array<out Any?>) = Efa.run(toDoubleMatrix(args[0], "data"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 2).toApiResult { it.toMap() }
    private fun dispatchEvolutionRate(args: Array<out Any?>) = EvolutionRate.run(toDoubleList(args[0], "t1"), toDoubleList(args[1], "t2")).toApiResult { it.toMap() }
    private fun dispatchRelativeWarps(args: Array<out Any?>) = RelativeWarps.run(
        toDoubleMatrix(args[0], "landmarks"),
        (args.getOrNull(1) as? Number)?.toInt() ?: 2
    ).toApiResult { it.toMap() }
    private fun dispatchEigenshape(args: Array<out Any?>): ApiResult {
        val raw = args.getOrNull(0) as? List<Any?>
            ?: return ApiResult.Failure("eigenshape requires List<List<Pair>>, got null", "ClassCastException", "")
        return try {
            val outlines = raw.mapNotNull { (it as? List<Any?>)?.mapNotNull { v ->
                val pair = v as? List<Any?>
                val x = pair?.getOrNull(0) as? Number
                val y = pair?.getOrNull(1) as? Number
                if (x != null && y != null) x.toDouble() to y.toDouble() else null
            } }
            Eigenshape.run(outlines).toApiResult { it.toMap() }
        } catch (e: Throwable) {
            ApiResult.Failure("eigenshape: ${e.message}", e.javaClass.simpleName, "")
        }
    }
    private fun dispatchTwoBlockPls(args: Array<out Any?>) = TwoBlockPls.run(toDoubleMatrix(args[0], "x"), toDoubleMatrix(args[1], "y")).toApiResult { it.toMap() }
    private fun dispatchGpa3D(args: Array<out Any?>) = Gpa3D.run(toDoubleMatrix(args[0], "configs3d")).toApiResult { it.toMap() }
    private fun dispatchTps3D(args: Array<out Any?>) = Tps3D.fit(toDoubleMatrix(args[0], "source"), toDoubleMatrix(args[1], "target"),
            if (args.size > 2) toDoubleMatrix(args[2], "query") else emptyList()).toApiResult { it.toMap() }

    private fun dispatchAnosim(args: Array<out Any?>) = Anosim.test(toDoubleMatrix(args[0], "dist"), toStringList(args[1], "groups")).toApiResult { it.toMap() }
    private fun dispatchPermanova(args: Array<out Any?>) = Permanova.test(toDoubleMatrix(args[0], "dist"), toStringList(args[1], "groups")).toApiResult { it.toMap() }
    private fun dispatchSimper(args: Array<out Any?>) = Simper.compute(toDoubleMatrix(args[0], "data"), toStringList(args[1], "groups"),
            toStringList(args.getOrNull(2), "species")).toApiResult { it.toMap() }
    private fun dispatchCca(args: Array<out Any?>) = Cca.run(toDoubleMatrix(args[0], "x"), toDoubleMatrix(args[1], "y"),
            (args.getOrNull(2) as? Number)?.toInt() ?: 2).toApiResult { it.toMap() }
    private fun dispatchLda(args: Array<out Any?>) = Lda.run(toDoubleMatrix(args[0], "x"), toStringList(args[1], "groups"),
            (args.getOrNull(2) as? Number)?.toInt() ?: 2).toApiResult { it.toMap() }

    private fun dispatchUnivariate(args: Array<out Any?>) = Univariate.summary(
        toDoubleMatrix(args[0], "data"),
        toStringList(args.getOrNull(1), "cols")
    ).toApiResult { it.toMap() }

    /**
     * UI 层调的是 `(整张表, 分组标签, 列号)`（见 AnalysisRepository.univariate*），
     * 而单序列算法要的是几列数值。此前分发器直接 `toDoubleList(args[0])`，
     * 矩阵的第一个元素是行 List 而不是 Number，转换即刻报错 —— t 检验 / ANOVA /
     * Kruskal / 正态性四个入口从 UI 走全部失败。这里按列 + 分组切开，同时保留
     * 直接传数值序列的旧调用方式。
     */
    private fun isMatrixArg(arg: Any?): Boolean =
        (arg as? List<*>)?.firstOrNull() is List<*>

    private fun matrixColumn(matrix: List<List<Double>>, column: Int): List<Double> {
        require(column >= 0) { "column must be >= 0, got $column" }
        require(matrix.all { it.size > column }) { "column $column is out of range for the data" }
        return matrix.map { it[column] }
    }

    /** 按分组标签切分某一列；组的顺序取标签首次出现的顺序。 */
    private fun groupedColumn(
        matrix: List<List<Double>>,
        groups: List<Int>,
        column: Int,
    ): List<List<Double>> {
        require(groups.size == matrix.size) { "groups size ${groups.size} != rows ${matrix.size}" }
        val values = matrixColumn(matrix, column)
        return groups.distinct().map { g -> values.filterIndexed { i, _ -> groups[i] == g } }
    }

    private fun matrixGroups(args: Array<out Any?>, matrix: List<List<Double>>): List<List<Double>> {
        val groups = toIntList(args.getOrNull(1), "groups")
        val column = (args.getOrNull(2) as? Number)?.toInt() ?: 0
        return groupedColumn(matrix, groups, column)
    }

    private fun dispatchNormality(args: Array<out Any?>): ApiResult {
        val first = args.getOrNull(0)
        if (isMatrixArg(first)) {
            val matrix = toDoubleMatrix(first, "data")
            val column = (args.getOrNull(1) as? Number)?.toInt() ?: 0
            return Normality.test(matrixColumn(matrix, column)).toApiResult { it.toMap() }
        }
        return Normality.test(toDoubleList(first, "values")).toApiResult { it.toMap() }
    }

    private fun dispatchTTest(args: Array<out Any?>): ApiResult {
        val first = args.getOrNull(0)
        if (isMatrixArg(first)) {
            val split = matrixGroups(args, toDoubleMatrix(first, "data"))
            require(split.size == 2) { "welch t-test needs exactly 2 groups, got ${split.size}" }
            return TTest.welch(split[0], split[1]).toApiResult { it.toMap() }
        }
        return TTest.welch(
            toDoubleList(first, "x"),
            toDoubleList(args.getOrNull(1), "y")
        ).toApiResult { it.toMap() }
    }

    private fun dispatchAnova(args: Array<out Any?>): ApiResult {
        val first = args.getOrNull(0)
        if (isMatrixArg(first)) {
            return Anova.oneway(matrixGroups(args, toDoubleMatrix(first, "data"))).toApiResult { it.toMap() }
        }
        return Anova.oneway((first as List<Any?>).map { toDoubleList(it, "g") }).toApiResult { it.toMap() }
    }

    private fun dispatchKruskal(args: Array<out Any?>): ApiResult {
        val first = args.getOrNull(0)
        if (isMatrixArg(first)) {
            return Kruskal.test(matrixGroups(args, toDoubleMatrix(first, "data"))).toApiResult { it.toMap() }
        }
        return Kruskal.test((first as List<Any?>).map { toDoubleList(it, "g") }).toApiResult { it.toMap() }
    }

    private fun dispatchConiss(args: Array<out Any?>) = Coniss.run(toDoubleMatrix(args[0], "data"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 2).toApiResult { it.toMap() }
    private fun dispatchBiostratUa(args: Array<out Any?>): ApiResult {
        val m = args.getOrNull(0) as? Map<*, *>
            ?: return ApiResult.Failure("biostrat_ua requires Map<String, List<Number>>", "ClassCastException", "")
        return try {
            val converted: Map<String, List<Double>> = m.entries.associate { (k, v) ->
                (k?.toString() ?: "") to ((v as? List<Any?>)?.map { (it as? Number)?.toDouble() ?: 0.0 } ?: emptyList())
            }
            Biostrat.ua(converted).toApiResult { it.toMap() }
        } catch (e: Throwable) {
            ApiResult.Failure("biostrat_ua: ${e.message}", e.javaClass.simpleName, "")
        }
    }
    private fun dispatchBiostratRasc(args: Array<out Any?>): ApiResult {
        val m = args.getOrNull(0) as? Map<*, *>
            ?: return ApiResult.Failure("biostrat_rasc requires Map<String, List<Number>>", "ClassCastException", "")
        return try {
            val converted: Map<String, List<Double>> = m.entries.associate { (k, v) ->
                (k?.toString() ?: "") to ((v as? List<Any?>)?.map { (it as? Number)?.toDouble() ?: 0.0 } ?: emptyList())
            }
            Biostrat.rasc(converted).toApiResult { it.toMap() }
        } catch (e: Throwable) {
            ApiResult.Failure("biostrat_rasc: ${e.message}", e.javaClass.simpleName, "")
        }
    }
    private fun dispatchArma(args: Array<out Any?>) = Arma.run(toDoubleList(args[0], "series"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 2,
            (args.getOrNull(2) as? Number)?.toInt() ?: 5).toApiResult { it.toMap() }
    private fun dispatchMarkov(args: Array<out Any?>) = Markov.run(toStringList(args[0], "sequence")).toApiResult { it.toMap() }
    private fun dispatchStratCorr(args: Array<out Any?>) = StratCorrelation.run(toDoubleList(args[0], "a"), toDoubleList(args[1], "b")).toApiResult { it.toMap() }
    private fun dispatchCircularMean(args: Array<out Any?>) = CircularMean.run(toDoubleList(args[0], "angles")).toApiResult { it.toMap() }
    private fun dispatchIsotope(args: Array<out Any?>) = IsotopeSeries.run(toDoubleList(args[0], "times"), toDoubleList(args[1], "values")).toApiResult { it.toMap() }
    private fun dispatchRipleyK(args: Array<out Any?>): ApiResult {
        val pointsRaw = args.getOrNull(0) as? List<Any?>
            ?: return ApiResult.Failure("ripley_k requires points: List<List<Number>>", "IllegalArgument", "")
        val points = pointsRaw.mapNotNull { (it as? List<Any?>)?.let { pt ->
            val x = pt.getOrNull(0) as? Number; val y = pt.getOrNull(1) as? Number
            if (x != null && y != null) x.toDouble() to y.toDouble() else null
        } }
        return RipleyK.run(points, toDoubleList(args.getOrNull(1), "radii")).toApiResult { it.toMap() }
    }
    private fun dispatchRose(args: Array<out Any?>) = RoseDiagram.run(toDoubleList(args[0], "angles"),
            (args.getOrNull(1) as? Number)?.toInt() ?: 16).toApiResult { it.toMap() }

    // ---- 聚类 (v0.9.2 补完) ----
    private fun dispatchCluster(args: Array<out Any?>) = Clustering.run(
        toDoubleMatrix(args[0], "values"),
        toString(args.getOrNull(1), "method", "ward"),
        toString(args.getOrNull(2), "metric", "euclidean"),
        (args.getOrNull(3) as? Number)?.toInt() ?: 2,
    ).toApiResult { it.toMap() }

    // ---- 导出 (v0.9.2 补完, Android Canvas 替代 matplotlib) ----
    private fun dispatchExportCsv(args: Array<out Any?>) = ApiResult.Success(
        Exporters.exportCsv(
            toDoubleMatrix(args[0], "values"),
            toStringList(args.getOrNull(1), "col_labels"),
            toStringList(args.getOrNull(2), "row_labels"),
            toString(args[3], "output_path"),
        )
    )
    private fun dispatchExportPcaPng(args: Array<out Any?>) = ApiResult.Success(
        Exporters.exportPcaPng(
            toDoubleMatrix(args[0], "scores"),
            toString(args[1], "output_path"),
            toString(args.getOrNull(2), "title", "PCA"),
        )
    )
    private fun dispatchExportReportHtml(args: Array<out Any?>) = ApiResult.Success(
        Exporters.exportReportHtml(
            toString(args.getOrNull(0), "output_path", ""),
            toString(args.getOrNull(1), "title", "PaleoAST Analysis Report"),
            @Suppress("UNCHECKED_CAST")
            (args.getOrNull(2) as? List<Map<String, Any?>>),
        )
    )

    // ---- helpers ----
    private fun parseNewickString(s: String): NewickNode {
        return Newick.parse(s).firstOrNull() ?: error("Empty Newick string")
    }
    private fun parseNewickStrings(list: List<*>): List<NewickNode> {
        return list.map { parseNewickString(it.toString()) }
    }
}

/** paleoast_api.py 中的总 API 数 (v0.8.0 baseline) */
const val TOTAL_PALEOAST_APIS = 88

sealed class ApiResult {
    data class Success(val data: Map<String, Any?>) : ApiResult()
    data class Failure(
        val error: String,
        val errorType: String,
        val traceback: String,
        /** i18n key (e.g. "err_insufficient_data") — UI 层用这个在 strings.xml 查找本地化消息. */
        val i18nErrorKey: String? = null,
        /** 格式化 i18n 字符串模板的参数 (顺序匹配 i18nErrorKey 模板的占位符). */
        val errorArgs: List<Any?> = emptyList(),
    ) : ApiResult()
    val isOk: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure
}
