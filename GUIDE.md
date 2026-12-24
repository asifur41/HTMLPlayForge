# HTMLPlayForge quick notes

The full step-by-step process (with "what you should see", "what you should not see" and "how to fix")
was given to you in the chat. This file is only a short reminder.

1. Unpack the zip into your repo (the hidden `.github` folder must be in the repo root).
2. `bash scripts/verify_repo.sh` -> must print VERIFIED.
3. Make the signing key once (`keytool ...`) and set the four secrets:
   KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
4. `bash scripts/doctor.sh` -> checks folder, workflow file, login, secrets and shows the last builds.
5. `bash ci.sh "message"` -> commit, push, wait, print BUILD SUCCEEDED or the error lines.
6. Release: bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then
   `git tag vX.Y.Z` and `git push origin vX.Y.Z` (tag must equal the new versionName).

The COMMUNITY and REVIEW links (`utils/LinkOpener.kt`) are already set to their real addresses.
Keep a safe copy of release.jks. Never put it in git or in a chat.
`htmlplayforge-v1.1.0.patch` in the repo root was already applied to this code; it is kept only
as a record and can be deleted once you no longer need it.
