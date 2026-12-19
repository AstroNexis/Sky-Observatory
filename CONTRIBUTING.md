# Contributing to Sky Observatory

Thank you for your interest in contributing to Sky Observatory! Contributions of all
kinds are welcome, including bug fixes, features, documentation, tests, and performance
improvements.

Sky Observatory is an evolving open-source astronomy project. We welcome pull requests
from the community and will review them as time allows. For substantial changes, opening
an issue first is recommended so we can discuss the approach and avoid duplicated work.
This is a suggestion, not a requirement: you are welcome to submit a pull request directly.

## Before You Start

- Check existing issues and pull requests to see whether the work is already being discussed.
- For large features or architectural changes, consider opening an issue to discuss the
  design before investing significant time.
- For small fixes, documentation updates, tests, and straightforward improvements, feel
  free to submit a pull request directly.

Please keep changes focused and explain the motivation behind them. There is no guarantee
that every proposal will be accepted, but all constructive contributions are welcome.

## A Note on Response Times

Sky Observatory is maintained by volunteers, so reviews and responses may take time.
Please be patient if you do not receive an immediate response. If a pull request needs
changes, maintainers will try to explain what should be adjusted.

## Types of Contributions

We welcome contributions such as:

- **Bug fixes** -- Reproducible fixes for application, rendering, calculation, and platform issues.
- **Features** -- Improvements to sky visualization, astronomical objects, observing tools,
  and other project capabilities.
- **Astronomical data and accuracy** -- Improvements to object data, coordinate handling,
  calculations, and scientific correctness, with reliable sources where applicable.
- **Performance** -- Optimizations that preserve correctness and usability.
- **Tests** -- Unit, integration, and regression tests.
- **Documentation** -- Improvements to the README, guides, comments, and developer documentation.
- **Maintenance** -- Dependency updates, build improvements, and code-quality fixes.

Small, focused pull requests are generally easier to review. For larger changes, provide
a clear summary of the design and divide the work into understandable commits where practical.

## Development Setup

### Prerequisites

- Android Studio (latest stable recommended)
- Android SDK (API level 26-35)
- NDK `27.2.12479018`
- Java 17 toolchain

Android Studio can set up most of this for you.

The native module depends on the SuperNOVAS Git submodule. Initialize it after
cloning the repository, or before building an existing checkout:

```bash
git submodule update --init --recursive
```

### Project Structure

The project is divided into 6 modules:

- **api/** -- API interface definitions
- **benchmark/** -- Performance testing and benchmarking
- **engine/** -- Core processing logic and astronomical calculations
- **native/** -- C++ components (SuperNOVAS integration)
- **sample-test/** -- Sample code and integration tests
- **sky-observatory/** -- Main Android app module (UI and application logic)

See the [root README](README.md) for a more detailed overview.

## Building

All commands below should be run from the project root.

### Debug APK

```bash
./gradlew :sky-observatory:assembleDebug
```

The APK can be found in `sky-observatory/build/outputs/apk/debug/`.

### SDK Modules

```bash
./gradlew :api:assembleDebug :engine:assembleDebug :native:assembleDebug
```

> **Note:** The native module requires NDK `27.2.12479018`. Install it via Android Studio's
> SDK Manager or with:
> ```bash
> $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "ndk;27.2.12479018"
> ```

## Running Tests

### Unit Tests

```bash
./gradlew test
```

To target specific SDK modules:

```bash
./gradlew :api:test :engine:test :native:test
```

### Instrumented Tests

Requires a connected device or emulator (API 29 recommended):

```bash
./gradlew connectedDebugAndroidTest
```

## Submitting Changes

1. Fork the repository and create a descriptive branch from `master`.
2. Make your changes, keeping them focused and straightforward to review.
3. Add or update tests when behavior changes or a bug is fixed.
4. Run the relevant tests and build checks before submitting.
5. Open a pull request against `master` with a clear description of the problem,
   the changes made, and the validation performed.
6. Respond to review feedback and update the pull request as needed.

Pull requests are welcome. Please do not worry about having a perfect first submission:
maintainers can help clarify feedback during review.

## Coding Style

We follow the [Google Java Style Guide](https://google.github.io/styleguide/javaguide.html)
for Java, and standard Kotlin conventions for Kotlin files:

- 100 character line wrap
- Do **not** prefix member variables with `m`
- Java 17 / Kotlin 2.0 features are available
