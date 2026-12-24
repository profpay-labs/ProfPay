"""Check data imports and infrastructure references in production UI sources."""

import os
from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
TEST_SOURCE_SET = re.compile(r"(?:androidTest|test|screenshotTest)(?:[A-Z]|$)")
IDENTIFIER = r"(?:`[^`\n]+`|[^\W\d][\w$]*)"
DIRECTIVE = re.compile(
    rf"(?m)(?:^|(?<=;))[ \t]*(?P<kind>package|import)\s+(?:static\s+)?"
    rf"(?P<target>{IDENTIFIER}(?:\s*\.\s*(?:{IDENTIFIER}|\*))*)"
)
NON_CODE = re.compile(
    r'''//[^\n]*|/\*|"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`[^`\n]+`'''
)
BLOCK_DELIMITER = re.compile(r"/\*|\*/")
INFRASTRUCTURE = re.compile(
    r"\b(?:com\s*\.\s*profpay\s*\.\s*core\s*\.\s*(?:tron|database)|"
    r"android\s*\.\s*database\s*\.\s*sqlite|androidx\s*\.\s*room|"
    r"org\s*\.\s*tron\s*\.\s*trident|io\s*\.\s*grpc)\s*\."
)


def block_comment_end(source: str, offset: int) -> int:
    depth = 1
    for delimiter in BLOCK_DELIMITER.finditer(source, offset):
        depth += 1 if delimiter[0] == "/*" else -1
        if depth == 0:
            return delimiter.end()

    return len(source)


def mask_non_code(source: str) -> str:
    """Preserve line numbers while skipping comments and string contents."""
    parts = []
    offset = 0

    while token := NON_CODE.search(source, offset):
        parts.append(source[offset:token.start()])
        offset = token.end()

        if token[0].startswith("`"):
            parts.append(token[0])
        else:
            if token[0] == "/*":
                offset = block_comment_end(source, offset)
            parts.append(re.sub(r"[^\n]", " ", source[token.start():offset]))

    parts.append(source[offset:])
    return "".join(parts)


def production_sources():
    paths = subprocess.check_output(
        ["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard", "--", "*.kt", "*.java"],
        cwd=ROOT,
    )

    for relative in sorted(set(os.fsdecode(paths).split("\0")) - {""}):
        path = Path(relative)
        if "src" not in path.parts[:-2]:
            continue

        source_set = path.parts[path.parts.index("src") + 1]
        if not TEST_SOURCE_SET.match(source_set) and (ROOT / path).is_file():
            yield path


def source_violations(path: Path, source: str) -> tuple[bool, list[str]]:
    code = mask_non_code(source)
    directives = [
        (match, ".".join(part.strip().strip("`") for part in match["target"].split(".")))
        for match in DIRECTIVE.finditer(code)
    ]
    presentation = "presentation" in path.parts[:-1] or any(
        match["kind"] == "package" and "presentation" in target.split(".")
        for match, target in directives
    )
    feature = path.parts[0] == "feature"
    if not (presentation or feature):
        return False, []

    violations = []

    def report(offset: int, reason: str) -> None:
        line = source.count("\n", 0, offset) + 1
        violations.append(f"{path.as_posix()}:{line}: {reason}")

    for match, target in directives:
        if match["kind"] != "import":
            continue

        if target.startswith("com.profpay.data."):
            report(match.start(), f"direct data import {target}")
        if INFRASTRUCTURE.search(target):
            report(match.start(), f"direct infrastructure import {target}")

    body = DIRECTIVE.sub(lambda match: re.sub(r"[^\n]", " ", match[0]), code)
    for match in INFRASTRUCTURE.finditer(body):
        report(match.start(), "direct infrastructure reference")

    return True, violations


def main() -> int:
    checked = 0
    violations = []

    for path in production_sources():
        source = (ROOT / path).read_text(encoding="utf-8-sig")
        scanned, errors = source_violations(path, source)
        checked += int(scanned)
        violations.extend(errors)

    if violations:
        print("\n".join(violations), file=sys.stderr)
        return 1

    print(f"Checked imports in {checked} production UI source files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
