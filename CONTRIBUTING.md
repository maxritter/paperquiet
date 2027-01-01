# Contributing to Paperquiet

All source contributions are licensed under [GNU GPL v3.0](LICENSE). Open an issue first for larger UX or scope changes.

## Boundaries

- Follow [PRODUCT.md](PRODUCT.md) for privacy, excluded Android permissions, reachable system apps and public-preview restrictions.
- Keep the three package IDs in [docs/building.md](docs/building.md) separated.
- Keep keystores, `.p12`/`.jks` files, passwords, merchant tokens and customer keys out of Git.

## Conventions

- Write idiomatic Kotlin and Jetpack Compose in the flat `net.maxritter.paperquiet` package.
- Keep English (`app/src/main/res/values/`) and German (`app/src/main/res/values-de/`) strings in sync; `ResourceTest` checks parity.
- Follow [DESIGN.md](DESIGN.md) for touch targets, semantics, large font scales and wide layouts.
- Keep pull requests focused on one change, and delete dead code, strings or assets your change replaces.

## Verification and pull requests

SDK prerequisites and verification commands live in [docs/building.md](docs/building.md). Before opening a pull request:

1. Run debug unit tests and lint for `debug`, `personal`, `website` and `play` (see [docs/building.md](docs/building.md#verification)).
2. Add or update unit tests in `app/src/test/` for behavior changes.
3. For service, grayscale, haptic or launcher changes, verify on an Android 15–17 device or emulator and note the Android version and model.
4. State **why** the change is needed, **what** changed, and **how** you verified it.
