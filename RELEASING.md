# Releasing updates

The app looks at GitHub Releases of one repository (Config.kt: `GITHUB_REPO = "owner/repository"`).

1. Put your repository in `Config.kt`: `const val GITHUB_REPO = "owner/repository"`.
   For a private repository `GITHUB_TOKEN` is used to read releases; give the token read access to that repository only
   (a fine-grained token with "Contents: read"), because anyone can take the token out of the APK. A public repository needs no token.
2. Raise the version in `app/build.gradle.kts`: `versionCode` +1 and `versionName` (for example `1.0.1-beta`, later `1.0.1`).
3. Build the APK: Android Studio > Build > Generate Signed Bundle / APK > APK. **Always sign with the same keystore**:
   Android installs an update only if it is signed with the same key as the installed app.
4. GitHub > Releases > Draft a new release: tag `v1.0.1-beta` (the tag is the version), tick "pre-release" for betas,
   write the changes as a list (one line each, starting with `-`): they appear on the "What's new" screen, attach the `.apk` file, Publish.
5. On the phones: three dots > Check for updates.

Versions are compared as numbers; `1.0.0-beta` is older than `1.0.0`.
