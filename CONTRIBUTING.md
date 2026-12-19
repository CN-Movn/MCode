# Contributing to MCode

Thank you for your interest in contributing!

MCode is an independent fork of [AndCode](https://github.com/yuga-hashimoto/and-code) (MIT).
Please keep that upstream attribution intact when reusing code or documentation.

## Getting Started

1. Fork `CN-Movn/MCode`
2. Create a feature branch: `git checkout -b feat/your-feature`
3. Make your changes
4. Run the relevant checks locally, e.g. `./gradlew :app:testFdroidDebugUnitTest :app:assembleFdroidDebug "-Pandcode.fdroidBuild=true"`
5. Commit with a clear message following [Conventional Commits](https://www.conventionalcommits.org/)
6. Push and open a Pull Request against `master`

## Commit Message Convention

All commits must follow [Conventional Commits](https://www.conventionalcommits.org/):

```
<type>(<scope>): <description>
```

Types: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`

Examples:
- `feat: add voice input support`
- `fix(chat): resolve SSE reconnection loop`
- `chore: bump dependencies`

The repository does not currently ship GitHub Actions workflows; run the relevant Gradle tasks locally before opening a PR.

## Development Setup

- **JDK 17** (Temurin recommended)
- **Android SDK** (compileSdk 36)
- **Python 3** (for runtime asset generation)
- Network access on first build (downloads Termux packages)

## Project Structure

```
app/src/main/java/com/yugahashimoto/andcode/
├── core/          # Cross-cutting APIs, storage, security, diagnostics
├── data/          # API clients, repositories, models, settings
├── feature/       # Chat, workspace, settings, schedules, assistant and more
├── runtime/       # On-device PRoot runtime and agent targets
├── startup/       # App startup initializers
└── ui/            # Jetpack Compose screens, theme and components
```

## Code Style

- Kotlin with Jetpack Compose
- Follow existing patterns in the codebase
- No comments unless explaining non-obvious logic
- Prefer immutable data classes and sealed interfaces

## Pull Request Guidelines

- Keep PRs focused on a single change
- Include tests for new functionality
- Ensure the relevant tests and debug build pass locally before submitting
- Update documentation if behavior changes
- Screenshots for UI changes are appreciated

## Reporting Issues

- Use the [GitHub issue tracker](https://github.com/CN-Movn/MCode/issues)
- Include device model, Android version, and app version
- For connection issues, note whether you're using local runtime or remote
- For security vulnerabilities, please follow [SECURITY.md](SECURITY.md) instead of opening a public issue

## Code of Conduct

Participation in this project is governed by the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

By contributing, you agree that your contributions will be licensed under the MIT License.
