"""Reject direct data-layer imports in production presentation sources."""

import os
from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
DEALS_VIEW_MODEL = (
    "app/src/main/java/com/profpay/wallet/presentation/viewmodel/"
    "smartcontract/GetSmartContractViewModel.kt"
)
DEALS_IMPORT = "com.profpay.data.contract.repository.DealsStore"
TEST_SOURCE_SET = re.compile(r"(?:androidTest|test|screenshotTest)(?:[A-Z]|$)")
IDENTIFIER = r"(?:`[^`\n]+`|[^\W\d][\w$]*)"
DIRECTIVE = re.compile(
    rf"(?m)(?:^|(?<=;))[ \t]*(?P<kind>package|import)\s+(?P<static>static\s+)?"
    rf"(?P<target>{IDENTIFIER}(?:\s*\.\s*(?:{IDENTIFIER}|\*))*)"
    rf"(?P<alias>[ \t]+as[ \t]+{IDENTIFIER})?"
)
NON_CODE = re.compile(
    r'''//[^\n]*|/\*|"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`[^`\n]+`'''
)
BLOCK_DELIMITER = re.compile(r"/\*|\*/")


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


def main() -> int:
    checked = 0
    violations = []

    for path in production_sources():
        source = (ROOT / path).read_text(encoding="utf-8-sig")
        directives = [
            (match, ".".join(part.strip().strip("`") for part in match["target"].split(".")))
            for match in DIRECTIVE.finditer(mask_non_code(source))
        ]
        in_presentation = "presentation" in path.parts[:-1] or any(
            match["kind"] == "package" and "presentation" in target.split(".")
            for match, target in directives
        )
        if not in_presentation:
            continue

        checked += 1
        for match, target in directives:
            if match["kind"] != "import" or not target.startswith("com.profpay.data."):
                continue

            if (
                path.as_posix() == DEALS_VIEW_MODEL and target == DEALS_IMPORT
                and match["alias"] is None and match["static"] is None
            ):
                continue

            line = source.count("\n", 0, match.start()) + 1
            violations.append(f"{path.as_posix()}:{line}: direct data import {target}")

    if violations:
        print("\n".join(violations), file=sys.stderr)
        return 1

    print(f"Checked imports in {checked} presentation source files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
