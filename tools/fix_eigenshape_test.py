import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/EigenshapeTest.kt')
text = p.read_text(encoding='utf-8')
# Add .orFail to Eigenshape.run calls - but be careful: regex should match whole line endings
text = re.sub(r'(val \w+ = Eigenshape\.run\([^)]+\))(?!\.orFail)', r'\1.orFail("eigenshape.run")', text)
p.write_text(text, encoding='utf-8')
print('done')
