import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/MajorityConsensusTest.kt')
text = p.read_text(encoding='utf-8')

# Add .orFail to MajorityConsensus.run and StrictConsensus.run lines
lines = text.split('\n')
out = []
for line in lines:
    stripped = line.rstrip()
    # Add .orFail to single-line MajorityConsensus.run / StrictConsensus.run
    if re.match(r'^\s*val\s+\w+\s*=\s*(MajorityConsensus|StrictConsensus)\.run\(.+\)$', stripped):
        if '.orFail' not in stripped:
            cls = re.search(r'(MajorityConsensus|StrictConsensus)\.run', stripped).group(1)
            algo = cls.lower().replace('consensus', '_consensus')
            line = stripped + f'.orFail("{algo}")'
    out.append(line)
text = '\n'.join(out)
p.write_text(text, encoding='utf-8')
print('done')
