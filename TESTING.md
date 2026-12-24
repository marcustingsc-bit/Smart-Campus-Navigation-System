# Local checks and field testing

The portfolio copy includes [CampusNavigationLogicTest.java](AndroidStudio/app/src/test/java/com/example/smartcampusnavigation/CampusNavigationLogicTest.java), a JUnit 4 test class added alongside the existing tests. It exercises two Java classes without a live Firebase project or phone.

| Test group | Checks | Local result |
| --- | ---: | --- |
| Destination code | 5 | Passed: matching destination, different room, different floor, different campus, malformed input |
| Beacon visit filter | 4 | Passed: repeated strong packets, weak or missing readings, expired sample window, same-beacon cooldown |

The nine checks were compiled and run on a JVM with JUnit 4.13.2, separately from an Android build. The original standalone QR test also ran. These results are not a field-test pass rate.

## Repeat the checks

Once the Android environment and local configuration are available, open `AndroidStudio/` and run `CampusNavigationLogicTest` in the IDE, or run this from that folder in PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.example.smartcampusnavigation.CampusNavigationLogicTest"
```

## What still requires a separate environment

- **Phone:** permission prompts, camera overlay, BLE scan behaviour and QR scanning with Google Play services.
- **Site:** beacon placement, route alignment, turn instructions and classroom signs. Do not rely on the schematic images for a real walk.
- **Backend:** authentication, Firestore permissions, test data, the administrator console and notification delivery.

No full Android build, device walk-through, XAMPP/PHP runtime test or Firebase deployment was performed when preparing this public copy.
