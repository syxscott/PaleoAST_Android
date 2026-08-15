import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/EigenshapeTest.kt')
text = p.read_text(encoding='utf-8')
# First, revert wrong insertion: .orFail("eigenshape.run"), nComponents → emptyList(), nComponents
# Pattern: ".orFail("eigenshape.run"), nComponents" → ", nComponents"
text = re.sub(r'\.orFail\("eigenshape\.run"\),\s+nComponents', r', nComponents', text)
# Also handle ".orFail(...), nBins", ".orFail(...), method", ".orFail(...), speciesNames", etc.
# Be more general: any "X.orFail("eigenshape.run"), Y" where X is end of arg and Y is another arg
# Actually the cleanest is: if the inserted .orFail is followed by ", <something>=", revert by moving orFail to end

# Approach: find all "X.orFail("eigenshape.run"), " patterns and move orFail to end
# Pattern: (\.orFail\("eigenshape\.run"\))(\s*,\s*\w+\s*=)
# Replace with: \2 then append orFail at end of line

lines = text.split('\n')
out = []
for line in lines:
    if '.orFail("eigenshape.run")' in line and re.search(r'\.orFail\("eigenshape\.run"\)\s*,', line):
        # Move orFail to end
        line = re.sub(r'\.orFail\("eigenshape\.run"\)\s*,\s*', ', ', line)
        line = line.rstrip() + '.orFail("eigenshape.run")'
    out.append(line)
text = '\n'.join(out)
p.write_text(text, encoding='utf-8')
print('done')
