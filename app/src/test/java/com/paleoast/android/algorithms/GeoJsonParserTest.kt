package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GeoJsonParserTest — 化石产地坐标 (RFC 7946)
 */
class GeoJsonParserTest {

    @Test
    fun geojson_feature_collection_with_points() {
        val text = """
            {
              "type": "FeatureCollection",
              "features": [
                {"type": "Feature", "geometry": {"type": "Point", "coordinates": [100.5, 30.2]}, "properties": {"species": "Ammonite sp.", "age_ma": 100.5}, "id": 0},
                {"type": "Feature", "geometry": {"type": "Point", "coordinates": [101.0, 31.0]}, "properties": {"species": "Trilobite sp.", "age_ma": 450.0}, "id": 1}
              ]
            }
        """.trimIndent()
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        assertEquals("FeatureCollection", r.type)
        assertEquals(2, r.features.size)

        val f0 = r.features[0]
        val g0 = f0.geometry as GeoGeometry.Point
        assertEquals(100.5, g0.p.lng, 1e-9)
        assertEquals(30.2, g0.p.lat, 1e-9)
        assertEquals("Ammonite sp.", f0.properties["species"])
        assertEquals(100.5, (f0.properties["age_ma"] as Number).toDouble(), 1e-9)

        val pts = GeoJsonParser.extractPoints(r)
        assertEquals(2, pts.size)
    }

    @Test
    fun geojson_point_with_altitude() {
        val text = """{"type":"Feature","geometry":{"type":"Point","coordinates":[100.0,30.0,1500.0]},"properties":{}}"""
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        val g = r.geometry as GeoGeometry.Point
        assertEquals(100.0, g.p.lng, 1e-9)
        assertEquals(30.0, g.p.lat, 1e-9)
        assertEquals(1500.0, g.p.alt!!, 1e-9)
    }

    @Test
    fun geojson_polygon() {
        val text = """
            {
              "type": "Feature",
              "geometry": {
                "type": "Polygon",
                "coordinates": [[
                  [100.0, 30.0], [101.0, 30.0], [101.0, 31.0], [100.0, 31.0], [100.0, 30.0]
                ]]
              },
              "properties": {"name": "Yunnan basin"}
            }
        """.trimIndent()
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        val g = r.geometry as GeoGeometry.Polygon
        assertEquals(1, g.rings.size)
        assertEquals(5, g.rings[0].size)  // 闭合
    }

    @Test
    fun geojson_extract_numeric_properties() {
        val text = """
            {
              "type": "FeatureCollection",
              "features": [
                {"type": "Feature", "geometry": {"type": "Point", "coordinates": [0, 0]}, "properties": {"age_ma": 100.5, "size_mm": 25.3}},
                {"type": "Feature", "geometry": {"type": "Point", "coordinates": [0, 1]}, "properties": {"age_ma": 200.0, "size_mm": 30.1}},
                {"type": "Feature", "geometry": {"type": "Point", "coordinates": [0, 2]}, "properties": {"age_ma": "300.5", "size_mm": 35.0}}
              ]
            }
        """.trimIndent()
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        val rows = GeoJsonParser.extractNumericProperties(r, listOf("age_ma", "size_mm"))
        assertEquals(3, rows.size)
        assertEquals(100.5, rows[0]["age_ma"]!!, 1e-9)
        assertEquals(300.5, rows[2]["age_ma"]!!, 1e-9)  // 字符串 "300.5" → 300.5
    }

    @Test
    fun geojson_linestring() {
        val text = """
            {"type": "Feature",
             "geometry": {"type": "LineString", "coordinates": [[0,0],[1,1],[2,2]]},
             "properties": {}}
        """.trimIndent()
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        val g = r.geometry as GeoGeometry.LineString
        assertEquals(3, g.points.size)
    }

    @Test
    fun geojson_toGeoJson_roundtrip() {
        val pts = listOf(
            GeoPoint(100.5, 30.2),
            GeoPoint(101.0, 31.0),
        )
        val props = listOf(
            mapOf("species" to "A", "age_ma" to 100.5),
            mapOf("species" to "B", "age_ma" to 200.0),
        )
        val json = GeoJsonParser.toGeoJson(pts, props)
        val r = GeoJsonParser.parse(json).orFail("geojsonparser")
        assertEquals(2, r.features.size)
        val p0 = (r.features[0].geometry as GeoGeometry.Point).p
        assertEquals(100.5, p0.lng, 1e-9)
    }

    @Test
    fun geojson_multipoint() {
        val text = """{"type":"Feature","geometry":{"type":"MultiPoint","coordinates":[[0,0],[1,1],[2,2]]},"properties":{}}"""
        val r = GeoJsonParser.parse(text).orFail("geojsonparser")
        val g = r.geometry as GeoGeometry.MultiPoint
        assertEquals(3, g.points.size)
    }
}
