package com.paleoast.android.bridge

import com.chaquo.python.PyObject
import com.chaquo.python.Python
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PaleoPython — Kotlin 端访问 Chaquopy 嵌入式 Python 内核的统一入口
 *
 * 用法:
 *   PaleoPython.initKernel()                                 // 启动时只 init Python, 不 import 任何模块
 *   val res = PaleoPython.callApi("pca_run", data, 2)        // 调任何 API (此时才 import paleoast_api)
 *
 * v0.7.2+ 优化: lazy import
 *  - 之前 init() 直接 getModule("paleoast.paleoast_api") 会触发
 *    整个 chain: paleoast_api → numpy → scipy → sklearn (~500-1000ms cold import)
 *  - 现在 initKernel() 只 Python.getInstance(), 不 import 任何
 *  - 第一次 callApi 时才 getModule, 触发 lazy import
 *  - 配合 startup-profile.txt, 启动时间从 ~2.5s 降到 ~1.5s
 *
 * 设计:
 *  - 异步, 默认在 Dispatchers.IO
 *  - 统一返回 ApiResult 包装, 不抛异常穿透
 *  - **用 Chaquopy 原生 toJava(Map) 转换 (避免 str()+JSONObject 解析 Python repr 的坑)**
 */
object PaleoPython {

    private var pythonInstance: Python? = null
    private var apiModule: PyObject? = null
    @Volatile private var kernelInitialized = false
    @Volatile private var apiModuleLoaded = false

    /**
     * 启动时调用一次: 只启动 Python 解释器, 不 import 任何业务模块.
     * 配合 PaleoASTApp.onCreate, 启动延迟 < 50ms.
     */
    @Synchronized
    fun initKernel() {
        if (kernelInitialized) return
        try {
            pythonInstance = Python.getInstance()
            kernelInitialized = true
        } catch (t: Throwable) {
            kernelInitialized = false
            throw t
        }
    }

    /**
     * 兼容老 API — 同时启动 kernel + 立即 import paleoast_api.
     * 仅在测试 / 必须立即 import 时使用.
     */
    @Synchronized
    fun init() {
        initKernel()
        ensureApiModule()
    }

    /**
     * Lazy load paleoast_api 模块. 第一次 callApi 时触发.
     * 包含 numpy / scipy / sklearn 完整 import chain, ~500-1000ms.
     */
    @Synchronized
    private fun ensureApiModule() {
        if (apiModuleLoaded) return
        val py = pythonInstance ?: throw IllegalStateException("Python kernel not initialized; call initKernel() first")
        apiModule = py.getModule("paleoast.paleoast_api")
        apiModuleLoaded = true
    }

    /**
     * 健康检查, 同步版本, 用于 UI 显示内核状态
     */
    fun ping(): String? = try {
        initKernel()
        ensureApiModule()
        apiModule?.callAttr("ping")?.toString()
    } catch (t: Throwable) { null }

    /**
     * 获取内核信息 (Python / numpy / scipy 版本)
     */
    fun kernelInfo(): Map<String, Any?>? = try {
        initKernel()
        ensureApiModule()
        val pyDict = apiModule?.callAttr("get_kernel_info") ?: return null
        @Suppress("UNCHECKED_CAST")
        val javaMap = pyDict.toJava(Map::class.java) as? Map<Any?, Any?> ?: return null
        toKotlinMap(javaMap)
    } catch (t: Throwable) { null }

    /**
     * 通用 API 调用 (在 IO 线程)
     *
     * @param funcName  paleoast_api 中的函数名
     * @param args      位置参数, 会原样传给 Python
     * @return          ApiResult, ok=true 时 data 是 Map<String, Any?>, ok=false 时 error 是错误信息
     */
    suspend fun callApi(funcName: String, vararg args: Any?): ApiResult = withContext(Dispatchers.IO) {
        try {
            initKernel()
            ensureApiModule()
            val mod = apiModule ?: throw IllegalStateException("Python module not initialized")
            val pyResult = mod.callAttr(funcName, *args)
            @Suppress("UNCHECKED_CAST")
            val javaMap = pyResult.toJava(Map::class.java) as? Map<Any?, Any?> ?: emptyMap<Any?, Any?>()
            val map = toKotlinMap(javaMap)
            val ok = (map["ok"] as? Boolean) ?: false
            if (ok) {
                ApiResult.Success(data = (map["data"] as? Map<String, Any?>) ?: emptyMap())
            } else {
                ApiResult.Failure(
                    error = (map["error"] as? String) ?: "Unknown error",
                    errorType = (map["error_type"] as? String) ?: "UnknownError",
                    traceback = (map["traceback"] as? String) ?: ""
                )
            }
        } catch (t: Throwable) {
            ApiResult.Failure(
                error = t.message ?: t.javaClass.simpleName,
                errorType = t.javaClass.simpleName,
                traceback = ""
            )
        }
    }

    fun getVersion(): String = try {
        initKernel()
        ensureApiModule()
        apiModule?.callAttr("get_version")?.toString() ?: "?"
    } catch (t: Throwable) { "?" }

    // ---- private helpers ----------------------------------------------------

    /** @deprecated 用 initKernel() 代替 */
    @Deprecated("Use initKernel() + lazy load; this forces eager import")
    private fun ensureInit() = init()

    /**
     * 把 Chaquopy 转换出来的 Java Map (Map<Object, Object>) 转为 Kotlin Map<String, Any?>,
     * 同时递归处理嵌套的 Map / List / 标量值.
     *
     * Chaquopy toJava() 的返回类型约定:
     *  - Python dict   → java.util.Map<Object, Object>   (key 是 PyObject/String)
     *  - Python list   → java.util.ArrayList<Object>
     *  - Python bool   → java.lang.Boolean
     *  - Python int    → java.lang.Integer 或 java.lang.Long
     *  - Python float  → java.lang.Double
     *  - Python str    → java.lang.String
     *  - Python None   → null
     */
    private fun toKotlinMap(javaMap: Map<Any?, Any?>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>(javaMap.size)
        for ((k, v) in javaMap) {
            out[k.toString()] = toKotlinValue(v)
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun toKotlinValue(v: Any?): Any? = when (v) {
        null -> null
        is Map<*, *> -> toKotlinMap(v as Map<Any?, Any?>)
        is List<*> -> v.map { toKotlinValue(it) }
        is Array<*> -> v.map { toKotlinValue(it) }
        // Number / Boolean / String 直接是 Kotlin/Java 兼容的标量, 原样返回
        is Boolean, is Number, is String -> v
        else -> v.toString()
    }
}

sealed class ApiResult {
    data class Success(val data: Map<String, Any?>) : ApiResult()
    data class Failure(val error: String, val errorType: String, val traceback: String) : ApiResult()

    val isOk: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure
}
