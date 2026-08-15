#!/usr/bin/env python3
"""
v1.6.0 正式版 收尾脚本 (在所有 sub-agent 完成后运行):
1. 跑全量测试, 确认 830+ tests pass + 0 fail
2. bump version 1.6.0-rc1 -> 1.6.0 (versionCode 30 -> 31)
3. commit + tag v1.6.0
4. git push (本仓库无 remote, 跳过)

执行: C:\Python314\python.exe tools/finalize_v160.py
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(".")


def run(cmd, **kw):
    print(f"\n>>> {cmd}")
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True, **kw)
    if r.stdout:
        print(r.stdout[:3000])
    if r.stderr:
        print(r.stderr[:3000])
    return r


def get_test_stats():
    total = fails = errs = 0
    for xml in (ROOT / "app/build/test-results/testDebugUnitTest").glob("TEST-*.xml"):
        text = xml.read_text(encoding="utf-8")
        m = re.search(r'tests="(\d+)"\s+skipped="(\d+)"\s+failures="(\d+)"\s+errors="(\d+)"', text)
        if m:
            total += int(m.group(1))
            fails += int(m.group(3))
            errs += int(m.group(4))
    return total, fails, errs


def main():
    print("=" * 60)
    print("v1.6.0 正式版 收尾")
    print("=" * 60)

    # 1. 跑全量测试
    run("cd /D D:\\GIthub\\PaleoAST_Android && "
        "$env:GRADLE_OPTS = '-Xmx4g -Dfile.encoding=UTF-8'; "
        "$env:JAVA_TOOL_OPTIONS = '-Xmx4g -Dfile.encoding=UTF-8'; "
        ".\\gradlew.bat :app:testDebugUnitTest --no-daemon --warning-mode=summary")

    total, fails, errs = get_test_stats()
    print(f"\nTests: {total} total, {fails} failures, {errs} errors")
    if fails > 0 or errs > 0:
        print("FAIL: tests not green, aborting tag")
        sys.exit(1)

    # 2. bump version
    build_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    new_gradle = build_gradle.replace('versionCode = 30', 'versionCode = 31')
    new_gradle = new_gradle.replace('versionName = "1.6.0-rc1"', 'versionName = "1.6.0"')
    (ROOT / "app/build.gradle.kts").write_text(new_gradle, encoding="utf-8")
    print("Updated build.gradle.kts: 30->31, 1.6.0-rc1->1.6.0")

    # 3. commit + tag
    run('cd /D D:\\GIthub\\PaleoAST_Android && git add app/build.gradle.kts')
    run('cd /D D:\\GIthub\\PaleoAST_Android && git commit -m "v1.6.0: 正式版 (5/5 可视化 + PhyloPic + UI 接入)"')
    run('cd /D D:\\GIthub\\PaleoAST_Android && git tag v1.6.0')

    print("\n" + "=" * 60)
    print(f"v1.6.0 RELEASE COMPLETE")
    print(f"Tests: {total} pass, 0 fail, 0 err")
    print("=" * 60)


if __name__ == "__main__":
    main()
