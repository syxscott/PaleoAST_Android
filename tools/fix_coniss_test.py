import re
from pathlib import Path
p = Path('app/src/test/java/com/paleoast/android/algorithms/ConissRealTest.kt')
text = p.read_text(encoding='utf-8')
# Replace 'val r = Coniss.run(...)' with '.orFail' appended
text = re.sub(r'val r = Coniss\.run\(([^)]+)\)(?!\.orFail)', r'val r = Coniss.run(\1).orFail("coniss.run")', text)
p.write_text(text, encoding='utf-8')
print('done')
