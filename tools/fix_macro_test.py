import re
from pathlib import Path

p = Path('app/src/test/java/com/paleoast/android/algorithms/MacroEvolutionTest.kt')
text = p.read_text(encoding='utf-8')

# Pattern: "val r = Algo.run(.orFail("wrong_name")\n    arg1,\n    arg2 = X\n    )"
# Fix: "val r = Algo.run(\n    arg1,\n    arg2 = X\n    ).orFail("correct_name")"
# Algo is one of: DiversityDynamics, IsotopeSeries, Allometry, EvolutionRate, ...

ALGO_NAME = {
    "DiversityDynamics": "diversity_dynamics",
    "IsotopeSeries": "isotope",
    "Allometry": "allometry",
    "EvolutionRate": "evolution_rate",
    "Fbd": "fbd",
    "ExtinctionConfidence": "extinction",
    "TwoBlockPls": "twoblock_pls",
    "MissingSummary": "missing_summary",
    "ImputeMissing": "impute_missing",
    "Transform": "transform",
    "SubsetData": "subset_data",
    "She": "she",
    "AbundanceModels": "abundance_models",
    "Dtw": "dtw",
    "Paleoenv": "paleoenv",
    "Markov": "markov",
    "RelativeWarps": "relative_warps",
    "Efa": "efa",
}

# Match: "val r = Algo.run(.orFail("...")\n<args>\n)"
pattern = re.compile(
    r'val\s+(\w+)\s*=\s*(\w+)\.(run|compute|fit|test|load)\(\.orFail\([^)]+\)\)\s*\n((?:\s+[^\n]+\n)+?\s*)\)',
    re.MULTILINE
)

def repl(m):
    var = m.group(1)
    cls = m.group(2)
    method = m.group(3)
    args = m.group(4)
    algo = ALGO_NAME.get(cls, cls.lower())
    return f'val {var} = {cls}.{method}(\n{args}).orFail("{algo}")'

new_text, n = pattern.subn(repl, text)
print(f'Fixed {n} broken multi-line calls')
p.write_text(new_text, encoding='utf-8')
