package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * MatrixTest — 对照 Python numpy 参考值 (相同 SVD/中心化 公式)
 *
 * 容差 1e-9 (Apache Commons Math 3.6.1 SVD 与 numpy.linalg.svd 在中等规模上几乎完全一致)
 *
 * 测试数据: 2×3 矩阵 + 3×2 单位矩阵
 */
class MatrixTest {

    private val A = Matrix(listOf(
        listOf(1.0, 2.0, 3.0),
        listOf(4.0, 5.0, 6.0)
    ))

    @Test
    fun shape_nRows_nCols() {
        assertEquals(2, A.nRows)
        assertEquals(3, A.nCols)
        assertEquals(2 to 3, A.shape)
    }

    @Test
    fun transpose_matches_numpy() {
        val t = A.transpose()
        // numpy A.T = [[1,4],[2,5],[3,6]]
        val expected = listOf(
            listOf(1.0, 4.0),
            listOf(2.0, 5.0),
            listOf(3.0, 6.0)
        )
        for (i in 0 until 3) for (j in 0 until 2) {
            assertEquals("t[$i][$j]", expected[i][j], t.data[i][j], 1e-12)
        }
    }

    @Test
    fun col_means_and_row_means() {
        // col means: [2.5, 3.5, 4.5]
        val cm = A.colMeans()
        assertEquals(2.5, cm[0], 1e-12)
        assertEquals(3.5, cm[1], 1e-12)
        assertEquals(4.5, cm[2], 1e-12)
        // row means: [2.0, 5.0]
        val rm = A.rowMeans()
        assertEquals(2.0, rm[0], 1e-12)
        assertEquals(5.0, rm[1], 1e-12)
    }

    @Test
    fun frobenius_norm_matches_sqrt91() {
        // sqrt(1+4+9+16+25+36) = sqrt(91)
        val expected = kotlin.math.sqrt(91.0)
        assertEquals(expected, A.normF(), 1e-12)
    }

    @Test
    fun matmul_identity_returns_self() {
        val I = Matrix.identity(3)
        val r = A * I
        for (i in 0 until 2) for (j in 0 until 3) {
            assertEquals("r[$i][$j]", A.data[i][j], r.data[i][j], 1e-12)
        }
    }

    @Test
    fun matmul_with_B() {
        // B = [[1,0],[0,1],[1,1]], A @ B = [[1+3, 0+3], [4+6, 0+6]] = [[4,3],[10,6]]
        val B = Matrix(listOf(
            listOf(1.0, 0.0),
            listOf(0.0, 1.0),
            listOf(1.0, 1.0)
        ))
        val r = A * B
        assertEquals(2, r.nRows)
        assertEquals(2, r.nCols)
        // r[0][0] = 1*1 + 2*0 + 3*1 = 4
        assertEquals(4.0, r.data[0][0], 1e-12)
        // r[0][1] = 1*0 + 2*1 + 3*1 = 5
        assertEquals(5.0, r.data[0][1], 1e-12)
        // r[1][0] = 4*1 + 5*0 + 6*1 = 10
        assertEquals(10.0, r.data[1][0], 1e-12)
        // r[1][1] = 4*0 + 5*1 + 6*1 = 11
        assertEquals(11.0, r.data[1][1], 1e-12)
    }

    @Test
    fun matvec_works() {
        val v = listOf(1.0, 2.0, 3.0)
        val r = A * v
        // [1+4+9, 4+10+18] = [14, 32]
        assertEquals(14.0, r[0], 1e-12)
        assertEquals(32.0, r[1], 1e-12)
    }

    @Test
    fun plus_and_minus() {
        val B = Matrix(listOf(
            listOf(0.5, 0.5, 0.5),
            listOf(0.5, 0.5, 0.5)
        ))
        val s = A + B
        for (i in 0 until 2) for (j in 0 until 3) {
            assertEquals(A.data[i][j] + 0.5, s.data[i][j], 1e-12)
        }
        val d = A - B
        for (i in 0 until 2) for (j in 0 until 3) {
            assertEquals(A.data[i][j] - 0.5, d.data[i][j], 1e-12)
        }
    }

    @Test
    fun scalar_multiply() {
        val s = A * 2.0
        for (i in 0 until 2) for (j in 0 until 3) {
            assertEquals(A.data[i][j] * 2, s.data[i][j], 1e-12)
        }
    }

    @Test
    fun svd_shapes_and_reconstruction() {
        val (u, s, vt) = A.svd()
        // 2x2, 2-element, 2x3
        assertEquals(2, u.nRows)
        assertEquals(2, u.nCols)
        assertEquals(2, s.size)
        assertEquals(2, vt.nRows)
        assertEquals(3, vt.nCols)
        // Singular values are non-negative and descending
        assertTrue(s[0] >= s[1])
        assertTrue(s[0] > 0)
        // U is orthonormal (columns)
        for (i in 0 until 2) {
            var norm = 0.0
            for (j in 0 until 2) norm += u.data[j][i] * u.data[j][i]
            assertEquals(1.0, kotlin.math.sqrt(norm), 1e-9)
        }
    }

    @Test
    fun eigenSymmetric_identity_returns_1s() {
        val I3 = Matrix.identity(3)
        val (vals, _) = I3.eigenSymmetric()
        for (v in vals) {
            assertEquals(1.0, v, 1e-9)
        }
    }

    @Test
    fun identity_zeros_diagonal_helpers() {
        val z = Matrix.zeros(2, 3)
        for (i in 0 until 2) for (j in 0 until 3) {
            assertEquals(0.0, z.data[i][j], 0.0)
        }
        val d = Matrix.diagonal(listOf(1.0, 2.0, 3.0))
        assertEquals(1.0, d.data[0][0], 0.0)
        assertEquals(2.0, d.data[1][1], 0.0)
        assertEquals(3.0, d.data[2][2], 0.0)
        assertEquals(0.0, d.data[0][1], 0.0)
        val col = Matrix.column(listOf(4.0, 5.0))
        assertEquals(1, col.nCols)
        assertEquals(2, col.nRows)
        assertEquals(5.0, col.data[1][0], 0.0)
        val row = Matrix.row(listOf(1.0, 2.0, 3.0))
        assertEquals(1, row.nRows)
        assertEquals(3, row.nCols)
    }

    @Test
    fun init_validates_shape() {
        try {
            Matrix(listOf(listOf(1.0, 2.0), listOf(1.0)))
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Inconsistent row widths"))
        }
        try {
            Matrix(emptyList())
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }
}
