#!/usr/bin/env python3
"""
批量更新测试文件: 把 `val r = Algo.run(...)` 改为 `val r = Algo.run(...).orFail("algo")`
- 单行调用: 末尾加 .orFail
- 多行调用: 处理到匹配的右括号
"""
import re
from pathlib import Path

TEST_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\test\java\com\paleoast\android\algorithms")

# 已知算法签名
ALGOS = {
    "Pca.run": "pca",
    "Pcoa.run": "pcoa",
    "Nmds.run": "nmds",
    "Univariate.summary": "univariate.summary",
    "TTest.welch": "ttest.welch",
    "Anova.oneway": "anova.oneway",
    "Kruskal.test": "kruskal.test",
    "Normality.test": "normality.test",
    "Manova.oneway": "manova.oneway",
    "CoxPh.fit": "coxph.fit",
    "Clustering.run": "clustering.run",
    "Clustering.kMeans": "clustering.kmeans",
    "Gpa2D.run": "gpa2d.run",
    "Tps2D.fit": "tps2d.fit",
    "RelativeWarps.run": "relative_warps.run",
    "TreeBuilders.upgma": "distance_upgma",
    "TreeBuilders.neighborJoining": "nj.run",
    "KaplanMeier.compute": "kaplan_meier.run",
    "LogRank.test": "log_rank.run",
    "NexusParser.parse": "nexus_parse",
    "FastaParser.parse": "fasta_parse",
    "Diversity.compute": "diversity.compute",
    "Rarefaction.compute": "rarefaction.compute",
    "BetaDiversity.compute": "beta_diversity",
    "Anosim.test": "anosim.run",
    "Permanova.test": "permanova.run",
    "Simper.compute": "simper.run",
    "Cca.run": "cca.run",
    "Lda.run": "lda.run",
}

def find_call_end(lines, start_line_idx, start_col):
    """从 start_line_idx 行的 start_col 位置开始, 找到匹配 ) 的 (line, col)"""
    # 拼接从 start_line_idx 开始的所有行
    depth = 0
    for li in range(start_line_idx, len(lines)):
        line = lines[li]
        ci = start_col if li == start_line_idx else 0
        while ci < len(line):
            c = line[ci]
            if c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
                if depth == 0:
                    return (li, ci)
            ci += 1
    return None

def process_file(path: Path):
    text = path.read_text(encoding="utf-8")
    lines = text.split("\n")
    out = []
    i = 0
    modified = 0
    while i < len(lines):
        line = lines[i]
        m = re.match(r"^(\s*)(val\s+\w+\s*=\s*)(\w+\.\w+)\(", line)
        if m:
            algo_call = m.group(3)
            if algo_call in ALGOS:
                # 找匹配的 )
                indent = m.group(1)
                start_col = len(m.group(1) + m.group(2) + m.group(3)) + 1  # position of '('
                end_pos = find_call_end(lines, i, start_col - 1)  # 找 '(' 位置
                if end_pos is None:
                    out.append(line)
                    i += 1
                    continue
                end_line, end_col = end_pos
                # 跳过空行
                # 把从 i 到 end_line 的所有行加入 out, 但在 end_line 的 ) 之后加 .orFail
                for j in range(i, end_line):
                    out.append(lines[j])
                end_line_text = lines[end_line]
                new_end = end_line_text[:end_col+1] + f'.orFail("{ALGOS[algo_call]}")' + end_line_text[end_col+1:]
                out.append(new_end)
                i = end_line + 1
                modified += 1
                continue
        out.append(line)
        i += 1
    if modified > 0:
        path.write_text("\n".join(out), encoding="utf-8")
        print(f"  {path.name}: {modified} call(s) updated")
    return modified

if __name__ == "__main__":
    total = 0
    files = sorted(TEST_DIR.glob("*Test.kt"))
    # 也包含 BenchmarkTest
    files += [f for f in sorted(TEST_DIR.glob("BenchmarkTest.kt"))]
    for f in files:
        n = process_file(f)
        total += n
    print(f"\nTotal: {total} call(s) updated")
