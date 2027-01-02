# Paperquiet releases

Public releases ship as `net.maxritter.paperquiet.direct` signed with the pinned certificate:

```text
31479f86ba3c929a739b0552bb64acdf230304993d3ee90b1dbb3628570f53be
```

The `personal` package (`net.maxritter.paperquiet`) cannot update a public installation.

## 1. Release checklist

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`. Play builds derive `versionCode + 1` (closed beta, `-beta`) and `versionCode + 2` (regular Play), so leave room between releases.
2. Add one matching `## <versionName> – YYYY-MM-DD` entry at the top of `CHANGELOG.md`.
3. Follow the preview and secret boundaries in [PRODUCT.md](../PRODUCT.md) and [CONTRIBUTING.md](../CONTRIBUTING.md).
4. Publish the README, website screenshots and store listing only when they describe the build users can install.

## 2. Verify

CI and release jobs verify:
- Unit tests and lint across `debug`, `personal`, `website` and `play`.
- Signed APK invariants: `minSdk 29`, `targetSdk 37`, pinned certificate (on publish), 16 KB ELF alignment, zero forbidden permissions (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SYSTEM_ALERT_WINDOW`, `WRITE_SECURE_SETTINGS`, `PACKAGE_USAGE_STATS`), and zero secret strings.
- Android 15–17 emulator smoke matrix and full site verification.

## 3. Dry run

Trigger **Release** (`.github/workflows/release.yml`) from `main` via `workflow_dispatch` with `dry_run: true`:

| Input | Default | Effect |
| --- | --- | --- |
| `version` | *(required)* | Exact `versionName` from `app/build.gradle.kts` |
| `dry_run` | `true` | Audits build, changelog and test-signed APK without signing secrets, tags or release |
| `prerelease` | `false` | Marks the GitHub Release as a pre-release |
| `play_closed_beta` | `true` | Passes `-PclosedBeta=true` to the Play AAB build |
| `build_play_aab` | `false` | Uploads the Play AAB as a workflow artifact (skipped on dry runs) |

## 4. Publish

With `dry_run: false`, `publish` signs the APK in the protected `website-release` environment, verifies all invariants, creates immutable tag `v<version>`, and publishes the GitHub Release with `Paperquiet-<version>.apk` and `.sha256`.

## 5. Optional Play bundle

Setting `build_play_aab: true` builds and uploads a signed (or unsigned if upload secrets are unset) AAB as a GitHub Actions artifact. Publishing that AAB to Google Play tracks happens as a separate upload step.

## 6. Signing and external-service constraints

- **Secrets (`website-release`):** `APK_KEYSTORE_B64` (PKCS12, alias `paperquiet`), `APK_KEYSTORE_PASSWORD`, plus optional `PLAY_UPLOAD_KEYSTORE_B64` and `PLAY_UPLOAD_KEYSTORE_PASSWORD`. Rotating the APK key breaks in-place updates.
- **Weather API terms:** Optional Weather calls the public [Open-Meteo](https://open-meteo.com/en/terms) API, which is **non-commercial only** (10,000 requests/day). Move to a commercial plan behind a small proxy or self-host before any commercial tier.
