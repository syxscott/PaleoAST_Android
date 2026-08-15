import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/SurvivalTest.kt')
text = p.read_text(encoding='utf-8')

algo_name = {
    "KaplanMeier": "kaplan_meier.run",
    "LogRank": "log_rank.run",
    "CoxPh": "coxph.fit",
}

lines = text.split('\n')
out = []
i = 0
n = len(lines)
fixed = 0
while i < n:
    line = lines[i]
    m = re.match(r'^(\s*)val\s+(\w+)\s*=\s*(\w+)\.(compute|test|fit|run)\(\.orFail\(([^)]+)\)\s*$', line)
    if m:
        indent = m.group(1)
        var = m.group(2)
        cls = m.group(3)
        method = m.group(4)
        correct_name = algo_name.get(cls, m.group(5).strip('"'))
        out.append(indent + 'val ' + var + ' = ' + cls + '.' + method + '(')
        j = i + 1
        while j < n:
            cur = lines[j]
            if re.match(r'^\s*\)\s*$', cur):
                line_new = indent + ').orFail("' + correct_name + '")'
                out.append(line_new)
                i = j + 1
                fixed += 1
                break
            out.append(cur)
            j += 1
        else:
            i += 1
        continue
    out.append(line)
    i += 1
text = '\n'.join(out)
p.write_text(text, encoding='utf-8')
print(f'Fixed {fixed} multi-line calls')
