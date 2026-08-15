package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Majority-rule consensus (Margush & McMorris 1981) 测试
 *
 * 文献: Margush & McMorris 1981 "Consensus n-trees" Bull. Math. Biol. 43: 239-244
 *
 * 性质验证:
 *  1. 输入相同树 → 输出相同拓扑
 *  2. 输入不同树 → 输出包含共有的 splits
 *  3. threshold 越高, 越少 splits 包含
 *  4. split_frequencies 反映该 split 在多少棵输入树出现
 *  5. 空输入 → 空输出
 */
class MajorityConsensusTest {

    @Test
    fun majority_consensus_identical_trees() {
        // 3 棵相同树: ((A,B),(C,D))
        val newick = "((A:1,B:1):1,(C:1,D:1):1);"
        val tree = Newick.parse(newick).first()
        val r = MajorityConsensus.run(listOf(tree, tree, tree), threshold = 0.5).orFail("majority_consensus")
        assertEquals(4, r.nLeaves)
        assertEquals(3, r.nTrees)
        // split_frequencies 包含两个内部 split (AB 和 CD)
        assertEquals("split_frequencies: ${r.splitFrequencies}", 2, r.splitFrequencies.size)
    }

    @Test
    fun majority_consensus_extracts_common_splits() {
        // 2 棵不同树, 但都包含 AB 分组
        val tree1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val tree2 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()  // 完全相同
        val tree3 = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()  // 不同
        val r = MajorityConsensus.run(listOf(tree1, tree2, tree3), threshold = 0.5).orFail("majority_consensus")
        // 频率 >= 0.5 的 split: AB (出现 2 次) 和 CD (出现 2 次)
        assertTrue("AB split 在 consensus: ${r.splitFrequencies}", r.splitFrequencies.any { it.key.contains("A") && it.key.contains("B") && it.value >= 0.5 })
    }

    @Test
    fun majority_consensus_threshold_filters_low_frequency() {
        // 4 棵树: 1 棵有 AB, 3 棵有 CD
        val t1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val t2 = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()
        val t3 = Newick.parse("((A:1,D:1):1,(B:1,C:1):1);").first()
        val t4 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()  // 与 t1 同

        // threshold=0.5: AB 出现 2/4=0.5 → 包含
        val r50 = MajorityConsensus.run(listOf(t1, t2, t3, t4), threshold = 0.5).orFail("majority_consensus")
        // threshold=0.9: 0.9*4=3.6, 整数 = 4. 仅 4/4 出现才包含. 但无 4/4 split.
        val r90 = MajorityConsensus.run(listOf(t1, t2, t3, t4), threshold = 0.9).orFail("majority_consensus")
        assertTrue("threshold 0.5 splits >= 0.9 splits",
            r50.splitFrequencies.size >= r90.splitFrequencies.size)
    }

    @Test
    fun majority_consensus_empty_input() {
        val r = MajorityConsensus.run(emptyList(), threshold = 0.5).orFail("majority_consensus")
        assertEquals(0, r.nLeaves)
        assertEquals(0, r.nTrees)
        assertEquals("", r.newick)
    }

    @Test
    fun majority_consensus_single_tree() {
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val r = MajorityConsensus.run(listOf(tree), threshold = 0.5).orFail("majority_consensus")
        assertEquals(1, r.nTrees)
        // 单棵树: 全部 split freq=1.0
        for ((_, freq) in r.splitFrequencies) {
            assertEquals("freq = 1.0", 1.0, freq, 1e-6)
        }
    }

    @Test
    fun majority_consensus_threshold_zero_includes_all() {
        val t1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val t2 = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()
        val r = MajorityConsensus.run(listOf(t1, t2), threshold = 0.0).orFail("majority_consensus")
        // threshold=0: 所有 split 都包含
        assertTrue("threshold=0 splits >= 1", r.splitFrequencies.size >= 1)
    }

    @Test
    fun majority_consensus_threshold_one_strict() {
        val t1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val t2 = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()
        val r = MajorityConsensus.run(listOf(t1, t2), threshold = 1.0).orFail("majority_consensus")
        // threshold=1.0: 仅 100% 出现 split 包含. 两棵不同树 → 0 splits
        // (root split 总是 100% 但 trivial 跳过)
        assertEquals("strict consensus: ${r.splitFrequencies}", 0, r.splitFrequencies.size)
    }

    @Test
    fun majority_consensus_split_count_correct() {
        val t1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val t2 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val t3 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val r = MajorityConsensus.run(listOf(t1, t2, t3), threshold = 0.5).orFail("majority_consensus")
        // AB 和 CD split 出现 3/3 = 1.0
        for ((_, freq) in r.splitFrequencies) {
            assertEquals("freq = 1.0 (3/3)", 1.0, freq, 1e-6)
        }
    }
}
