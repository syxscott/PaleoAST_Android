"""Static audit: find Kotlin function parameters that are never read in the body.

A function that declares a parameter and never uses it cannot respond to it,
which is the "shell" failure mode the desktop repository audited for on
2026-10-24.  This script is a coarse text scan, not a Kotlin parser: it walks
each `fun` declaration, takes the parameter list, locates the body by brace
matching, and reports parameters whose identifier never appears there.

Usage:
    python tools/audit_unused_params.py <dir-or-file> [...]
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

FUN = re.compile(r"\bfun\s+(?:<[^>]*>\s*)?([A-Za-z_][\w]*)\s*\(")
KEYWORDS = {
    "val",
    "var",
    "in",
    "out",
    "where",
    "return",
    "if",
    "else",
    "true",
    "false",
    "null",
    "this",
    "super",
}


def strip_comments(text: str) -> str:
    """Blank out // and /* */ comments, preserving offsets and newlines.

    Offsets must survive so that reported line numbers match the source file.
    String literals are copied through untouched.
    """
    out = []
    i = 0
    n = len(text)

    def blank(chunk: str) -> str:
        return "".join("\n" if c == "\n" else " " for c in chunk)

    while i < n:
        c = text[i]
        if c == '"' and text.startswith('"""', i):
            end = text.find('"""', i + 3)
            end = n if end < 0 else end + 3
            out.append(text[i:end])
            i = end
        elif c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    j += 1
                    break
                j += 1
            out.append(text[i:j])
            i = j
        elif c == "/" and text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(blank(text[i:j]))
            i = j
        elif c == "/" and text.startswith("/*", i):
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(blank(text[i:j]))
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


def match_close(text: str, open_index: int) -> int:
    """Given index of '(' or '{', return index of its partner, or -1."""
    opener = text[open_index]
    closer = {"(": ")", "{": "}", "<": ">"}[opener]
    depth = 0
    i = open_index
    n = len(text)
    while i < n:
        c = text[i]
        if c == '"' and text.startswith('"""', i):
            end = text.find('"""', i + 3)
            i = n if end < 0 else end + 3
            continue
        if c == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    break
                i += 1
            i += 1
            continue
        if c == opener:
            depth += 1
        elif c == closer:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def split_params(param_text: str) -> list[tuple[str, str]]:
    """Split a parameter list at top-level commas -> [(name, default_text)]."""
    parts, depth, current = [], 0, []
    for c in param_text:
        if c in "(<[{":
            depth += 1
        elif c in ")>]}":
            depth -= 1
        if c == "," and depth == 0:
            parts.append("".join(current))
            current = []
        else:
            current.append(c)
    if current:
        parts.append("".join(current))

    params: list[tuple[str, str]] = []
    for raw in parts:
        decl, _, default = raw.partition("=")
        decl = decl.strip()
        if not decl:
            continue
        name_match = re.search(r"([A-Za-z_][\w]*)\s*(?::|$)", decl)
        if not name_match:
            continue
        name = name_match.group(1)
        if name in KEYWORDS:
            continue
        params.append((name, default.strip()))
    return params


def audit_file(path: Path) -> list[tuple[str, int, str, str]]:
    raw = path.read_text(encoding="utf-8", errors="replace")
    text = strip_comments(raw)
    findings = []
    for m in FUN.finditer(text):
        fname = m.group(1)
        paren_open = m.end() - 1
        paren_close = match_close(text, paren_open)
        if paren_close < 0:
            continue
        params = split_params(text[paren_open + 1 : paren_close])
        if not params:
            continue
        rest = text[paren_close + 1 :]
        # Locate the first brace that is not inside parentheses/brackets, and
        # the first top-level `=` before it: `= expr` is an expression body,
        # `{` is a block body.
        brace = -1
        eq = -1
        depth = 0
        for offset, c in enumerate(rest):
            if c in "([":
                depth += 1
            elif c in ")]":
                depth = max(0, depth - 1)
            elif depth == 0 and c == "=" and eq < 0:
                eq = offset
            elif depth == 0 and c == "{":
                brace = offset
                break
            elif depth == 0 and c == "\n" and eq >= 0:
                # A one-line expression body with no trailing lambda.
                break
        if eq >= 0 and (brace < 0 or eq < brace):
            # Expression body. A trailing lambda (`= of(...) { ... }`) is part
            # of it, so extend past the lambda's closing brace and any chained
            # call on the following lines.
            body_start = paren_close + 1
            body_end = paren_close + 1 + (len(rest) if brace < 0 else brace)
            if brace >= 0:
                lambda_close = match_close(text, paren_close + 1 + brace)
                if lambda_close > 0:
                    body_end = lambda_close + 1
                    tail = text[body_end:]
                    continuation = (".", "?.", "?.let", "catch", "} catch", "finally", "} finally", "else", "} else")
                    for line in tail.splitlines():
                        stripped = line.strip()
                        if stripped.startswith(continuation):
                            body_end += len(line) + 1
                        else:
                            break
        elif brace >= 0:
            body_open = paren_close + 1 + brace
            body_close = match_close(text, body_open)
            if body_close < 0:
                continue
            body_start, body_end = body_open, body_close
        else:
            continue
        body = text[body_start:body_end]
        line_no = raw[: m.start()].count("\n") + 1
        for pname, default in params:
            if re.search(rf"\b{re.escape(pname)}\b", body):
                continue
            # A default that names another parameter is legitimate coupling.
            findings.append((fname, line_no, pname, default))
    return findings


def main(argv: list[str]) -> int:
    targets: list[Path] = []
    for arg in argv:
        p = Path(arg)
        if p.is_dir():
            targets.extend(sorted(p.rglob("*.kt")))
        elif p.suffix == ".kt":
            targets.append(p)
    total = 0
    for path in targets:
        findings = audit_file(path)
        if not findings:
            continue
        total += len(findings)
        print(f"\n{path}")
        for fname, line, pname, default in findings:
            shown = f" (default `{default}`)" if default else ""
            print(f"  {path.name}:{line}  fun {fname}(...)  unused param `{pname}`{shown}")
    print(f"\nTOTAL unused parameter declarations: {total}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
