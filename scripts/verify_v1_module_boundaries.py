#!/usr/bin/env python3
"""MCode v1.0 architecture guard: module dependency and source boundaries.

This script uses only the Python standard library and is designed to run on
Windows and POSIX hosts. It prints PASS/FAIL checks for:

1. Required v1.0 Gradle modules being registered in settings.gradle.kts.
2. Project dependency declarations in each module's build.gradle.kts matching
   an explicit per-module allowlist (all configurations, including
   api/implementation/testImplementation/debugImplementation/etc. are checked).
3. Pure Kotlin/JVM modules (:core:model, :core:common) using the Kotlin/JVM
   plugin, declaring no Android/AndroidX dependency coordinates, and not
   referencing Android/AndroidX APIs in src/main/**/*.kt.
4. v1 library/feature module src/main/**/*.kt not referencing the legacy
   com.yugahashimoto.andcode package (app, agentdisplay, and benchmark are
   excluded because they intentionally live in that package).
5. :feature:shell src/main/**/*.kt not referencing concrete runtime packages
   (com.movn.mcode.runtime.*) or the app package.

The optional heuristic check for demo quota/plan text is intentionally omitted
because free-form text matching is prone to false positives; boundary rules
are the authoritative guard. No waivers are configured for legacy package use.
"""

from __future__ import annotations

import argparse
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, FrozenSet, Iterable, List, Optional, Sequence, Tuple


@dataclass(frozen=True)
class ModuleBoundaryRule:
    """Allowed project(":...") dependencies and why the boundary exists."""

    allowed_project_dependencies: FrozenSet[str]
    rationale: str
    forbid_legacy_package: bool = True


MODULE_RULES: Dict[str, ModuleBoundaryRule] = {
    ":app": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset(
            {":core:model", ":core:common", ":core:designsystem", ":feature:shell", ":agentdisplay", ":benchmark"}
        ),
        rationale="Android application entry; may depend on v1 modules and build helpers, never external runtime modules.",
        forbid_legacy_package=False,
    ),
    ":agentdisplay": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset(),
        rationale="Standalone Java helper APK embedded as an app asset; no project dependencies.",
        forbid_legacy_package=False,
    ),
    ":benchmark": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset(),
        rationale="Baseline Profile target module; targets :app without a Gradle project dependency.",
        forbid_legacy_package=False,
    ),
    ":core:model": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset(),
        rationale="Pure Kotlin/JVM leaf domain-model module; no project dependencies.",
    ),
    ":core:common": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset({":core:model"}),
        rationale="Pure Kotlin/JVM utility module; may only use pure core:model types.",
    ),
    ":core:designsystem": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset({":core:model", ":core:common"}),
        rationale="UI design system; may use Compose/AndroidX but never runtime, feature or app modules.",
    ),
    ":feature:shell": ModuleBoundaryRule(
        allowed_project_dependencies=frozenset(
            {":core:model", ":core:common", ":core:designsystem"}
        ),
        rationale="Feature UI shell; may depend on core modules, never concrete runtime implementations or app.",
    ),
}

REQUIRED_MODULES: Tuple[str, ...] = tuple(MODULE_RULES.keys())
PURE_JVM_MODULES: FrozenSet[str] = frozenset({":core:model", ":core:common"})

# Intentionally empty. Any legacy package use in a v1 module is a boundary
# violation and should be reported to the architecture owner instead of being
# silently waived here. Keys would be (relative_posix_path, line_number).
LEGACY_PACKAGE_WAIVERS: Dict[Tuple[str, int], str] = {}

LEGACY_PACKAGE_RE = re.compile(r"\bcom\.yugahashimoto\.andcode\b")

# android./androidx. used as a top-level package reference (import or fully
# qualified usage). The lookbehind avoids matching package segments such as
# "com.example.android.Foo".
PURE_JVM_ANDROID_RE = re.compile(r"(?<![A-Za-z0-9_.$])(?:android|androidx)\.[A-Za-z_]")

ANDROID_PLUGIN_RE = re.compile(
    r"""\bid\s*\(\s*["'](?:com\.android\.[A-Za-z0-9_.-]+|org\.jetbrains\.kotlin\.android)["']\s*\)"""
    r"""|\bkotlin\s*\(\s*["']android["']\s*\)"""
)
JVM_PLUGIN_RE = re.compile(
    r"""\bid\s*\(\s*["']org\.jetbrains\.kotlin\.jvm["']\s*\)"""
    r"""|\bkotlin\s*\(\s*["']jvm["']\s*\)"""
)
ANDROID_COORDINATE_RE = re.compile(
    r"""["']((?:androidx|android|com\.android|com\.google\.android)\.[^"']*:[^"']*)["']"""
)

# Matches implementation(project(":x")), api(project(path = ":x")),
# "githubImplementation"(project(":x")), etc. The configuration prefix is
# optional so unusual declarations are still caught by the module allowlist.
PROJECT_DEP_RE = re.compile(
    r"""(?:(?P<config>["']?[A-Za-z_][A-Za-z0-9_.]*["']?)\s*\(\s*)?"""
    r"""project\s*\(\s*(?:path\s*=\s*)?["'](?P<module>:[^"']+)["']\s*\)"""
)

# Feature source code must not reference concrete runtime namespaces.
FEATURE_FORBIDDEN_RUNTIME_RE = re.compile(
    r"\bcom\.movn\.mcode\.runtime(?:\.[A-Za-z_][A-Za-z0-9_]*)*"
)
FEATURE_FORBIDDEN_APP_RE = re.compile(r"\bcom\.movn\.mcode\.app\b")

INCLUDE_CALL_RE = re.compile(r"\binclude\s*\(([^)]*)\)", re.DOTALL)
QUOTED_STRING_RE = re.compile(r"""["']([^"']+)["']""")


def configure_console() -> None:
    """Avoid UnicodeEncodeError on Windows consoles with legacy code pages."""
    for stream in (sys.stdout, sys.stderr):
        reconfigure = getattr(stream, "reconfigure", None)
        if reconfigure is not None:
            try:
                reconfigure(errors="replace")
            except (ValueError, OSError):
                pass


def read_text_file(path: Path) -> Tuple[Optional[str], Optional[str]]:
    """Read a file as UTF-8 (BOM tolerated), normalizing CRLF/CR to LF."""
    try:
        raw = path.read_bytes()
    except OSError as exc:
        return None, str(exc)
    text = raw.decode("utf-8-sig", errors="replace")
    return text.replace("\r\n", "\n").replace("\r", "\n"), None


def line_number(text: str, index: int) -> int:
    return text.count("\n", 0, index) + 1


def mask_kotlin_source(text: str, mask_strings: bool) -> str:
    """Blank out Kotlin/Gradle comments (and optionally string/char content).

    Offsets and newlines are preserved so diagnostics keep accurate line
    numbers. Nested block comments and raw triple-quoted strings are handled.
    """
    chars = list(text)
    length = len(text)

    def blank(start: int, end: int) -> None:
        for pos in range(start, end):
            if chars[pos] != "\n":
                chars[pos] = " "

    i = 0
    while i < length:
        if text.startswith('"""', i):
            start = i
            i += 3
            while i < length and not text.startswith('"""', i):
                i += 1
            if i < length:
                i += 3
            if mask_strings:
                blank(start, i)
            continue
        if text[i] == '"':
            start = i
            i += 1
            while i < length:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                if text[i] == "\n":
                    break
                i += 1
            if mask_strings:
                blank(start, min(i, length))
            continue
        if text[i] == "'":
            start = i
            i += 1
            while i < length:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                if text[i] == "\n":
                    break
                i += 1
            if mask_strings:
                blank(start, min(i, length))
            continue
        if text.startswith("//", i):
            start = i
            while i < length and text[i] != "\n":
                i += 1
            blank(start, i)
            continue
        if text.startswith("/*", i):
            start = i
            depth = 1
            i += 2
            while i < length and depth > 0:
                if text.startswith("/*", i):
                    depth += 1
                    i += 2
                elif text.startswith("*/", i):
                    depth -= 1
                    i += 2
                else:
                    i += 1
            blank(start, min(i, length))
            continue
        i += 1
    return "".join(chars)


def display_path(path: Path, root: Path) -> str:
    try:
        return path.relative_to(root).as_posix()
    except ValueError:
        return path.as_posix()


def module_directory(root: Path, module: str) -> Path:
    return root.joinpath(*module.lstrip(":").split(":"))


def parse_included_modules(settings_text: str) -> List[str]:
    masked = mask_kotlin_source(settings_text, mask_strings=False)
    modules: List[str] = []
    for call in INCLUDE_CALL_RE.finditer(masked):
        for quoted in QUOTED_STRING_RE.finditer(call.group(1)):
            name = quoted.group(1)
            if not name.startswith(":"):
                name = ":" + name
            if name not in modules:
                modules.append(name)
    return modules


def extract_project_dependencies(build_text: str) -> List[Tuple[int, str, str]]:
    masked = mask_kotlin_source(build_text, mask_strings=False)
    dependencies: List[Tuple[int, str, str]] = []
    for match in PROJECT_DEP_RE.finditer(masked):
        config = (match.group("config") or "<unknown>").strip("\"'")
        dependencies.append(
            (line_number(masked, match.start()), config, match.group("module"))
        )
    return dependencies


def load_module_main_sources(
    module_dir: Path, root: Path
) -> Tuple[bool, List[Tuple[str, str]], List[str]]:
    main_dir = module_dir / "src" / "main"
    if not main_dir.is_dir():
        return False, [], []
    entries: List[Tuple[str, str]] = []
    errors: List[str] = []
    for path in sorted(p for p in main_dir.rglob("*.kt") if p.is_file()):
        rel = display_path(path, root)
        text, error = read_text_file(path)
        if error is not None:
            errors.append(f"{rel}: {error}")
            continue
        entries.append((rel, mask_kotlin_source(text, mask_strings=True)))
    return True, entries, errors


class Reporter:
    def __init__(self) -> None:
        self.passed = 0
        self.failed = 0

    def ok(self, label: str, detail: Optional[str] = None) -> None:
        self.passed += 1
        if detail:
            print(f"[PASS] {label} ({detail})")
        else:
            print(f"[PASS] {label}")

    def fail(self, label: str, details: Sequence[str]) -> None:
        self.failed += 1
        print(f"[FAIL] {label}")
        for detail in details:
            print(f"       - {detail}")


def source_summary(file_count: int, has_main: bool) -> str:
    if not has_main:
        return "0 Kotlin files; src/main not present"
    return f"{file_count} Kotlin file(s)"


def check_source_boundaries(
    reporter: Reporter,
    root: Path,
    module: str,
    module_dir: Path,
) -> None:
    has_main, entries, read_errors = load_module_main_sources(module_dir, root)
    if read_errors:
        reporter.fail(f"{module}: main Kotlin sources readable", read_errors)

    summary = source_summary(len(entries), has_main)

    legacy_violations: List[str] = []
    if MODULE_RULES[module].forbid_legacy_package:
        for rel, masked in entries:
            for match in LEGACY_PACKAGE_RE.finditer(masked):
                lineno = line_number(masked, match.start())
                if (rel, lineno) in LEGACY_PACKAGE_WAIVERS:
                    continue
                legacy_violations.append(
                    f"{rel}:{lineno}: legacy package reference "
                    "'com.yugahashimoto.andcode' is forbidden"
                )
        if legacy_violations:
            reporter.fail(
                f"{module}: main sources do not reference legacy com.yugahashimoto.andcode",
                legacy_violations,
            )
        else:
            reporter.ok(
                f"{module}: main sources do not reference legacy com.yugahashimoto.andcode",
                summary,
            )

    if module in PURE_JVM_MODULES:
        android_violations: List[str] = []
        for rel, masked in entries:
            lines = masked.splitlines()
            reported_lines = set()
            for match in PURE_JVM_ANDROID_RE.finditer(masked):
                lineno = line_number(masked, match.start())
                if lineno in reported_lines:
                    continue
                reported_lines.add(lineno)
                snippet = lines[lineno - 1].strip() if 0 < lineno <= len(lines) else ""
                android_violations.append(
                    f"{rel}:{lineno}: forbidden Android/AndroidX API reference: {snippet}"
                )
        if android_violations:
            reporter.fail(
                f"{module}: pure JVM main sources are free of Android/AndroidX API references",
                android_violations,
            )
        else:
            reporter.ok(
                f"{module}: pure JVM main sources are free of Android/AndroidX API references",
                summary,
            )

    if module == ":feature:shell":
        feature_violations: List[str] = []
        for rel, masked in entries:
            for regex, message in (
                (
                    FEATURE_FORBIDDEN_RUNTIME_RE,
                    "runtime implementation package reference is forbidden",
                ),
                (
                    FEATURE_FORBIDDEN_APP_RE,
                    "app module/package reference is forbidden",
                ),
            ):
                for match in regex.finditer(masked):
                    lineno = line_number(masked, match.start())
                    feature_violations.append(
                        f"{rel}:{lineno}: {message}: {match.group(0)}"
                    )
        if feature_violations:
            reporter.fail(
                ":feature:shell: main sources do not reference concrete runtime implementations or app",
                feature_violations,
            )
        else:
            reporter.ok(
                ":feature:shell: main sources do not reference concrete runtime implementations or app",
                summary,
            )


def check_module_build_file(reporter: Reporter, root: Path, module: str) -> None:
    rule = MODULE_RULES[module]
    module_dir = module_directory(root, module)
    build_path = module_dir / "build.gradle.kts"
    rel_build = display_path(build_path, root)
    build_text, build_error = read_text_file(build_path)
    if build_error is not None:
        reporter.fail(
            f"{module}: build.gradle.kts readable",
            [f"{rel_build}: {build_error}"],
        )
        return

    allowed = ", ".join(sorted(rule.allowed_project_dependencies)) or "(none)"
    deps = extract_project_dependencies(build_text)
    dep_violations: List[str] = []
    for lineno, config, target in deps:
        if target not in rule.allowed_project_dependencies:
            dep_violations.append(
                f"{rel_build}:{lineno}: {config}(project(\"{target}\")) "
                f"is not allowed; allowed project deps: {allowed}"
            )
    if dep_violations:
        reporter.fail(
            f"{module}: project dependencies match allowed matrix",
            dep_violations,
        )
    else:
        if deps:
            detail = ", ".join(f"{config}->{target}" for _, config, target in deps)
        else:
            detail = f"none; allowed: {allowed}"
        reporter.ok(f"{module}: project dependencies match allowed matrix", detail)

    if module not in PURE_JVM_MODULES:
        return

    # Pure JVM modules must not apply Android plugins or declare Android(rx) coordinates.
    gradle_no_comments = mask_kotlin_source(build_text, mask_strings=False)
    plugin_violations: List[str] = []
    for match in ANDROID_PLUGIN_RE.finditer(gradle_no_comments):
        lineno = line_number(gradle_no_comments, match.start())
        plugin_violations.append(
            f"{rel_build}:{lineno}: Android plugin declaration '{match.group(0).strip()}' "
            "is forbidden in a pure JVM module"
        )
    if not JVM_PLUGIN_RE.search(gradle_no_comments):
        plugin_violations.append(
            f"{rel_build}: Kotlin/JVM plugin "
            'id("org.jetbrains.kotlin.jvm") is not applied'
        )
    if plugin_violations:
        reporter.fail(
            f"{module}: build uses pure Kotlin/JVM plugin configuration",
            plugin_violations,
        )
    else:
        reporter.ok(
            f"{module}: build uses pure Kotlin/JVM plugin configuration",
            "no Android plugin; kotlin.jvm applied",
        )

    coordinate_violations: List[str] = []
    for match in ANDROID_COORDINATE_RE.finditer(gradle_no_comments):
        lineno = line_number(gradle_no_comments, match.start())
        coordinate_violations.append(
            f"{rel_build}:{lineno}: Android dependency coordinate "
            f"'{match.group(1)}' is forbidden in a pure JVM module"
        )
    if coordinate_violations:
        reporter.fail(
            f"{module}: no Android/AndroidX dependency coordinates",
            coordinate_violations,
        )
    else:
        reporter.ok(
            f"{module}: no Android/AndroidX dependency coordinates",
            "pure JVM dependencies only",
        )


def main(argv: Optional[Sequence[str]] = None) -> int:
    configure_console()
    parser = argparse.ArgumentParser(
        description="Verify MCode v1.0 module dependency and source boundaries."
    )
    parser.add_argument(
        "--file",
        dest="settings_file",
        type=Path,
        default=None,
        help=(
            "Path to settings.gradle.kts. The repository root is its parent "
            "directory. Defaults to ../settings.gradle.kts relative to this script."
        ),
    )
    args = parser.parse_args(argv)

    if args.settings_file is not None:
        settings_path = args.settings_file.expanduser()
        if not settings_path.is_absolute():
            settings_path = Path.cwd() / settings_path
        settings_path = settings_path.resolve()
        if not settings_path.is_file():
            print(f"[FAIL] settings file not found: {settings_path}")
            print("")
            print("SUMMARY: 0 passed, 1 failed")
            print("RESULT: FAIL")
            return 1
        root = settings_path.parent
    else:
        root = Path(__file__).resolve().parent.parent
        settings_path = root / "settings.gradle.kts"

    if not root.is_dir():
        print(f"[FAIL] repository root not found: {root}")
        print("")
        print("SUMMARY: 0 passed, 1 failed")
        print("RESULT: FAIL")
        return 1

    print("MCode v1.0 module boundary verification")
    print(f"Repository root: {root}")
    print("")
    print("Project dependency allowlist:")
    for module, rule in MODULE_RULES.items():
        allowed = ", ".join(sorted(rule.allowed_project_dependencies)) or "(none)"
        kind = "pure JVM" if module in PURE_JVM_MODULES else "Android module"
        print(f"  {module:<20} [{kind}] -> {allowed}")
    print("")
    print(
        "Note: optional demo-quota/plan text heuristic scanning is not enabled; "
        "module boundary rules below are authoritative."
    )
    print("")

    reporter = Reporter()

    settings_text, settings_error = read_text_file(settings_path)
    if settings_error is not None:
        reporter.fail(
            "settings.gradle.kts registers all required v1 modules",
            [f"{display_path(settings_path, root)}: {settings_error}"],
        )
    else:
        included = parse_included_modules(settings_text)
        missing = [module for module in REQUIRED_MODULES if module not in included]
        if missing:
            reporter.fail(
                "settings.gradle.kts registers all required v1 modules",
                [f"missing include: {module}" for module in missing],
            )
        else:
            reporter.ok(
                "settings.gradle.kts registers all required v1 modules",
                ", ".join(REQUIRED_MODULES),
            )

    for module in REQUIRED_MODULES:
        check_module_build_file(reporter, root, module)
        module_dir = module_directory(root, module)
        check_source_boundaries(reporter, root, module, module_dir)

    print("")
    print(f"SUMMARY: {reporter.passed} passed, {reporter.failed} failed")
    if reporter.failed:
        print("RESULT: FAIL")
        return 1
    print("RESULT: PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
