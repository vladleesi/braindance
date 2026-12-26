# Firebase

The Android and iOS apps use Firebase Crashlytics for crash reports and Firebase App Distribution to send test
builds to testers. Firebase Analytics is not included; the apps collect no analytics events. The Web app does not use
Firebase. It counts visits for the people who allow it, and reports its errors, as
[Visit counting and error reports](development.md#visit-counting-and-error-reports) describes.

## How it behaves

| Build | Crashlytics |
| --- | --- |
| Android staging and release, iOS Release | On when the Firebase configuration file was present at build time |
| Android debug, iOS Debug | Off; development crashes stay out of the dashboard |
| Any build without the configuration file, including CI and contributor builds | Off; Firebase is not started |

Crashlytics sends crash stack traces, device model, OS version, app version, and a random installation ID. Mention
this in store privacy disclosures and in any privacy policy before a public release.

## Configuration files

The configuration files identify the Firebase project, so they stay out of Git (`.gitignore`). Download them from
**Firebase console → Project settings → Your apps**, or with the Firebase CLI:

```sh
firebase apps:list --project <project-id>
firebase apps:sdkconfig ANDROID <android-app-id> --project <project-id> -o androidApp/google-services.json
firebase apps:sdkconfig IOS <ios-app-id> --project <project-id> -o iosApp/iosApp/GoogleService-Info.plist
```

Register `dev.vladleesi.braindanceapp` for Android and iOS, and `dev.vladleesi.braindanceapp.staging` for Android
staging builds. `google-services.json` must contain both Android apps; the console's download from project settings
includes every Android app in the project.

With `androidApp/google-services.json` present, the Android build generates the Firebase resources and uploads the R8
mapping file to Crashlytics for each staging and release build; without it, the Google Services and Crashlytics
Gradle plugins skip both. After removing the file, run `./gradlew clean`: the build otherwise keeps the Firebase
resources it generated earlier. Xcode copies `GoogleService-Info.plist` into the app when it exists, and archives
upload their dSYM symbol files.

## Android staging builds

Testers get the `staging` build type: optimized like release, with Crashlytics on, installed next to other builds
as **Braindance Staging** (`dev.vladleesi.braindanceapp.staging`, version name suffix `-staging`). It is signed with
a staging key, separate from the future store key; release builds stay unsigned. Add the staging keystore to the
ignored root `local.properties`:

```properties
STAGING_STORE_FILE=/absolute/path/to/staging.jks
STAGING_STORE_PASSWORD=<password>
STAGING_KEY_ALIAS=<alias>
STAGING_KEY_PASSWORD=<password>
```

Set all four or none. Without them, as in CI, staging APKs are unsigned. Keep a backup of the keystore and its
password outside this machine: installed staging builds can only be updated by APKs signed with the same key.

## Send a build to testers

Testers get an email invitation, accept it with their Google account, and install builds through the App Tester
app on Android or the invitation link on iOS. Add testers in **Firebase console → App Distribution → Testers &
Groups**, or with the CLI:

```sh
firebase appdistribution:testers:add --project <project-id> --group-alias <group-alias> tester@example.com
```

### Android from CI

Two Firebase Android apps, two channels. Both store only a GnuPG-encrypted APK between jobs, for one day, and delete
the signing key before the job downloads the Firebase CLI. Rerun a failed distribution job in the original run to
resend the exact binary.

| Firebase app | Build | When | API | Environment (branches) |
| --- | --- | --- | --- | --- |
| Braindance Android Staging (`….staging`) | `staging`, staging key | **Tester Distribution → Run workflow** on a release or hotfix branch | staging | `firebase-app-distribution` (`release/*`, `hotfix/*`) |
| Braindance Android | `release`, release key: the store build | automatically after a validated production release on master | production | `android-release` (`master`) |

Set the repository variable `FIREBASE_TESTER_GROUPS` (comma-separated group aliases). Both environments hold
`GOOGLE_SERVICES_JSON_BASE64` (base64 of `androidApp/google-services.json` with both Android apps),
`FIREBASE_WORKLOAD_IDENTITY_PROVIDER`, and `FIREBASE_SERVICE_ACCOUNT`. Signing secrets:

| Environment | Secret | Value |
| --- | --- | --- |
| `firebase-app-distribution` | `STAGING_KEYSTORE_BASE64` | Base64 of the staging keystore |
| `firebase-app-distribution` | `STAGING_STORE_PASSWORD`, `STAGING_KEY_ALIAS`, `STAGING_KEY_PASSWORD` | The staging signing values |
| `android-release` | `RELEASE_KEYSTORE_BASE64` | Base64 of the release keystore (alias `braindance-release`) |
| `android-release` | `RELEASE_KEYSTORE_PASSWORD` | Its store and key password |

The release key is the app's permanent identity, also for Google Play later (upload it through Play App Signing so
Firebase and Play builds update each other). The maintainer keeps it and an offline backup outside the repository;
losing it means the app can never be updated. The production job refuses an APK signed by any other certificate.

The builds also use the repository secrets `BACKEND_BASE_URL` and `STAGING_BACKEND_BASE_URL`. CI signs in to Google
Cloud without a stored key, through Workload Identity Federation: the provider accepts only tokens for this
repository's ID in those two environments, and the service account has only the **Firebase App Distribution Admin**
role.

### Android from a configured machine

```sh
./gradlew :androidApp:assembleStaging
firebase appdistribution:distribute androidApp/build/outputs/apk/staging/androidApp-staging.apk \
  --app <android-staging-app-id> --testers "tester@example.com" --release-notes "What to test"
```

Use `--groups <group-alias>` instead of `--testers` for a group created in the console. Staging builds use
`STAGING_BACKEND_BASE_URL` from `local.properties`; release builds use `BACKEND_BASE_URL`.

### iOS

iOS test builds need a paid Apple Developer Program membership, because App Distribution installs ad hoc builds:

1. Testers register their devices from the App Distribution invitation; their UDIDs appear in the console under
   **App Distribution → Testers & Groups**.
2. Add those UDIDs to the Apple Developer account and create an ad hoc provisioning profile for
   `dev.vladleesi.braindanceapp`.
3. Archive the Release configuration in Xcode (**Product → Archive**) and export it with
   **Distribute App → Release Testing** (ad hoc) as an `.ipa`.
4. Distribute it:

   ```sh
   firebase appdistribution:distribute <path-to-ipa> --app <ios-app-id> --testers "tester@example.com"
   ```

Devices added later need a new profile and a new build.

## Limitations

- On iOS, an uncaught Kotlin exception from `shared` is reported as a native crash (`SIGABRT`). The Kotlin message
  is not attached, and Kotlin frames are symbolicated only when the shared framework's dSYM is uploaded.
- Mapping and dSYM uploads need network access during staging and release builds and archives.
