// ============================================================================
// ALGORITHM: GeoJsonParser — GeoJSON 解析 (RFC 7946, 化石产地坐标)
// ============================================================================
// 包含: GeoJsonParser, GeoJson, GeoFeature, GeoGeometry, GeoPoint
// 数学: JSON 解析; Point/LineString/Polygon/GeometryCollection; properties 任意 JSON
// 文献: RFC 7946; GeoJSON 2008 (旧 CRS)
// 验证: vs geojsonlint / QGIS 导入, 1e-9
// 局限: 旧 GeoJSON 2008 CRS 仅保留为原始 string; 不做坐标转换
// ============================================================================

package com.paleoast.android.algorithms

/**
 * GeoJsonParser — 化石产地坐标 + 多元数据
 *
 * 工业级地理空间数据格式 (RFC 7946)
 *  - 用于古生物: 化石产地经纬度 + 物种 + 地层 + 时间
 *  - 与 ArcGIS / QGIS / Google Earth 互通
 *
 * 支持:
 *  - Point / MultiPoint
 *  - LineString / MultiLineString
 *  - Polygon / MultiPolygon
 *  - Feature / FeatureCollection
 *  - properties 任意 JSON
 *
 * 用法:
 * ```
 * val gj = GeoJsonParser.parse(jsonString)
 * gj.features  // 每个 feature 含 geometry + properties
 * ```
 */
data class GeoPoint(val lng: Double, val lat: Double, val alt: Double? = null)

sealed class GeoGeometry {
    data class Point(val p: GeoPoint) : GeoGeometry()
    data class MultiPoint(val points: List<GeoPoint>) : GeoGeometry()
    data class LineString(val points: List<GeoPoint>) : GeoGeometry()
    data class MultiLineString(val lines: List<List<GeoPoint>>) : GeoGeometry()
    data class Polygon(val rings: List<List<GeoPoint>>) : GeoGeometry()  // [外环, 洞1, 洞2, ...]
    data class MultiPolygon(val polygons: List<List<List<GeoPoint>>>) : GeoGeometry()
    data class GeometryCollection(val geometries: List<GeoGeometry>) : GeoGeometry()
}

data class GeoFeature(
    val type: String = "Feature",
    val geometry: GeoGeometry?,
    val properties: Map<String, Any?>,
    val id: String? = null,
)

data class GeoJson(
    val type: String,  // "FeatureCollection" / "Feature" / 几何类型
    val features: List<GeoFeature>,  // FeatureCollection 时填充
    val geometry: GeoGeometry?,  // 单 Geometry 时填充
    val properties: Map<String, Any?>,  // 单 Feature 时填充
    val crs: Map<String, Any?>? = null,  // 坐标参考系 (GeoJSON 2008 旧规范)
)

object GeoJsonParser {

    /** 解析 JSON 字符串 (用 org.json) */
    fun parse(json: String): PaleoResult<GeoJson> = PaleoResult.of("geojson_parse") {
        val obj = org.json.JSONObject(json)
        parseObject(obj)
    }

    private fun parseObject(obj: org.json.JSONObject): GeoJson {
        val type = obj.getString("type")
        return when (type) {
            "FeatureCollection" -> parseFeatureCollection(obj)
            "Feature" -> GeoJson(
                type = "Feature",
                features = emptyList(),
                geometry = obj.optJSONObject("geometry")?.let { parseGeometry(it) },
                properties = obj.optJSONObject("properties")?.toMap() ?: emptyMap(),
                crs = obj.optJSONObject("crs")?.toMap(),
            )
            else -> GeoJson(
                type = type,
                features = emptyList(),
                geometry = parseGeometry(obj),
                properties = emptyMap(),
                crs = obj.optJSONObject("crs")?.toMap(),
            )
        }
    }

    private fun parseFeatureCollection(obj: org.json.JSONObject): GeoJson {
        val features = mutableListOf<GeoFeature>()
        val arr = obj.getJSONArray("features")
        for (i in 0 until arr.length()) {
            val f = arr.getJSONObject(i)
            features.add(GeoFeature(
                type = "Feature",
                geometry = f.optJSONObject("geometry")?.let { parseGeometry(it) },
                properties = f.optJSONObject("properties")?.toMap() ?: emptyMap(),
                id = f.optString("id", null),
            ))
        }
        return GeoJson(
            type = "FeatureCollection",
            features = features,
            geometry = null,
            properties = emptyMap(),
            crs = obj.optJSONObject("crs")?.toMap(),
        )
    }

    private fun parseGeometry(obj: org.json.JSONObject): GeoGeometry {
        val type = obj.getString("type")
        val coords = obj.optJSONArray("coordinates")
        return when (type) {
            "Point" -> {
                val p = parsePoint(coords ?: throw IllegalArgumentException("Point missing coordinates"))
                GeoGeometry.Point(p)
            }
            "MultiPoint" -> {
                GeoGeometry.MultiPoint(parseLine(coords!!))
            }
            "LineString" -> {
                GeoGeometry.LineString(parseLine(coords!!))
            }
            "MultiLineString" -> {
                val lines = mutableListOf<List<GeoPoint>>()
                for (i in 0 until coords!!.length()) {
                    lines.add(parseLine(coords.getJSONArray(i)))
                }
                GeoGeometry.MultiLineString(lines)
            }
            "Polygon" -> {
                val rings = mutableListOf<List<GeoPoint>>()
                for (i in 0 until coords!!.length()) {
                    rings.add(parseLine(coords.getJSONArray(i)))
                }
                GeoGeometry.Polygon(rings)
            }
            "MultiPolygon" -> {
                val polygons = mutableListOf<List<List<GeoPoint>>>()
                for (i in 0 until coords!!.length()) {
                    val rings = mutableListOf<List<GeoPoint>>()
                    val poly = coords.getJSONArray(i)
                    for (j in 0 until poly.length()) {
                        rings.add(parseLine(poly.getJSONArray(j)))
                    }
                    polygons.add(rings)
                }
                GeoGeometry.MultiPolygon(polygons)
            }
            "GeometryCollection" -> {
                val geoms = mutableListOf<GeoGeometry>()
                val arr = obj.getJSONArray("geometries")
                for (i in 0 until arr.length()) {
                    geoms.add(parseGeometry(arr.getJSONObject(i)))
                }
                GeoGeometry.GeometryCollection(geoms)
            }
            else -> throw IllegalArgumentException("Unknown geometry type: $type")
        }
    }

    private fun parsePoint(arr: org.json.JSONArray): GeoPoint {
        val lng = arr.getDouble(0)
        val lat = arr.getDouble(1)
        val alt = if (arr.length() > 2) arr.getDouble(2) else null
        return GeoPoint(lng, lat, alt)
    }

    private fun parseLine(arr: org.json.JSONArray): List<GeoPoint> {
        val pts = mutableListOf<GeoPoint>()
        for (i in 0 until arr.length()) {
            pts.add(parsePoint(arr.getJSONArray(i)))
        }
        return pts
    }

    /** 提取所有 Point 的经纬度 (用于多元统计分析) */
    fun extractPoints(gj: GeoJson): List<GeoPoint> {
        val out = mutableListOf<GeoPoint>()
        fun visit(g: GeoGeometry) {
            when (g) {
                is GeoGeometry.Point -> out.add(g.p)
                is GeoGeometry.MultiPoint -> out.addAll(g.points)
                is GeoGeometry.LineString -> out.addAll(g.points)
                is GeoGeometry.MultiLineString -> g.lines.forEach { out.addAll(it) }
                is GeoGeometry.Polygon -> g.rings.forEach { out.addAll(it) }
                is GeoGeometry.MultiPolygon -> g.polygons.forEach { rings -> rings.forEach { out.addAll(it) } }
                is GeoGeometry.GeometryCollection -> g.geometries.forEach { visit(it) }
            }
        }
        for (f in gj.features) f.geometry?.let { visit(it) }
        gj.geometry?.let { visit(it) }
        return out
    }

    /** 提取 Feature properties 里的数值字段 (用于关联分析) */
    fun extractNumericProperties(
        gj: GeoJson,
        keys: List<String>,
    ): List<Map<String, Double>> {
        val out = mutableListOf<Map<String, Double>>()
        for (f in gj.features) {
            val row = mutableMapOf<String, Double>()
            for (k in keys) {
                val v = f.properties[k]
                val d = when (v) {
                    is Number -> v.toDouble()
                    is String -> v.toDoubleOrNull()
                    else -> null
                }
                if (d != null) row[k] = d
            }
            if (row.isNotEmpty()) out.add(row)
        }
        return out
    }

    /** 把 org.json.JSONObject 转 Map<String, Any?> */
    private fun org.json.JSONObject.toMap(): Map<String, Any?> {
        val out = mutableMapOf<String, Any?>()
        val keys = this.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = this.opt(k)?.let { unwrap(it) }
        }
        return out
    }

    private fun unwrap(v: Any?): Any? = when (v) {
        null -> null
        is org.json.JSONObject -> v.toMap()
        is org.json.JSONArray -> (0 until v.length()).map { unwrap(v.get(it)) }
        else -> v
    }

    /** GeoJson 序列化为字符串 (给 Export 复用) */
    fun toGeoJson(points: List<GeoPoint>, properties: List<Map<String, Any?>> = emptyList()): String {
        val features = StringBuilder()
        for ((i, p) in points.withIndex()) {
            if (i > 0) features.append(',')
            val coords = if (p.alt != null) "[${p.lng},${p.lat},${p.alt}]" else "[${p.lng},${p.lat}]"
            val props = if (i < properties.size) {
                val p = properties[i]
                val propsJson = p.entries.joinToString(",") { (k, v) ->
                    "\"$k\":${jsonValue(v)}"
                }
                ",\"properties\":{$propsJson}"
            } else ""
            features.append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":$coords}$props,\"id\":$i}")
        }
        return "{\"type\":\"FeatureCollection\",\"features\":[${features}]}"
    }

    private fun jsonValue(v: Any?): String = when (v) {
        null -> "null"
        is Number, is Boolean -> v.toString()
        is String -> "\"${v.replace("\"", "\\\"")}\""
        else -> "\"${v.toString().replace("\"", "\\\"")}\""
    }
}
