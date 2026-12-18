# Sky Vault

[![Codecov](https://codecov.io/gh/AstroNexis/sky-observatory/branch/master/graph/badge.svg)](https://codecov.io/gh/AstroNexis/sky-observatory)
[![Build](https://github.com/AstroNexis/sky-observatory/actions/workflows/observatory.yml/badge.svg)](https://github.com/AstroNexis/sky-observatory/actions/workflows/observatory.yml)
[![Tests](https://github.com/AstroNexis/sky-observatory/actions/workflows/test.yml/badge.svg)](https://github.com/AstroNexis/sky-observatory/actions/workflows/test.yml)
[![Benchmark](https://github.com/AstroNexis/sky-observatory/actions/workflows/benchmark.yml/badge.svg)](https://github.com/AstroNexis/sky-observatory/actions/workflows/benchmark.yml)

An open-source astronomy SDK and Android sky viewer, built on top of
[SuperNOVAS](https://github.com/Sigmyne/SuperNOVAS) for the calculation
layer.

The built-in solar-system catalog covers the main bodies; the Android viewer
also includes naked-eye stars and all 88 IAU constellations.

The Android sky viewer also includes a bright-star catalog and the 88 IAU
constellations. Dataset versions, sources, licenses, and astrometric limitations
are documented in [Astronomical catalog data](docs/astronomical-catalogs.md).

> App code should go through the `api` module, not into engine internals.
> That boundary is intentional.

## What's inside

| Module | What it does |
|---|---|
| `api` | Public SDK contracts - the surface callers should use |
| `engine` | Positioning, validation, coordinate math |
| `native` | JNI bridge to SuperNOVAS (C++) |
| `sky-observatory` | Android app - rendering, camera, touch input |
| `location` | Fused location provider integration |
| `benchmark` | Performance tests |
| `sample-test` | Demo / integration smoke-test app |

## Quick start

```java
EngineInitializer.register();
AstroSdk.initialize();
AstroEngine engine = AstroSdk.getEngine();
PositionResult result = engine.calculatePosition(target, observer, time);
```

That's it. Everything else - provider setup, native loading, object
graph wiring - happens behind the SDK boundary.

## Build & test

```bash
./gradlew :sky-observatory:assembleDebug
./gradlew test
./gradlew :api:test :engine:test :native:test
```

## Project structure

The repo is a standard Android multi-module Gradle project. Each module
has its own `build.gradle.kts`, unit tests live under `src/test/java`,
and the native code lives in `native/src/main/cpp/`.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Short version: keep PRs small,
keep app code on the `api` surface, and don't duplicate math that
already lives in the native layer.

## License

Apache 2.0 - see [LICENSE](LICENSE).
