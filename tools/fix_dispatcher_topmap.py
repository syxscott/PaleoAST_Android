#!/usr/bin/env python3
"""
批量把 dispatcher 改写:
  private fun dispatchX(args: Array<out Any?>) = ApiResult.Success(
      Algo.run(...).toMap()
  )
改成:
  private fun dispatchX(args: Array<out Any?>) = Algo.run(...).toApiResult { it.toMap() }
"""
import re
from pathlib import Path

BRIDGE = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\bridge\PaleoPython.kt")

text = BRIDGE.read_text(encoding="utf-8")
# 匹配:
#   private fun dispatchX(args: Array<out Any?>) = ApiResult.Success(
#       <content>.toMap()
#   )
pattern = re.compile(
    r"private fun (dispatch\w+)\(args: Array<out Any\?>\) = ApiResult\.Success\(\s*([\s\S]*?)\)\.toMap\(\)\s*\)",
    re.DOTALL
)

def repl(m):
    name = m.group(1)
    body = m.group(2).rstrip()
    # 去掉 body 末尾的 .toMap()
    body = re.sub(r"\.toMap\(\)\s*$", "", body)
    return f"private fun {name}(args: Array<out Any?>) = {body}.toApiResult {{ it.toMap() }}"

new_text, n = pattern.subn(repl, text)
if n > 0:
    BRIDGE.write_text(new_text, encoding="utf-8")
    print(f"  {n} dispatcher(s) updated")
else:
    print("No changes")
