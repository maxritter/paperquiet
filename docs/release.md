# Paperquiet releases

Public releases use `net.maxritter.paperquiet.direct` signed with the pinned certificate:

```text
31479f86ba3c929a739b0552bb64acdf230304993d3ee90b1dbb3628570f53be
```

The `personal` package (`net.maxritter.paperquiet`) cannot update a public installation.

## Pre-release checklist

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`. Play builds derive `versionCode + 1` (closed beta, `-beta`) and `versionCode + 2` (regular Play), so raise the base code by at least 3 when shipping both to avoid collisions.
2. Add one matching `## <versionName> – YYYY-MM-DD` section at the top of `CHANGELOG.md`. The workflow extracts release notes from it and fails if missing, undated or duplicated.
3. Follow the preview and secret boundaries in [PRODUCT.md](../PRODUCT.md) and [CONTRIBUTING.md](../CONTRIBUTING.md).
4. **Release order:** Publish the updated `README.md` and Play Store listing only once the matching build ships (earlier v0.6.4 builds still declared legacy overlay and usage-stats permissions).
5. **Weather API terms:** Optional Weather calls the public [Open-Meteo](https://open-meteo.com/en/terms) API, which is **non-commercial only** (10,000 requests/day). Before any commercial tier, move to a commercial Open-Meteo plan behind a small proxy server (keys cannot stay secret in an open-source APK) or self-host an endpoint.

## Publish via GitHub Actions

Run **Release** (`.github/workflows/release.yml`) from `main` via `workflow_dispatch`:

| Input | Default | Effect |
| --- | --- | --- |
| `version` | *(required)* | Exact `versionName` from `app/build.gradle.kts` (e.g. `0.7.0`) |
| `dry_run` | `true` | Audits build, changelog and test-signed APK without signing secrets, tags or release |
| `prerelease` | `false` | Marks the GitHub Release as a pre-release |
| `play_closed_beta` | `true` | Passes `-PclosedBeta=true` to the Play AAB build (independent of `prerelease`) |
| `build_play_aab` | `false` | Uploads the Play AAB as a workflow artifact (skipped on dry runs; downloadable by signed-in GitHub users) |

## Signing and pipeline

The protected `website-release` environment stores `APK_KEYSTORE_B64` (PKCS12, alias `paperquiet`) and `APK_KEYSTORE_PASSWORD`, plus optional `PLAY_UPLOAD_KEYSTORE_B64` and `PLAY_UPLOAD_KEYSTORE_PASSWORD`. Rotating the APK key breaks in-place updates for existing users.

1. Full CI and Android 15–17 emulator matrix run first.
2. `preflight` validates `versionName`, `CHANGELOG.md`, and (on publishing runs) tag uniqueness, then builds a fresh unsigned APK from the same commit.
3. When `dry_run` is `false`, `publish` signs the APK and checks the pinned SHA-256 certificate, 16 KB ELF alignment, SDK levels, forbidden permissions and secrets. It then tags `v<version>` and publishes the GitHub Release with `Paperquiet-<version>.apk` and `.sha256`.
4. When `build_play_aab` is `true`, `play-aab` runs independently after `preflight` and uploads a signed AAB (or an unsigned AAB if Play upload secrets are unset).
