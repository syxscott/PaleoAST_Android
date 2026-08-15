import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/EfaVarimaxTest.kt')
text = p.read_text(encoding='utf-8')
# Add .orFail to "val efa = Efa.run(...)" calls
text = re.sub(r'val efa = Efa\.run\(([^)]+)\)(?!\.orFail)', r'val efa = Efa.run(\1).orFail("efa.run")', text)
p.write_text(text, encoding='utf-8')
print('done')
