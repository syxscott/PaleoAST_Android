package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PhyloLongTailTest — Fitch parsimony, Strict/Majority consensus, Heuristic, Ancestral states, Phylo ANOVA
 *
 * 这些算法在 Kotlin 中是简化版, 验证基本不变量和 shape
 */
class PhyloLongTailTest {

    private fun basicTree(): NewickNode = Newick.parse("((A,B),(C,D));")[0]

    @Test
    fun fitch_identical_alignment_zero_changes() {
        val tree = basicTree()
        val r = Fitch.run(tree, listOf("A", "A", "A", "A"))
        // All same character → 0 parsimony score (or low)
        assertEquals(0, r.score)
    }

    @Test
    fun fitch_two_characters_min_changes() {
        // 2 distinct characters in 4 taxa → 1 parsimony score typically
        val tree = basicTree()
        val r = Fitch.run(tree, listOf("A", "A", "B", "B"))
        // For ((A,A),(B,B)) → 1 change (A→B at root)
        assertTrue("score >= 1: ${r.score}", r.score >= 1)
    }

    @Test
    fun fitch_reconstructed_keys_for_named_internals() {
        // Tree with internal node name
        val tree = Newick.parse("((A:0.1,B:0.2)internal1:0.3,C:0.4);")[0]
        val r = Fitch.run(tree, listOf("A", "A", "B"))
        assertNotNull(r.reconstructed)
        // Should have entry for "internal1"
        assertTrue("has internal1", r.reconstructed.containsKey("internal1"))
    }

    @Test
    fun strictConsensus_single_tree_returns_first() {
        val trees = listOf(basicTree())
        val r = StrictConsensus.run(trees)
        assertEquals(4, r.nLeaves)
        assertTrue(r.newick.contains("A"))
    }

    @Test
    fun strictConsensus_empty() {
        val r = StrictConsensus.run(emptyList())
        assertEquals(0, r.nLeaves)
    }

    @Test
    fun strictConsensus_same_trees() {
        val t1 = basicTree()
        val t2 = Newick.parse("((C,D),(A,B));")[0]
        // Both have same leaf set {A,B,C,D}
        val r = StrictConsensus.run(listOf(t1, t2))
        assertEquals(4, r.nLeaves)
    }

    @Test
    fun strictConsensus_different_leaf_sets_throws() {
        val t1 = basicTree()
        val t2 = Newick.parse("(A,B);")[0]
        try {
            StrictConsensus.run(listOf(t1, t2))
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun majorityConsensus_returns_tree() {
        val trees = listOf(basicTree())
        val r = MajorityConsensus.run(trees, threshold = 0.5)
        assertEquals(4, r.nLeaves)
        assertEquals(0.5, r.threshold, 1e-12)
    }

    @Test
    fun heuristicSearch_runs_fitch() {
        val tree = basicTree()
        val r = HeuristicSearch.run(tree, listOf("A", "A", "B", "B"))
        assertNotNull(r.newick)
        assertTrue(r.score >= 0)
    }

    @Test
    fun ancestralStates_pic_method() {
        val tree = basicTree()
        val r = AncestralStates.run(tree, listOf(1.0, 3.0, 2.0, 4.0), method = "pic")
        assertEquals("pic", r.method)
        // Should have node state estimates
        assertNotNull(r.nodeStates)
    }

    @Test
    fun phyloAnova_two_groups_returns_f() {
        val tree = basicTree()
        val r = PhyloAnova.run(
            tree,
            traits = listOf(1.0, 3.0, 5.0, 7.0),
            groups = listOf("A", "A", "B", "B"),
            nPermutations = 99,
            seed = 42L
        )
        assertEquals(1, r.dfAmong)
        assertEquals(2, r.dfWithin)
        assertTrue("F > 0: ${r.F}", r.F > 0)
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }

    @Test
    fun phyloAnova_single_group_returns_zero_f() {
        val tree = basicTree()
        val r = PhyloAnova.run(
            tree,
            traits = listOf(1.0, 3.0, 2.0, 4.0),
            groups = listOf("A", "A", "A", "A")
        )
        assertEquals(0.0, r.F, 0.0)
    }
}
