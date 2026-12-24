# Android app

Open **this folder** in Android Studio. It contains the root Gradle settings, the wrapper and the `app` module. The original package name is `com.example.smartcampusnavigation`.

## Local setup

1. Use Android Studio with the Android SDK platform requested by [app/build.gradle.kts](app/build.gradle.kts). The Gradle JVM criteria are in [gradle/gradle-daemon-jvm.properties](gradle/gradle-daemon-jvm.properties). Android Studio can generate its own machine-specific `local.properties`.
2. Register the Android package above in a separate Firebase test project. Put that project's Android client configuration at `app/google-services.json` before building. It is intentionally excluded. Do not put a service-account key in the app.
3. For account and cloud features, configure email/password authentication, Cloud Firestore, test data and access rules. No database export or deployed Firestore rules are provided. Use synthetic accounts. Do not permit open read/write access.
4. Sync the Gradle project. After setup, the normal Windows build command from this directory is `.\gradlew.bat :app:assembleDebug`. For local tests, see [the test notes](../TESTING.md).
5. For indoor testing, use a compatible Android device with Google Play services, an authorised test location and configured beacons. Allow the relevant device permissions. Camera directions are approximate. Optional checkpoint history must be treated as sensitive.

## Example: Level 3 lift to TSA

[Level3LocalRoutes.java](app/src/main/java/com/example/smartcampusnavigation/Level3LocalRoutes.java) defines the path. At L3B1, follow the main corridor. At L3B2, turn left toward the hall entrance. A matching destination QR completes the route. The route class also handles a legacy room name for older printed QR codes.

<img src="app/src/main/res/drawable/level3_map.png" width="320" alt="Example schematic from the lift to TSA via the first turn">

## Local-only resources

- The example device IDs use the `02:00:00:00:` prefix. Search for that prefix in the Android folder and the admin console to configure your own test devices consistently. The test values do not locate real beacons.
- The public source retains the resource names the app expects, but replaces building photos, floor plans and guide images containing maps or door codes. Three original UI guide screens are included. The Level 3 and Level 4 diagrams show examples only. They are **not** directions for use on campus.
- For a private installation use approved images, configure routes and verify each doorway. Recalibrate route coordinates if the image bounds change. A live setup also requires appropriate Firestore data and hardware. Do not copy real maps over tracked samples in a public working tree: Git can still track replacements at the same paths.
