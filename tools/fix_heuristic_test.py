import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/HeuristicSearchNniTest.kt')
text = p.read_text(encoding='utf-8')

# Fix: val r = HeuristicSearch.run(...) → add .orFail("heuristic_search.run") at end of each such line
lines = text.split('\n')
out = []
for line in lines:
    if re.match(r'^\s*val\s+\w+\s*=\s*HeuristicSearch\.run\(.+\)$', line.rstrip()):
        if '.orFail' not in line:
            line = line.rstrip() + '.orFail("heuristic_search.run")'
    # Also fix: "Fitch.run(...).score" - need to unwrap PaleoResult
    # Find: "val X = Fitch.run(...).score" → "val X = Fitch.run(...).orFail("fitch.run").score"
    m = re.match(r'^(\s*val\s+\w+\s*=\s*Fitch\.run\(.+\))(\.score)$', line.rstrip())
    if m:
        line = m.group(1) + '.orFail("fitch.run")' + m.group(2)
    out.append(line)
text = '\n'.join(out)
p.write_text(text, encoding='utf-8')
print('done')
