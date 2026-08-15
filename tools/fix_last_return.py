#!/usr/bin/env python3
"""
对每个迁移过的算法函数:
- 找最后一个 `return X(...)` (其中 X 是函数 return type)
- 替换为 `X(...)` (去掉 return 关键字, 让 lambda 返回此值)

处理早期 return: `return X(...)` 改为 `return@of X(...)` (lambda labeled return)
"""
import re
from pathlib import Path

ALGO_DIR = Path(r"D:\GIthub\PaleoAST_Android\app\src\main\java\com\paleoast\android\algorithms")

# 找: fun X(...): PaleoResult<Y> = PaleoResult.of("...") {
# 然后: 这个函数体内, 找所有 `return Y(...)`, 把最后一个改为 `Y(...)`,
#      其他的改为 `return@of Y(...)`

def process_file(path: Path):
    text = path.read_text(encoding="utf-8")
    # 找函数签名
    pattern = re.compile(
        r"(fun\s+\w+\s*\([^)]*\)\s*:\s*PaleoResult<(\w+)>\s*=\s*PaleoResult\.of\(\"[^\"]+\"\)\s*\{)",
        re.DOTALL
    )
    modified = 0
    # 多次替换
    new_text = text
    for m in pattern.finditer(text):
        func_start = m.end()  # '{' 之后
        ret_type = m.group(2)
        # 找匹配的 }
        depth = 1
        i = func_start
        while i < len(new_text) and depth > 0:
            c = new_text[i]
            if c == '{':
                depth += 1
            elif c == '}':
                depth -= 1
                if depth == 0:
                    break
            i += 1
        if depth != 0:
            continue
        func_end = i  # '}' 位置
        func_body = new_text[func_start:func_end]
        # 在 func_body 中找所有 `return <ret_type>(`
        # 匹配: \breturn\s+<ret_type>\s*\(
        ret_pattern = re.compile(r"\breturn\s+(" + re.escape(ret_type) + r")\s*\(")
        matches = list(ret_pattern.finditer(func_body))
        if not matches:
            continue
        # 最后一个: 去掉 return 关键字
        # 其他的: 加 return@of 标签
        # 从后往前改, 不影响位置
        # 但要注意: 改了内容后, func_body 的位置要重新算
        # 简单办法: 在 func_body 范围内替换
        body_text = func_body
        for j, rm in enumerate(matches):
            is_last = (j == len(matches) - 1)
            if is_last:
                # 替换 `return X(` 为 `X(`
                old = rm.group(0)
                new = rm.group(1) + "("
                body_text = body_text[:rm.start()] + new + body_text[rm.end():]
            else:
                # 替换 `return X(` 为 `return@of X(`
                old = rm.group(0)
                new = "return@of " + rm.group(1) + "("
                body_text = body_text[:rm.start()] + new + body_text[rm.end():]
        new_text = new_text[:func_start] + body_text + new_text[func_end:]
        modified += 1
    if modified > 0:
        path.write_text(new_text, encoding="utf-8")
        print(f"  {path.name}: {modified} function(s) fixed")
    return modified

if __name__ == "__main__":
    total = 0
    for f in sorted(ALGO_DIR.glob("*.kt")):
        n = process_file(f)
        total += n
    print(f"\nTotal fixed: {total}")
