"""Check production module boundaries and resolved Gradle classpaths."""

import argparse
import json
from pathlib import Path
import re
import sys


PRODUCTION_SCOPE = re.compile(r"(?:[a-z][A-Za-z0-9]*)?(?:Implementation|Api|CompileOnly|RuntimeOnly)")
PROCESSOR_SCOPE = re.compile(r"(?:ksp|kapt|annotationProcessor)(?:[A-Z]|$)")
TEST_SCOPE = re.compile(r"(?:androidTest|test|screenshotTest|testFixtures)(?:[A-Z]|$)")
REQUIRED_APP_CLASSPATHS = {
    variant + kind + "Classpath"
    for variant in ("debug", "staging", "release")
    for kind in ("Compile", "Runtime")
}
ANDROID_GRPC = "io.grpc:grpc-okhttp:"
NETTY_GRPC = ("io.grpc:grpc-netty:", "io.grpc:grpc-netty-shaded:")


def production_scope(name: str) -> bool:
    if (TEST_SCOPE.match(name) or PROCESSOR_SCOPE.match(name) or
            any(suffix in name for suffix in ("UnitTest", "AndroidTest", "ScreenshotTest", "TestFixtures"))):
        return False

    return name in {"implementation", "api", "compileOnly", "runtimeOnly"} or bool(PRODUCTION_SCOPE.fullmatch(name))


def layer(path: str) -> str:
    return path.split(":")[1]


def cycle_in(graph: dict[str, set[str]]) -> list[str]:
    visited = set()
    active = []

    def visit(path):
        if path in active:
            return active[active.index(path):] + [path]
        if path in visited:
            return []

        visited.add(path)
        active.append(path)
        for target in sorted(graph.get(path, set())):
            if cycle := visit(target):
                return cycle

        active.pop()
        return []

    for origin in sorted(graph):
        if cycle := visit(origin):
            return cycle

    return []


def violations(model: dict) -> list[str]:
    problems = []
    graph: dict[str, set[str]] = {}

    def add_edge(origin, target, scope):
        targets = graph.setdefault(origin, set())
        if target in targets:
            return

        targets.add(target)
        source_layer, target_layer = layer(origin), layer(target)
        forbidden = (
            target == ":app" or
            source_layer == "feature" and target_layer in {"feature", "data"} or
            source_layer == "domain" and target_layer != "domain"
        )
        if forbidden:
            problems.append(f"Forbidden production edge {origin} -> {target} ({scope})")

    for module in model["projects"]:
        for dependency in module["dependencies"]:
            if dependency.get("project") and production_scope(dependency["configuration"]):
                add_edge(module["path"], dependency["project"], dependency["configuration"])

    # WalletBackupDocuments exports models from :domain:user through :core:security.
    if any(module["path"] == ":core:security" for module in model["projects"]):
        public_export = any(
            dependency.get("project") == ":domain:user" and dependency["configuration"] == "api"
            for module in model["projects"] if module["path"] == ":core:security"
            for dependency in module["dependencies"]
        )
        if not public_export:
            problems.append(":core:security must export :domain:user with api")

    app_classpaths = set()
    for classpath in model["classpaths"]:
        origin, name = classpath["project"], classpath["configuration"]
        if TEST_SCOPE.match(name) or "UnitTest" in name or "AndroidTest" in name:
            continue

        if origin == ":app":
            app_classpaths.add(name)
            if name in {"debugRuntimeClasspath", "stagingRuntimeClasspath", "releaseRuntimeClasspath"}:
                libraries = classpath.get("externals")
                if libraries is not None and (
                    not any(item.startswith(ANDROID_GRPC) for item in libraries) or
                    any(item.startswith(NETTY_GRPC) for item in libraries)
                ):
                    problems.append(f":app {name}: OkHttp must be the only gRPC transport")

        for dependency in classpath["missing"]:
            problems.append(f'{origin} {name}: {dependency["requested"]} from {dependency["from"]}: {dependency["failure"]}')

        for edge in classpath.get("projectEdges", []):
            add_edge(edge["from"], edge["to"], name)

    for name in sorted(REQUIRED_APP_CLASSPATHS - app_classpaths):
        problems.append(f":app {name}: expected Gradle configuration is absent")

    if cycle := cycle_in(graph):
        problems.append("Production cycle: " + " -> ".join(cycle))

    return problems


def r8_violations(mapping: Path) -> list[str]:
    with mapping.open(encoding="utf-8") as lines:
        return [
            "Unexpected Vert.x network code retained by R8: " + line.split(" -> ", 1)[0]
            for line in lines if line.startswith(("io.vertx.core.http.", "io.vertx.core.net."))
        ]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("graph", type=Path)
    parser.add_argument("--release-mapping", type=Path)
    args = parser.parse_args()
    model = json.loads(args.graph.read_text(encoding="utf-8"))
    problems = violations(model)
    if args.release_mapping:
        problems.extend(r8_violations(args.release_mapping))

    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1

    print(f"Checked {len(model['classpaths'])} Gradle classpaths and production module boundaries.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
