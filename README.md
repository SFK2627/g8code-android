# G8Code Android 1.0.0

Android Java/WebView project for the existing https://g8code.xyz/ learning platform. Package: `xyz.g8code.app`. It uses the live site, not a duplicated backend. The supplied website ZIP is not modified or deployed. No new student accounts or database migration required. Original launcher icon reused from the supplied website.

## Easiest build: GitHub Actions
1. Extract this ZIP. Create a separate private GitHub repository (e.g. `g8code-android`). Keep the website repository unchanged.
2. Upload the **contents** of the extracted folder, including the hidden `.github` folder (use GitHub Desktop or Git if the browser does not include hidden folders). `settings.gradle`, `app/` and `.github/` must be in the repository root. Commit to `main`.
3. Open Actions > Build G8Code Android > Run workflow (a push to main also starts it).
4. When the workflow succeeds, open the run and download `G8Code-Android-build` under Artifacts. Extract the artifact ZIP. `G8Code-test.apk` is a debug-signed test build; do not distribute it as the permanent production version. The unsigned AAB is not installable and is not ready for publishing.
5. Install the test APK on your own test device using normal Android installation. Keep Play Protect enabled. If replacing a test build signed by a different key, Android may require uninstalling the old build, which removes local app data.

## Local build (Windows, Mac or Linux)
Install Android Studio, JDK 17 and Android SDK Platform 35. Open this folder as a Gradle project. Use Gradle 8.9 (install it if Android Studio requests a local Gradle distribution; no wrapper JAR is included). Sync, select a test device, and Run. Alternatively use `gradle :app:assembleDebug` with Gradle 8.9. The output is `app/build/outputs/apk/debug/app-debug.apk`.

## Production release signing
Use Android Studio > Build > Generate Signed Bundle / APK to create and securely retain your own release keystore and produce signed APK and AAB. Alternatively add GitHub Actions repository secrets `G8_KEYSTORE_B64` (base64 encoded keystore), `G8_STORE_PASSWORD`, `G8_KEY_ALIAS`, `G8_KEY_PASSWORD` and run the workflow. The workflow will add `G8Code.apk` and `G8Code.aab`. Never commit the keystore or passwords. Reuse the same key and increase versionCode for updates. Check current Google Play target SDK and policy requirements before publishing. Debug builds from different CI runs may have different signatures.

## Included in source
- G8Code icon, launch/loading and connection-error UI, retry.
- Full-screen website area with no browser address bar; Android back and exit confirmation.
- Same HTTPS website and existing Firebase email/password login; local WebView storage and cookies.
- Portrait and landscape; Android 15 edge-to-edge system and keyboard insets; Android file picker, video fullscreen support.
- Same-origin HTTPS file saving through Android document picker and same-origin blob exports up to 20 MB (on compatible WebView). External HTTPS links open in the browser, including external file links. Redirecting downloads may need the browser.
- HTTPS-only main navigation, restricted origin/main-frame download bridge, mixed content blocked, WebView debugging disabled, camera/mic/location denied by default.
- No added ads, trackers, backend or permissions for monitoring students.

## Not yet implemented / requires testing
- Native background push notifications: existing G8Code web push requires browser PushManager and a service worker, which is not a reliable WebView background solution. Native FCM requires a registered Firebase Android application with package `xyz.g8code.app`, Android Firebase config, POST_NOTIFICATIONS runtime permission, token registration tied to the authenticated user with logout cleanup and secure backend delivery. Do not publish private Firebase credentials. No native push is claimed in this version.
- Live website accessibility, authentication, database behavior, collaboration, lesson/attachment viewers, external OAuth, downloads, editor keyboard and responsive layouts are unverified on Android. Browser-only functions may require a website update. The website controls its theme and content; this project does not redesign it. Internet is required; no offline editor or guaranteed offline draft persistence was added.
- SDK, Gradle and network access were unavailable in the source creation environment. No APK/AAB was compiled, no Android runtime tests were performed, and this is not a verified release. GitHub Actions or Android Studio must perform the first build.

## Device acceptance checklist
- First launch; login with a test account; relaunch and verify persistence; logout and account switching.
- Student dashboard, code editor, save and open projects on PC and phone; collaboration with a second test account.
- Announcements, messages, lessons, activities and XP; admin controls only with an authorized test account.
- Upload image/file; export editor ZIP and confirm contents; open external PDF link; video fullscreen.
- Rotate phone and tablet; open keyboard in editor; use Back; disconnect network and retry.
- Verify backend authorization rules separately before distributing to students; UI restrictions are not a substitute for server rules.
