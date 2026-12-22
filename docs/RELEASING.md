# Releasing noderaft

Pushing to `main` builds a **preview**. Every run of *Build (preview)* puts the Android, Windows and Linux files in its artifacts, *iPhone (preview)* the `.ipa`.
Nothing is published, and no installed app sees a preview.

A **release** is what installed apps offer as an update.

1. Add a short section for the version at the top of `CHANGELOG.md` (`## 1.6.0`, then `- ` lines). Put fixes in a single last line.
2. Set `appVersion` in `gradle.properties` to that version.
3. Run **Actions → Release → Run workflow**. This also works from the GitHub mobile app. Pushing a tag `v1.6.0` does the same.

The workflow builds the APK and publishes the release `v1.6.0`, using that changelog section as its notes. The Windows
installer, the Linux packages and the iPhone `.ipa` are attached to it as they finish (the iPhone one takes the longest).
Every installed app then shows the update card. To use quick notes instead of `CHANGELOG.md`, type them into the *notes* field of the form.
