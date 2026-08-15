import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/CsvLoaderTest.kt')
text = p.read_text(encoding='utf-8')

# Pattern: "val r = CsvLoader.parse(.orFail("csvloader")\n    <args>\n    )"
# Replace: "val r = CsvLoader.parse(\n    <args>\n    ).orFail("csvloader")"
# Use regex with DOTALL

pattern = re.compile(
    r'val r = CsvLoader\.parse\(\.orFail\("csvloader"\)\s*\n((?:\s+[^\n]+\n)+?\s*)\)',
    re.MULTILINE
)

def repl(m):
    args = m.group(1)
    return f'val r = CsvLoader.parse(\n{args}).orFail("csvloader")'

new_text = pattern.sub(repl, text)
n = pattern.findall(text).__len__()
p.write_text(new_text, encoding='utf-8')
print(f'Fixed {n} multi-line CsvLoader.parse calls')
