package com.example.smartcampusnavigation;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Stampin LEVEL 4 LOCAL ROUTE PREVIEW.
 *
 * The approved diagram's red trunk is represented by shared corridor points;
 * each room's own door branch is kept separate. These are normalized
 * coordinates for R.drawable.level4_map, not measured real-world distances.
 *
 * NO Firebase reads or writes here. After checking door positions in the app,
 * export the verified points to Firestore in a later stage.
 *
 * Only ONE selected route is returned; do not display the union of all rooms.
 */
public final class Level4LocalRoutes {
    private Level4LocalRoutes() { }

    public static final String ANDROID_LAB = "Android Lab";
    public static final String IT_LECTURE = "I.T Lecture Room";
    public static final String SE_LAB_2 = "Software Engineering Lab 2";
    public static final String IT_LAB_2 = "Information Technology Lab 2";
    public static final String SE_LAB_1 = "Software Engineering Lab 1";
    public static final String IT_LAB_1 = "Information Technology Lab 1";
    public static final String IT_LECTURE_A301 = "I.T Lecture Room (A301)";
    public static final String IT_OFFICE = "I.T Office";
    public static final String OFFICE = "Office";
    public static final String CEO_OFFICE = "CEO's Office";
    public static final String TOILET = "Toilet";

    // Normalized points already used by existing Stampin L4 app.
    private static final double LIFT_X = 0.53;
    private static final double LIFT_Y = 0.69;
    private static final double LOBBY_X = 0.50;
    private static final double MAIN_X = 0.485; // B2: first turn
    private static final double TOP_Y = 0.28;
    private static final double RIGHT_X = 0.82; // B3: second turn

    /** For the UI only. Toilet routes are stored locally, never in Firestore. */
    public static List<String> destinations() {
        List<String> all = new ArrayList<>(firestoreDestinations());
        all.add(TOILET);
        return Collections.unmodifiableList(all);
    }

    /** Only the original ten verified rooms may be published to Firestore. */
    public static List<String> firestoreDestinations() {
        return Collections.unmodifiableList(Arrays.asList(
                ANDROID_LAB, IT_LECTURE, SE_LAB_2, IT_LAB_2,
                SE_LAB_1, IT_LAB_1, IT_LECTURE_A301,
                IT_OFFICE, OFFICE, CEO_OFFICE));
    }

    public static String canonicalName(String name) {
        if (name == null) return "";
        String s = name.trim();
        // The older menu mistakenly used A3A01. The floorplan and printed QR say A301.
        if ("I.T Lecture Room (A3A01)".equalsIgnoreCase(s)) return IT_LECTURE_A301;
        for (String candidate : destinations()) {
            if (candidate.equalsIgnoreCase(s)) return candidate;
        }
        return s;
    }

    public static boolean supports(String name) {
        return destinations().contains(canonicalName(name));
    }

    /**
     * These three doorway anchors were re-marked on the user's 2026-12-05
     * Level 4 screenshots. Use the new local geometry in BOTH directions
     * until the user explicitly replaces the corresponding Firestore routes;
     * otherwise an older Firestore fetch can redraw the wrong final segment.
     */
    public static boolean hasUpdatedDoorway(String requestedRoom) {
        switch (canonicalName(requestedRoom)) {
            case IT_LECTURE:
            case SE_LAB_2:
            case SE_LAB_1:
                return true;
            default:
                return false;
        }
    }

    /** QR payloads must match already printed SCNS|1|STAMPIN|L4|ROOM_ID codes. */
    public static String qrRoomId(String name) {
        switch (canonicalName(name)) {
            case ANDROID_LAB: return "ANDROID_LAB";
            case IT_LECTURE: return "IT_LECTURE_ROOM";
            case SE_LAB_2: return "SOFTWARE_ENGINEERING_LAB_2";
            case IT_LAB_2: return "INFORMATION_TECHNOLOGY_LAB_2";
            case SE_LAB_1: return "SOFTWARE_ENGINEERING_LAB_1";
            case IT_LAB_1: return "INFORMATION_TECHNOLOGY_LAB_1";
            case IT_LECTURE_A301: return "IT_LECTURE_ROOM_A301";
            case IT_OFFICE: return "IT_OFFICE";
            case OFFICE: return "OFFICE";
            case CEO_OFFICE: return "CEO_OFFICE";
            case TOILET: return "TOILET";
            case "Lift":
            case "Lift (Level 4)": return "LIFT";
            default: return "";
        }
    }

    /** All routes start at B1 Lift. PA-side CEO branch never passes B2/B3. */
    public static boolean passesFirstTurn(String room) {
        // Toilet follows the same B1 -> B2 trunk as the other upper-corridor rooms.
        return supports(room) && !CEO_OFFICE.equals(canonicalName(room));
    }

    /** B3 is only on paths that actually reach the right-side corridor. */
    public static boolean passesSecondTurn(String room) {
        switch (canonicalName(room)) {
            case ANDROID_LAB:
            case IT_LAB_2:
            case SE_LAB_1:
            case IT_LAB_1:
            case IT_LECTURE_A301:
            case OFFICE:
                return true;
            default:
                return false;
        }
    }

    public static boolean passesLabBeacon(String room) {
        return ANDROID_LAB.equals(canonicalName(room));
    }

    /**
     * Spoken-style ON-SCREEN guidance matching the approved local Level 4
     * corridor/door branches (not calculated from RSSI or walking steps).
     * Only relevant checkpoints return a message; unrelated beacons are ignored.
     * A classroom QR scan remains necessary to confirm arrival.
     *
     * If Firestore route geometry is changed, revise these directions after
     * checking the real doorway and the newly drawn route.
     */
    public static String bleInstruction(String requestedRoom, String zone) {
        String room = canonicalName(requestedRoom);
        if (!supports(room) || zone == null) return null;
        switch (zone) {
            case "Lift":
                if (TOILET.equals(room)) {
                    return "B1 Lift confirmed. Follow the SAME main corridor route toward "
                            + "B2 FIRST TURN. At B2, the Toilet branch continues RIGHT "
                            + "along the upper corridor. Scan the Toilet QR at its door.";
                }
                if (CEO_OFFICE.equals(room)) {
                    return "From B1 Lift, head LEFT along the PA corridor and continue "
                            + "straight to CEO's Office doorway. Check the sign and scan its QR.";
                }
                return "From B1 Lift, head LEFT through the lobby to the main corridor, "
                        + "then turn RIGHT and walk straight toward B2 FIRST TURN.";

            case "First":
                if (!passesFirstTurn(room)) return null;
                switch (room) {
                    case TOILET:
                        return "B2 FIRST TURN confirmed. Turn RIGHT along the upper corridor "
                                + "to the red-marked Toilet. Turn LEFT UP through its door "
                                + "opening and check the Toilet sign. Scan its QR to confirm arrival.";
                    case IT_LECTURE:
                        return "At B2, turn RIGHT along the upper corridor to the marked "
                                + "I.T Lecture Room entrance. Turn DOWN a short distance to the "
                                + "door opening and scan the classroom QR.";
                    case SE_LAB_2:
                        return "At B2, turn RIGHT along the upper corridor to the marked "
                                + "Software Engineering Lab 2 entrance. Turn DOWN a short distance "
                                + "to the door opening and scan the classroom QR.";
                    case IT_OFFICE:
                        return "At B2, turn RIGHT along the upper corridor. At the I.T Office "
                                + "branch, turn LEFT to its doorway and scan the QR.";
                    default:
                        return "At B2, turn RIGHT into the upper corridor and continue "
                                + "straight toward B3 SECOND TURN.";
                }

            case "Turn":
                if (!passesSecondTurn(room)) return null;
                if (OFFICE.equals(room)) {
                    // Confirmed Office route: B3 -> up -> right; no diagonal wall crossing.
                    return "At B3, turn LEFT up the short Office passage, then turn RIGHT "
                            + "to the Office doorway. Scan its QR to confirm arrival.";
                }
                if (SE_LAB_1.equals(room)) {
                    // Updated entrance is on the upper corridor immediately after B3.
                    // Do NOT walk down the right corridor or through the classroom wall.
                    return "At B3, continue RIGHT along the upper corridor to the "
                            + "red-marked Software Engineering Lab 1 door. Stop at the "
                            + "entrance and scan the classroom QR.";
                }
                if (ANDROID_LAB.equals(room) || IT_LAB_2.equals(room)) {
                    return "At B3, turn RIGHT down the right-side corridor. At " + room
                            + ", turn RIGHT to its doorway; check the sign and scan its QR.";
                }
                return "At B3, turn RIGHT down the right-side corridor. At " + room
                        + ", turn LEFT to its doorway; check the sign and scan its QR.";

            case "Lab":
                if (!passesLabBeacon(room)) return null;
                return "B4 confirmed near Android Lab entrance. Check the Android Lab "
                        + "door sign and scan its QR to confirm arrival.";
            default:
                return null;
        }
    }

    /** Return route checkpoints in physical walking order (door -> Lift). */
    public static List<String> reverseZones(String requestedRoom) {
        String room = canonicalName(requestedRoom);
        if (!supports(room)) return Collections.emptyList();
        if (TOILET.equals(room)) return Arrays.asList("First", "Lift");
        if (ANDROID_LAB.equals(room)) return Arrays.asList("Lab", "Turn", "First", "Lift");
        if (passesSecondTurn(room)) return Arrays.asList("Turn", "First", "Lift");
        if (passesFirstTurn(room)) return Arrays.asList("First", "Lift");
        return Collections.singletonList("Lift");
    }

    /**
     * Direction at the room door, before the first BLE beacon is detected.
     * This is route guidance from the selected origin, NOT a BLE location fix.
     */
    public static String reverseStartInstruction(String requestedRoom) {
        String room = canonicalName(requestedRoom);
        switch (room) {
            case ANDROID_LAB:
                return "Leave Android Lab, head RIGHT on the map to the right-side corridor, "
                        + "then turn LEFT and go UP toward B3 SECOND TURN. B4 verifies the Lab entrance.";
            case IT_LAB_2:
                return "Leave Information Technology Lab 2, head RIGHT on the map to the "
                        + "right-side corridor, then turn LEFT and go UP toward B3 SECOND TURN.";
            case SE_LAB_1:
                return "Leave Software Engineering Lab 1 through its upper-corridor "
                        + "entrance, turn LEFT along the corridor and walk to B3 SECOND TURN. "
                        + "Do not go down the right-side corridor.";
            case IT_LAB_1:
                return "Exit Information Technology Lab 1, head LEFT on the map to the "
                        + "right-side corridor, then turn RIGHT and go UP toward B3 SECOND TURN.";
            case IT_LECTURE_A301:
                return "Exit I.T Lecture Room (A301), head LEFT on the map to the "
                        + "right-side corridor, then turn RIGHT and go UP toward B3 SECOND TURN.";
            case OFFICE:
                return "Leave Office, head LEFT along its short doorway passage, then turn LEFT "
                        + "DOWN to reach B3 SECOND TURN. Do not cut diagonally across the wall.";
            case IT_LECTURE:
                return "Exit I.T Lecture Room, go UP to the upper corridor, then turn LEFT "
                        + "toward B2 FIRST TURN.";
            case SE_LAB_2:
                return "Exit Software Engineering Lab 2, go UP to the upper corridor, then "
                        + "turn LEFT toward B2 FIRST TURN.";
            case IT_OFFICE:
                return "Leave I.T Office, go DOWN to the upper corridor, then turn LEFT "
                        + "toward B2 FIRST TURN.";
            case CEO_OFFICE:
                return "Leave CEO's Office and go RIGHT along the straight PA corridor "
                        + "toward B1 LIFT. This short route has no B2 or B3 checkpoint.";
            case TOILET:
                return "Leave the Toilet doorway and go DOWN into the upper corridor. "
                        + "Walk LEFT along the corridor to B2 FIRST TURN, then turn DOWN "
                        + "and follow the shared main-corridor route to B1 Lift. "
                        + "The selected start is not BLE-confirmed.";
            default:
                return null;
        }
    }

    /** Only on-route BLE checkpoints can trigger prompts. */
    public static String reverseBleInstruction(String requestedRoom, String zone) {
        String room = canonicalName(requestedRoom);
        if (!reverseZones(room).contains(zone)) return null;
        switch (zone) {
            case "Lab":
                return "B4 Android Lab entrance confirmed. Leave the doorway, head RIGHT "
                        + "on the map to the right-side corridor, then turn LEFT and go UP to B3.";
            case "Turn":
                return "At B3 SECOND TURN, turn LEFT along the upper corridor and continue "
                        + "straight toward B2 FIRST TURN.";
            case "First":
                return "At B2 FIRST TURN, turn LEFT down the main corridor. At the Lift "
                        + "lobby, turn LEFT toward B1 LIFT.";
            case "Lift":
                return "B1 LIFT reached. Check the Lift sign: you have arrived at the "
                        + "destination. BLE only confirms an approximate Lift zone.";
            default:
                return null;
        }
    }

    /** Legacy one-argument API stays compatible with Android Lab -> Lift. */
    public static String reverseBleInstruction(String zone) {
        return reverseBleInstruction(ANDROID_LAB, zone);
    }

    /**
     * Make the Lift -> selected door route. Red destinations are indicative
     * door/room anchor positions from the approved visual, awaiting survey.
     */
    public static List<RouteMapView.RoutePoint> fromLift(String requestedName) {
        String room = canonicalName(requestedName);
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        if (!supports(room) || TOILET.equals(room)) return points;
        // Toilet is deliberately excluded: it must come from the on-device map editor.
        add(points, "B1 Lift", LIFT_X, LIFT_Y);
        add(points, "Lift Lobby", LOBBY_X, LIFT_Y);

        if (CEO_OFFICE.equals(room)) {
            // In the last approved image, the left PA corridor is a straight line.
            // The endpoint is near the CEO office access, not inside the room.
            add(points, "PA corridor junction", MAIN_X, LIFT_Y);
            add(points, "PA Corridor / CEO Door (verify)", 0.325, LIFT_Y);
            return points;
        }

        add(points, "Main Corridor Lower", MAIN_X, 0.66);
        add(points, "Main Corridor Middle", MAIN_X, 0.52);
        add(points, "B2 First Turn", MAIN_X, TOP_Y);

        switch (room) {
            case IT_LECTURE:
                // 2026-12-05 photo 3: circled entrance at the upper-right
                // side of this lecture room; don't overshoot into the room.
                add(points, "I.T Lecture Room doorway approach", 0.625, TOP_Y);
                add(points, "I.T Lecture Room door (marked)", 0.625, 0.310);
                break;
            case SE_LAB_2:
                // 2026-12-05 photo 1: move the endpoint LEFT and UP from the
                // previous interior point to the circled upper doorway.
                add(points, "Software Engineering Lab 2 doorway approach", 0.665, TOP_Y);
                add(points, "Software Engineering Lab 2 door (marked)", 0.665, 0.310);
                break;
            case IT_OFFICE:
                // Use the correct single top-corridor entrance, before B3.
                add(points, "I.T Office door turn", 0.77, TOP_Y);
                add(points, "I.T Office doorway", 0.77, 0.225);
                break;
            default:
                add(points, "B3 Second Turn", RIGHT_X, TOP_Y);
                addRightBranch(points, room);
                break;
        }
        return points;
    }

    private static void addRightBranch(List<RouteMapView.RoutePoint> points, String room) {
        switch (room) {
            case ANDROID_LAB:
                add(points, "Right Corridor - Android Lab", RIGHT_X, 0.50);
                add(points, "Android Lab Door", 0.79, 0.50);
                add(points, "Android Lab", 0.73, 0.50);
                break;
            case IT_LAB_2:
                add(points, "Right Corridor - IT Lab 2", RIGHT_X, 0.43);
                add(points, "IT Lab 2 Door", 0.79, 0.43);
                add(points, "Information Technology Lab 2", 0.73, 0.43);
                break;
            case SE_LAB_1:
                // 2026-12-05 photo 2: the circled Lab 1 doorway is ON the
                // upper corridor just to the RIGHT of B3, not down inside
                // the room. Keep its branch distinct from the Office route.
                add(points, "Software Engineering Lab 1 door (marked)", 0.845, TOP_Y);
                break;
            case IT_LAB_1:
                add(points, "Right Corridor - IT Lab 1", RIGHT_X, 0.45);
                add(points, "Information Technology Lab 1 door", 0.89, 0.45);
                break;
            case IT_LECTURE_A301:
                add(points, "Right Corridor - Lecture A301", RIGHT_X, 0.57);
                add(points, "I.T Lecture Room (A301) door", 0.90, 0.57);
                break;
            case OFFICE:
                // Confirmed: Lift -> Main Corridor -> B2 -> B3 -> UP -> RIGHT.
                // Turn UP immediately at the B3 checkpoint (RIGHT_X, TOP_Y).
                // Do not move sideways to x=0.850 first: that caused the
                // short misplaced red segment in front of the Office door.
                add(points, "Office: turn UP at B3", RIGHT_X, 0.245);
                add(points, "Office: turn RIGHT to doorway", 0.920, 0.245);
                break;
            default:
                throw new IllegalArgumentException("Unsupported right-side room: " + room);
        }
    }

    private static void add(List<RouteMapView.RoutePoint> points,
                            String name, double x, double y) {
        if (x < 0 || x > 1 || y < 0 || y > 1)
            throw new IllegalArgumentException("Invalid normalized route coordinate");
        points.add(new RouteMapView.RoutePoint(name, points.size() + 1, x, y));
    }
    // Local-only Toilet route: REUSE the approved B1 -> B2 waypoints rather
    // than drawing a slightly offset copy of the main corridor. From B2, the
    // branch stays on the same upper-corridor Y (= TOP_Y, 0.280), then reaches
    // the doorway of the red-marked upper Toilet. Never draw into the room.
    // Door coordinates are estimates from the user's 2026-12-05 screenshots.
    private static final double TOILET_DOOR_X = 0.635;
    private static final double TOILET_DOOR_Y = 0.265;
    // v3 ignores stale v1/v2 hand-drawn overrides so the corrected B1 -> B2
    // shared trunk is shown immediately. Old keys/data remain untouched.
    private static final String TOILET_PREFS = "scns_stampin_l4_toilet_local_route";
    private static final String TOILET_KEY = "lift_to_toilet_waypoints_v3";
    private static final int TOILET_MAX_POINTS = 30;

    public static List<RouteMapView.RoutePoint> defaultToiletRoute() {
        // Copy the EXACT Lift -> B2 prefix from the existing approved route.
        // It will track future changes to the shared corridor as well.
        List<RouteMapView.RoutePoint> standard = fromLift(IT_LECTURE);
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        for (RouteMapView.RoutePoint point : standard) {
            points.add(point);
            if ("B2 First Turn".equals(point.name)) break;
        }
        if (points.isEmpty() || !"B2 First Turn".equals(
                points.get(points.size() - 1).name)) {
            throw new IllegalStateException("Missing shared Level 4 B1-to-B2 trunk");
        }
        add(points, "Upper corridor to Toilet", TOILET_DOOR_X, TOP_Y);
        add(points, "Toilet doorway (red-marked room)", TOILET_DOOR_X, TOILET_DOOR_Y);
        return points;
    }

    /** True only if the user saved a v2 override by explicitly recalibrating. */
    public static boolean hasCustomToiletRoute(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(TOILET_PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(TOILET_KEY, "");
        return saved != null && !saved.isEmpty();
    }

    public static List<RouteMapView.RoutePoint> newToiletDraft() {
        List<RouteMapView.RoutePoint> items = new ArrayList<>();
        items.add(new RouteMapView.RoutePoint("B1 Lift", 1, LIFT_X, LIFT_Y));
        return items;
    }

    public static boolean addToiletCorner(List<RouteMapView.RoutePoint> route, double x, double y) {
        if (route == null || route.isEmpty() || route.size() >= TOILET_MAX_POINTS ||
                !Double.isFinite(x) || !Double.isFinite(y) ||
                x < 0 || x > 1 || y < 0 || y > 1) return false;
        RouteMapView.RoutePoint last = route.get(route.size() - 1);
        double dx = Math.abs(x - last.x), dy = Math.abs(y - last.y);
        double longer = Math.max(dx, dy), shorter = Math.min(dx, dy);
        // Guide route drawing along straight hallways, never diagonally through a wall.
        if (longer < .012 || shorter > longer * .36) return false;
        if (dx > dy) y = last.y;
        else x = last.x;
        route.add(new RouteMapView.RoutePoint("Corridor point " + route.size(),
                route.size() + 1, x, y));
        return true;
    }

    private static boolean validToiletRoute(List<RouteMapView.RoutePoint> points) {
        if (points == null || points.size() < 3 || points.size() > TOILET_MAX_POINTS) return false;
        RouteMapView.RoutePoint start = points.get(0);
        if (Math.abs(start.x-LIFT_X)>0.00001 || Math.abs(start.y-LIFT_Y)>0.00001) return false;
        for (int i=0; i<points.size(); i++) {
            RouteMapView.RoutePoint p = points.get(i);
            if (!Double.isFinite(p.x) || !Double.isFinite(p.y) ||
                    p.x < 0 || p.x > 1 || p.y < 0 || p.y > 1) return false;
            if (i > 0) {
                RouteMapView.RoutePoint prev = points.get(i-1);
                double dx=Math.abs(p.x-prev.x), dy=Math.abs(p.y-prev.y);
                if (dx+dy < .012 || (dx > 0.00001 && dy > 0.00001)) return false;
            }
        }
        return true;
    }

    public static boolean saveToiletRoute(Context context, List<RouteMapView.RoutePoint> points) {
        if (!validToiletRoute(points)) return false;
        StringBuilder encoded = new StringBuilder();
        for (RouteMapView.RoutePoint p : points) {
            if (encoded.length() > 0) encoded.append(';');
            encoded.append(String.format(Locale.US, "%.6f,%.6f", p.x, p.y));
        }
        return context.getSharedPreferences(TOILET_PREFS, Context.MODE_PRIVATE)
                .edit().putString(TOILET_KEY, encoded.toString()).commit();
    }

    public static List<RouteMapView.RoutePoint> loadToiletRoute(Context context) {
        List<RouteMapView.RoutePoint> result = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(TOILET_PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString(TOILET_KEY, "");
        if (stored == null || stored.isEmpty()) return defaultToiletRoute();
        try {
            String[] entries = stored.split(";");
            if (entries.length < 3 || entries.length > TOILET_MAX_POINTS)
                return defaultToiletRoute();
            for (int i=0; i<entries.length; i++) {
                String[] xy = entries[i].split(",");
                if (xy.length != 2) return defaultToiletRoute();
                String label = i==0 ? "B1 Lift" : (i==entries.length-1
                                                   ? "Toilet doorway (marked on device)" : "Corridor point " + i);
                result.add(new RouteMapView.RoutePoint(label, i+1,
                        Double.parseDouble(xy[0]), Double.parseDouble(xy[1])));
            }
            if (validToiletRoute(result)) return result;
        } catch (RuntimeException ignored) { }
        return defaultToiletRoute();
    }

    public static boolean isToiletRouteConfigured(Context context) {
        return loadToiletRoute(context).size() >= 3;
    }

}
