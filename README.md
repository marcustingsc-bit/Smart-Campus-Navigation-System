# Smart Campus Navigation System

**Final-year project · Diploma in Software Engineering**  
Android (Java) · BLE beacons · CameraX · QR codes · Firebase · JavaScript · PHP

The Android app helps students and visitors find rooms indoors. It draws a route on a floor plan, updates directions near Bluetooth Low Energy (BLE) beacons and checks a QR code at the door. A separate web console lets administrators manage rooms, routes, beacons and announcements.

| Choose a destination | Follow the route |
| :---: | :---: |
| <img src="AndroidStudio/app/src/main/res/drawable/guide_step_2_route.jpg" width="246" alt="Android route picker set to Level 4, from the lift to Android Lab"> | <img src="AndroidStudio/app/src/main/res/drawable/level4_map.png" width="318" alt="Level 4 sample route from the lift past B2 and B3 to Android Lab"> |

*Left: the original route selection screen. Right: a schematic drawn from the Level 4 route coordinates, not a campus floor plan.*

## A walk from the lift to Android Lab

1. **Choose a route.** The user selects the Level 4 lift and Android Lab. A line on the floor plan shows which corridors to follow.
2. **Check the next turn.** As the phone detects a configured beacon, the app updates its instructions. At B2, the user turns right towards B3. The camera view can show an approximate direction arrow.
3. **Check the door.** The scanner compares the QR code’s campus, level and room with the selected destination. Scanning the wrong classroom does not finish the route.

The app estimates proximity to a checkpoint, not a continuous position. Matching a QR code verifies its contents, not a person's physical presence. The main BLE demonstration covers selected routes on Levels 3 and 4; other floors and transfers do not have the same coverage.

## Explore the implementation

| Component | Source | Role |
| --- | --- | --- |
| Room directory | [Facilities](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/FacilitiesActivity.java) · [Favourites](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/FavouritesActivity.java) | Search for a room, save it and start a route. |
| Indoor routes | [Level 3](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/Level3LocalRoutes.java) · [Level 4](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/Level4LocalRoutes.java) | Store corridor turns and room entrances as normalised points. |
| Checkpoints | [Floor scanner](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/FloorBeaconScanner.java) · [Visit filter](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/BeaconVisitGate.java) | Scan for nearby beacons and filter repeated readings before saving a visit. |
| Room verification | [QR format](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/CampusQrPayload.java) · [Scanner](AndroidStudio/app/src/main/java/com/example/smartcampusnavigation/ClassroomQrVerifier.java) | Encode a room ID and check the code scanned at the door. |
| Admin website | [Dashboard](AdminWebsite_Xampp/app.js) · [Notification endpoint](AdminWebsite_Xampp/api/push-announcement.php) | Manage campus data, announcements, beacons and issue reports. |

## What you can try

[Android setup](AndroidStudio/README.md) · [Admin setup](AdminWebsite_Xampp/README.md) · [Optional announcement function](Optional-Cloud-Functions/README.md)

**Source for review, not a live campus deployment.** The Android project includes its build files, schematic maps and sample beacon addresses. You supply your own Firebase configuration. The database, access rules and physical beacons are not part of this repository. Use your own test environment.

The [nine local tests](AndroidStudio/app/src/test/java/com/example/smartcampusnavigation/CampusNavigationLogicTest.java) cover destination matching and BLE visit filtering. The [test notes](TESTING.md) describe what was checked and what still needs a device. The app also includes English, Simplified Chinese and Bahasa Melayu interface options.
