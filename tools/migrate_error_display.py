#!/usr/bin/env python3
"""
批量迁移 UI 屏幕中的:
  - `error = r.error`  → `error = ErrorMessages.format(ctx, r)` (用于 ApiResult.Failure)
  - `is AnalysisResult.Failure -> error = r.error` → 用 ErrorMessages.format(ctx, r)
  - `error = t.message ?: t.javaClass.simpleName` → `error = ErrorMessages.format(ctx, t)`
  - `error = it.message ?: "..."` → `error = ErrorMessages.format(ctx, t)` (with .let cast)

针对 ui/screens 下的所有 .kt 文件.
"""
import re
from pathlib import Path

ROOT = Path("app/src/main/java/com/paleoast/android/ui/screens")
ERROR_MSG_FQCN = "com.paleoast.android.bridge.ErrorMessages"


def fix_file(path: Path) -> int:
    text = path.read_text(encoding="utf-8")
    n = 0
    # 1) error = r.error (where r is ApiResult.Failure or AnalysisResult.Failure)
    text, n1 = re.subn(
        r'(is com\.paleoast\.android\.bridge\.ApiResult\.Failure -> )(error = r\.error)',
        r'\1\2'.replace("error = r.error", f"error = {ERROR_MSG_FQCN}.format(ctx, r)"),
        text
    )
    n += n1
    text, n2 = re.subn(
        r'(is com\.paleoast\.android\.data\.AnalysisResult\.Failure -> )(error = r\.error)',
        r'\1\2'.replace("error = r.error", f"error = {ERROR_MSG_FQCN}.format(ctx, r)"),
        text
    )
    n += n2
    text, n3 = re.subn(
        r'(is AnalysisResult\.Failure -> )(error = r\.error)',
        r'\1\2'.replace("error = r.error", f"error = {ERROR_MSG_FQCN}.format(ctx, r)"),
        text
    )
    n += n3
    # 2) error = t.message ?: t.javaClass.simpleName
    text, n4 = re.subn(
        r'error = t\.message \?: t\.javaClass\.simpleName',
        f'error = {ERROR_MSG_FQCN}.format(ctx, t)',
        text
    )
    n += n4
    # 3) error = it.message ?: "..."  (Result<T> chain)
    text, n5 = re.subn(
        r'error = it\.message \?: "Import failed"',
        f'error = {ERROR_MSG_FQCN}.format(ctx, (it as? Throwable) ?: RuntimeException("Import failed"))',
        text
    )
    n += n5
    text, n6 = re.subn(
        r'error = it\.message',
        f'error = {ERROR_MSG_FQCN}.format(ctx, (it as? Throwable) ?: RuntimeException("Error"))',
        text
    )
    n += n6
    # 4) rareRes.error, etc. - already localized strings, leave as is (we'll handle separately)
    if n > 0:
        path.write_text(text, encoding="utf-8")
    return n


def main():
    total = 0
    for kt in ROOT.glob("*.kt"):
        n = fix_file(kt)
        if n:
            print(f"[OK] {kt.name}: {n} pattern(s) migrated")
            total += n
    print(f"Total: {total} pattern(s) migrated")


if __name__ == "__main__":
    main()
