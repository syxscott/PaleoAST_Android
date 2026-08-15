from pathlib import Path
import re

p = Path("app/src/main/res/values/strings.xml")
text = p.read_text(encoding="utf-8")
old = '<string name="phylo_tree_a11y">\u7cfb\u7edf\u53d1\u80b2\u6811 (%1$d \u4e2a\u53f6\u8282\u70b9)</string>'
new = old + '\n    <!-- v1.6.0+: \u7cfb\u7edf\u53d1\u80b2\u6811\u663e\u793a\u6a21\u5f0f -->\n    <string name="phylo_mode_cladogram">\u62d3\u6251</string>\n    <string name="phylo_mode_phylogram">\u679d\u957f</string>\n    <string name="phylo_mode_ultrametric">\u65f6\u95f4</string>'

if old not in text:
    print("OLD not found, looking for any string containing 'phylo_tree_a11y'")
    idx = text.find("phylo_tree_a11y")
    if idx >= 0:
        print(f"Found at {idx}, context: {text[idx:idx+100]!r}")
    raise SystemExit(1)
text = text.replace(old, new, 1)
p.write_text(text, encoding="utf-8")
print("OK")
