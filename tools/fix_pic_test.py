import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/PicPolytomyTest.kt')
text = p.read_text(encoding='utf-8')
# Add .orFail to "val r = Pic.compute(tree, traits)" lines
text = re.sub(r'val r = Pic\.compute\(tree, traits\)(?!\.orFail)', r'val r = Pic.compute(tree, traits).orFail("pic.compute")', text)
p.write_text(text, encoding='utf-8')
print('done')
