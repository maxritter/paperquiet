## Summary

<!-- Explain why this change is needed and what changed. -->

## Verification

- [ ] `./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintPersonal :app:lintWebsite :app:lintPlay`
- [ ] `./gradlew -PclosedBeta=true :app:assembleWebsite :app:assemblePersonal :app:assembleSandbox :app:bundlePlay`
- [ ] English (`values/`) and German (`values-de/`) strings remain in sync (if UI copy changed)
- [ ] Verified on an Android 15–17 device or emulator (state model & Android version below if applicable)

## Device / notes (optional)

<!-- Device model, Android version, or screenshots without personal calendar/app lists. -->
