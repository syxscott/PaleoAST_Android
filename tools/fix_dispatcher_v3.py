#!/usr/bin/env python3
"""
更简单的 dispatcher 改写:
模式: `= ApiResult.Success(\n    <body>.toMap()\n    )`  -> `= <body>.toApiResult { it.toMap() }`
"""
import re
from pathlib import Path

BRIDGE = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\bridge\PaleoPython.kt")

text = BRIDGE.read_text(encoding="utf-8")
# 匹配多行 dispatcher
pattern = re.compile(
    r"private fun (dispatch\w+)\(args: Array<out Any\?>\) = ApiResult\.Success\(\s*([\s\S]*?)\.toMap\(\)\s*\)",
    re.DOTALL
)

def repl(m):
    name = m.group(1)
    body = m.group(2).strip()
    # body 可能含换行, 重新格式化
    # 简单: 保留 body 原样 (含内部换行), 在前面加 indent
    return f"private fun {name}(args: Array<out Any?>) = {body}.toApiResult {{ it.toMap() }}"

new_text, n = pattern.subn(repl, text)
if n > 0:
    BRIDGE.write_text(new_text, encoding="utf-8")
    print(f"  {n} dispatcher(s) updated")
else:
    print("No changes")
