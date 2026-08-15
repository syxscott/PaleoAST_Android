import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/EigenshapeTest.kt')
text = p.read_text(encoding='utf-8')

# Step 1: Remove ALL bad .orFail insertions in middle of args
# Pattern 1: ".orFail("eigenshape.run"))" at end → remove .orFail
# Pattern 2: ".orFail("eigenshape.run")" anywhere inside Eigenshape.run(...) → remove
# The cleanest way: just remove the orFail and re-add at end
text = re.sub(r'\.orFail\("eigenshape\.run"\)', '', text)

# Step 2: Add .orFail to the end of "val X = Eigenshape.run(...)" lines
# Now find lines that match "val X = Eigenshape.run(...)" and append .orFail at end
lines = text.split('\n')
out = []
for line in lines:
    if re.match(r'^\s*val\s+\w+\s*=\s*Eigenshape\.run\(.+\)$', line.rstrip()):
        # Append .orFail at end (before any trailing whitespace)
        line = line.rstrip() + '.orFail("eigenshape.run")'
    out.append(line)
text = '\n'.join(out)
p.write_text(text, encoding='utf-8')
print('done')
