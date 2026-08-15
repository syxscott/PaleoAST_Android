package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FastaParserTest — FASTA 格式解析测试
 */
class FastaParserTest {

    @Test
    fun fasta_dna_basic() {
        val text = """
            >seq1 Human COI gene
            ATGCGTACGTAGCTAGCTAGCATCGATCGT
            GCTAGCTAGCTAGCATCGATCGATCGATCG
            >seq2 Mouse COI gene
            ATGCGTACGATCGATCGATCGATCGATCGA
        """.trimIndent()
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(2, r.records.size)
        assertEquals("seq1", r.records[0].id)
        assertEquals("Human COI gene", r.records[0].description)
        assertEquals(60, r.records[0].sequence.length)  // 30 + 30 (跨行合并)
        assertEquals(FastaType.DNA, r.records[0].type)
        assertEquals(FastaType.DNA, r.records[1].type)
    }

    @Test
    fun fasta_rna_u_instead_of_t() {
        val text = ">rna1 18S rRNA\nAUGCGAUcgAucGaucGauCGAUCG\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(1, r.records.size)
        assertEquals(FastaType.RNA, r.records[0].type)
    }

    @Test
    fun fasta_protein_20_aa() {
        val text = ">prot1 insulin\nMALWMRLLPLLALLALWGPDPAAAFVNQHLCGSHLVEALYLVCGERGFFYTPK\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(1, r.records.size)
        assertEquals(FastaType.PROTEIN, r.records[0].type)
    }

    @Test
    fun fasta_no_space_id_used_as_both() {
        // '>id' 没空格: id == description == 整行
        val text = ">seq_a\nMKELKIDVNSR\n>seq_b\nMKELKIEVNSR\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(2, r.records.size)
        assertEquals("seq_a", r.records[0].id)
        assertEquals("seq_a", r.records[0].description)  // 无空格 → id == description
    }

    @Test
    fun fasta_space_separated_id_and_description() {
        // '>id description' 标准格式
        val text = ">P12345 Cytochrome oxidase\nMKELKIDVNSR\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(1, r.records.size)
        assertEquals("P12345", r.records[0].id)
        assertEquals("Cytochrome oxidase", r.records[0].description)
    }

    @Test
    fun fasta_id_in_description() {
        // '>' 后直接是 id + 空格 + description
        val text = ">P12345 Cytochrome oxidase subunit 1\nATGCGTACGTAGC\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals("P12345", r.records[0].id)
        assertEquals("Cytochrome oxidase subunit 1", r.records[0].description)
    }

    @Test
    fun fasta_skip_comment_lines() {
        // ';' 开头的 FASTA 注释行
        val text = """
            ; this is a comment
            >seq1 Test
            ATGC
            ; another comment
            GCAT
        """.trimIndent()
        val r = FastaParser.parse(text).orFail("fasta_parse")
        assertEquals(1, r.records.size)
        assertEquals("ATGCGCAT", r.records[0].sequence)
    }

    @Test
    fun fasta_handles_numbers_and_gaps() {
        val text = ">seq1\nATG-CGT ACG 123 TAG\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        // 移除数字, 移除空白, 保留 gap
        assertEquals("ATG-CGTACGTAG", r.records[0].sequence)
    }

    @Test
    fun fasta_empty_input() {
        val r = FastaParser.parse("").orFail("fasta_parse")
        assertEquals(0, r.records.size)
        assertEquals(0, r.totalLength)
    }

    @Test
    fun fasta_n50_stats() {
        val text = """
            >a
            ATGCATGCATGCATGC
            >b
            ATGC
            >c
            ATGCATGCATGCATGCATGCATGC
        """.trimIndent()
        val r = FastaParser.parse(text).orFail("fasta_parse")
        val stats = FastaParser.n50Stats(r)
        // 总长度 16+4+24=44, 一半=22, 大于 22 的第一条: 24 (c)
        assertEquals(24L, stats["n50"])
    }

    @Test
    fun fasta_toMap_shape() {
        val text = ">s1 test\nATGC\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals(1, m["n_records"])
        assertEquals(4, m["total_length"])
    }

    @Test
    fun fasta_extract_sequences() {
        val text = ">a\nAAA\n>b\nCCC\n"
        val r = FastaParser.parse(text).orFail("fasta_parse")
        val seqs = FastaParser.extractSequences(r)
        assertEquals(2, seqs.size)
        assertEquals("AAA", seqs[0].second)
        assertEquals("CCC", seqs[1].second)
    }
}
