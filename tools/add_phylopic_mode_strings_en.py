from pathlib import Path

p = Path("app/src/main/res/values-en/strings.xml")
text = p.read_text(encoding="utf-8")
old = '<string name="phylo_tree_a11y">Phylogenetic tree with %1$d taxa</string>'
new = old + '\n    <!-- v1.6.0+: Phylogeny display modes -->\n    <string name="phylo_mode_cladogram">Topology</string>\n    <string name="phylo_mode_phylogram">Branch</string>\n    <string name="phylo_mode_ultrametric">Time</string>'

if old not in text:
    print("OLD not found")
    raise SystemExit(1)
text = text.replace(old, new, 1)
p.write_text(text, encoding="utf-8")
print("OK")
