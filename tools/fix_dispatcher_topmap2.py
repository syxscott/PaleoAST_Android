#!/usr/bin/env python3
"""
更安全的 dispatcher 改写: 只处理一行版本
  private fun dispatchX(args: Array<out Any?>) = ApiResult.Success( Algo.run(...).toMap() )
变成
  private fun dispatchX(args: Array<out Any?>) = Algo.run(...).toApiResult { it.toMap() }
"""
import re
from pathlib import Path

BRIDGE = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\bridge\PaleoPython.kt")

text = BRIDGE.read_text(encoding="utf-8")
# 匹配单行: ... = ApiResult.Success( ... .toMap() )
pattern = re.compile(
    r"(private fun dispatch\w+\(args: Array<out Any\?>\)) = ApiResult\.Success\(\s*([\w.]+(\.\w+\([^)]*\))+)\.toMap\(\)\s*\)",
    re.DOTALL
)

def repl(m):
    return f"{m.group(1)} = {m.group(2)}.toApiResult {{ it.toMap() }}"

new_text, n = pattern.subn(repl, text)
if n > 0:
    BRIDGE.write_text(new_text, encoding="utf-8")
    print(f"  {n} dispatcher(s) updated")
else:
    print("No changes")
