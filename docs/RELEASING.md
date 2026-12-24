# Releasing

Releases must always be signed with the same key, or updates won't install over the old version. The key lives in one
repository secret, `SIGNING_KEY` (Settings › Secrets and variables › Actions): the PKCS12 key file as base64. Keep a copy
somewhere safe and never commit it.

1. Raise `versionCode` by 1 and set `versionName` in `app/build.gradle.kts`.
2. Commit, then `git tag v1.0.1 && git push origin v1.0.1`.
3. GitHub Actions builds, tests on two emulators, and publishes the signed APK.
