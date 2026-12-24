package com.example.smartcampusnavigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Stampin Level 3 local routes, updated for the marked A306 and A304/305 lower doorways on 2026-12-03.
 *
 * IMPORTANT:
 * - Keeps the API needed by Level3NavigationActivity and NavigationActivity:
 *     destinations(), supports(String), fromLift(String), LIFT and room labels.
 * - Uses RouteMapView.RoutePoint, NOT android.graphics.PointF.
 * - Coordinates are normalized fractions (0..1) of the FULL 1122x1402
 *   level3_map.png. Do not crop the image without recalibrating these points.
 * - Local floorplan and BLE checkpoint anchors; routes are still read from Firestore when published.
 */
public final class Level3LocalRoutes {
    private Level3LocalRoutes() { }

    // Keep these destination strings identical to the NavigationActivity spinner.
    public static final String LIFT = "Lift (Level 3)";
    public static final String A301 = "A301";
    public static final String A302 = "A302";
    public static final String A303 = "A303";
    public static final String SCIENCE = "A304/305 Science Laboratory";
    public static final String A306 = "A306 Lecture Room";
    public static final String HALL = "Tan Sri Aziz Hall (TSA)";
    // Older demo data / printed QR may use this incorrect legacy hall name.
    public static final String LEGACY_HALL = "Tan Sri Azman Multipurpose Hall";
    public static final String ACADEMIC = "Academic Office (School of Engineering)";
    public static final String REGISTRAR = "Registrar Office";
    public static final String TOILET = "Toilet (near A301)";

    // Example device identifiers for this public copy. Configure your own test beacons.
    // Assignment proposal: large rectangles at Lift and Science Lab wall;
    // teardrops at the two corridor corners. Reassign these constants if
    // physical placement differs; do NOT reuse Level 4 B1-B4 MACs.
    public static final String L3B1_MAC = "02:00:00:00:03:01"; // Lift; rectangle
    public static final String L3B2_MAC = "02:00:00:00:03:02"; // First turn; teardrop
    public static final String L3B3_MAC = "02:00:00:00:03:03"; // Second turn; teardrop
    public static final String L3B4_MAC = "02:00:00:00:03:04"; // A304/A305 wall; rectangle
    public static final String L3B1 = "L3B1";
    public static final String L3B2 = "L3B2";
    public static final String L3B3 = "L3B3";
    public static final String L3B4 = "L3B4";

    private static final List<String> DESTINATIONS = Collections.unmodifiableList(
            Arrays.asList(A301, A302, A303, SCIENCE, A306,
                    HALL, ACADEMIC, REGISTRAR, TOILET));

    // Full-image normalized coordinates for level3_map.png (1122 x 1402).
    private static final double LIFT_X = 0.482;
    private static final double LIFT_Y = 0.731;
    private static final double MAIN_X = 0.451;
    private static final double TOP_Y = 0.364;
    private static final double RIGHT_X = 0.702;

    public static List<String> destinations() {
        return DESTINATIONS;
    }

    public static String canonicalName(String destination) {
        if (destination == null) return "";
        String name = destination.trim();
        if (LEGACY_HALL.equalsIgnoreCase(name) || "Tan Sri Aziz Hall".equalsIgnoreCase(name)
                || "TSA".equalsIgnoreCase(name)) return HALL;
        return name;
    }

    public static boolean supports(String destination) {
        return DESTINATIONS.contains(canonicalName(destination));
    }

    /** The printed QR cards use the same room IDs as the in-app scanner. */
    public static String qrRoomId(String place) {
        if (LIFT.equals(place)) return "LIFT";
        if (HALL.equals(canonicalName(place))) {
            // Preserve the old printed hall QR token for the demo; only its visible name changes.
            return CampusQrPayload.roomKey(LEGACY_HALL);
        }
        return supports(place) ? CampusQrPayload.roomKey(canonicalName(place)) : "";
    }

    public static String beaconIdFromMac(String mac) {
        if (mac == null) return "";
        if (L3B1_MAC.equalsIgnoreCase(mac)) return L3B1;
        if (L3B2_MAC.equalsIgnoreCase(mac)) return L3B2;
        if (L3B3_MAC.equalsIgnoreCase(mac)) return L3B3;
        if (L3B4_MAC.equalsIgnoreCase(mac)) return L3B4;
        return "";
    }

    /** Checkpoints physically encountered on the selected route (not every route passes B4). */
    public static List<String> checkpointsFor(String room, boolean reverse) {
        List<String> route = new ArrayList<>();
        room = canonicalName(room);
        if (!supports(room)) return route;
        route.add(L3B1);
        if (!REGISTRAR.equals(room) && !ACADEMIC.equals(room)) route.add(L3B2);
        if (A302.equals(room) || A303.equals(room) || A306.equals(room)
                || SCIENCE.equals(room)) route.add(L3B3);
        if (SCIENCE.equals(room)) route.add(L3B4);
        if (reverse) Collections.reverse(route);
        return route;
    }

    /** Floorplan positions, NOT exact user positions. L3B4 marks the wall, not the doorway. */
    public static double[] anchorFor(String beaconId) {
        if (L3B1.equals(beaconId)) return new double[]{LIFT_X, LIFT_Y};
        if (L3B2.equals(beaconId)) return new double[]{MAIN_X, TOP_Y};
        if (L3B3.equals(beaconId)) return new double[]{RIGHT_X, TOP_Y};
        if (L3B4.equals(beaconId)) return new double[]{RIGHT_X, 0.58};
        return null;
    }

    /** User-facing turn instructions; BLE confirms proximity, not door entry. */
    public static String guidance(String room, boolean reverse, String beaconId) {
        room = canonicalName(room);
        if (reverse) {
            if (L3B4.equals(beaconId))
                return "At L3B4 A304/A305 wall, go UP along the right corridor toward L3B3 SECOND TURN.";
            if (L3B3.equals(beaconId))
                return "At L3B3 SECOND TURN, turn LEFT along the upper corridor toward L3B2 FIRST TURN.";
            if (L3B2.equals(beaconId))
                return "At L3B2 FIRST TURN, turn DOWN along the main corridor toward L3B1 LIFT.";
            if (L3B1.equals(beaconId))
                return "Level 3 Lift zone detected. Check the lift sign and scan the LEVEL 3 LIFT QR to finish.";
        } else {
            if (L3B1.equals(beaconId)) {
                if (REGISTRAR.equals(room)) return "From L3B1 Lift, go LEFT to Registrar Office doorway and scan its QR.";
                if (ACADEMIC.equals(room)) return "From L3B1 Lift, head UP the main corridor, then LEFT toward Academic Office doorway.";
                return "From L3B1 Lift, follow the main corridor UP toward L3B2 FIRST TURN.";
            }
            if (L3B2.equals(beaconId)) {
                if (HALL.equals(room)) return "At L3B2, turn LEFT to the TSA entrance and scan its QR.";
                if (TOILET.equals(room)) return "At L3B2, turn RIGHT along the upper corridor toward Toilet (left of A301); scan the QR at the entrance.";
                if (A301.equals(room)) return "At L3B2, go RIGHT toward A301 south doorway; check the door sign and scan its QR.";
                return "At L3B2, turn RIGHT along the upper corridor toward L3B3 SECOND TURN.";
            }
            if (L3B3.equals(beaconId)) {
                if (A302.equals(room)) return "At L3B3, continue RIGHT to the A302 vestibule, then UP briefly and RIGHT to its doorway. Scan QR.";
                if (A303.equals(room)) return "At L3B3, continue RIGHT toward A303 doorway; scan its QR.";
                if (A306.equals(room)) return "At L3B3, turn DOWN briefly and LEFT to A306 upper doorway; scan QR.";
                if (SCIENCE.equals(room)) return "At L3B3, turn DOWN the right corridor toward L3B4 A304/A305 wall.";
            }
            if (L3B4.equals(beaconId)) return "Near L3B4 A304/A305 wall, continue DOWN to the lower Science Lab doorway, then RIGHT; scan the lab QR.";
        }
        return "Follow the red corridor route and scan the destination QR at the door.";
    }

    public static String initialGuidance(String room, boolean reverse) {
        room = canonicalName(room);
        if (!reverse) return "Start from Level 3 Lift. Follow the red route toward " + room
                + ". BLE L3B1-L3B4 will update the instruction at relevant checkpoints; scan the destination QR.";
        if (SCIENCE.equals(room)) return "Leave the lower A304/A305 doorway, turn LEFT to the right corridor and walk UP toward L3B4 wall.";
        if (REGISTRAR.equals(room)) return "Leave Registrar Office and walk RIGHT to L3B1 Lift; scan the Level 3 Lift QR.";
        if (ACADEMIC.equals(room)) return "Leave Academic Office, turn RIGHT into main corridor, then DOWN to L3B1 Lift.";
        if (HALL.equals(room)) return "Leave the Hall, turn RIGHT along upper corridor toward L3B2 FIRST TURN.";
        if (TOILET.equals(room)) return "Leave Toilet, walk LEFT along the upper corridor toward L3B2 FIRST TURN.";
        if (A301.equals(room)) return "Leave A301 and follow upper corridor LEFT toward L3B2 FIRST TURN.";
        if (A302.equals(room) || A303.equals(room))
            return "Leave " + room + " and head LEFT along the upper corridor toward L3B3 SECOND TURN.";
        if (A306.equals(room)) return "Leave A306 upper doorway, go RIGHT to the corridor, then UP toward L3B3 SECOND TURN.";
        return "Leave the classroom and follow the red route toward Level 3 Lift.";
    }

    /** One path from the Level 3 Lift to the chosen destination. */
    public static List<RouteMapView.RoutePoint> fromLift(String destination) {
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        if (destination == null) return points;
        destination = canonicalName(destination);
        if (!supports(destination)) return points;

        add(points, "Level 3 Lift", LIFT_X, LIFT_Y);
        add(points, "Lift Lobby", MAIN_X, LIFT_Y);

        switch (destination) {
            case REGISTRAR:
                // From Lift, straight left to Registrar Office.
                add(points, "Registrar Office doorway", 0.328, 0.734);
                return points;

            case ACADEMIC:
                // Main corridor up, then left to Academic Office.
                add(points, "Academic Office junction", MAIN_X, 0.616);
                add(points, "Academic Office doorway", 0.318, 0.616);
                return points;

            default:
                add(points, "Main Corridor", MAIN_X, TOP_Y);
                break;
        }

        if (HALL.equals(destination)) {
            add(points, "TSA entrance", 0.319, TOP_Y);
            return points;
        }

        if (TOILET.equals(destination)) {
            // Toilet is LEFT of A301, at the central stall block. Approach
            // the doorway from the SOUTH corridor; do not draw through stalls.
            // Approx. screen position (399, 655) in the supplied phone image.
            add(points, "Toilet entrance approach", 0.578, TOP_Y);
            add(points, "Toilet doorway - verify on site", 0.578, 0.350);
            return points;
        }

        if (A301.equals(destination)) {
            // A301 south door is just LEFT of its staircase, not at room centre.
            // The route ends at the door threshold rather than inside the room.
            add(points, "A301 south-door junction", 0.684, TOP_Y);
            add(points, "A301 doorway", 0.684, 0.344);
            return points;
        }

        // Follow the top corridor towards the right-hand branch.
        add(points, "Right corridor junction", RIGHT_X, TOP_Y);

        switch (destination) {
            case A302:
                // Old turn at RIGHT_X (0.702) went UP into the staircase wall.
                // Proceed farther RIGHT along the corridor into the vestibule,
                // then turn slightly UP and RIGHT through A302's left-side door.
                add(points, "A302 vestibule approach", 0.732, TOP_Y);
                add(points, "A302 safe UP turn", 0.732, 0.342);
                add(points, "A302 doorway", 0.771, 0.342);
                break;

            case A303:
                // Keep the already established A303 corridor branch unchanged.
                add(points, "A303 doorway branch", 0.785, TOP_Y);
                break;

            case A306:
                // Confirmed A306 UPPER right-hand doorway, not the middle doorway.
                // Walk along upper corridor, DOWN a short distance, then LEFT.
                add(points, "A306 upper-door corridor turn", RIGHT_X, 0.405);
                add(points, "A306 upper doorway", 0.650, 0.405);
                break;

            case SCIENCE:
                // Confirmed LOWER Science Lab doorway near the staircase.
                // Walk farther DOWN the right corridor, then turn RIGHT.
                add(points, "Science Lab lower-door corridor turn", RIGHT_X, 0.665);
                add(points, "A304/305 Science Lab lower doorway", 0.766, 0.665);
                break;

            default:
                throw new IllegalArgumentException(
                        "Unexpected Level 3 destination: " + destination);
        }
        return points;
    }

    private static void add(List<RouteMapView.RoutePoint> points,
                            String label, double x, double y) {
        if (x < 0.0 || x > 1.0 || y < 0.0 || y > 1.0) {
            throw new IllegalArgumentException("Invalid Level 3 point: " + label);
        }
        points.add(new RouteMapView.RoutePoint(label, points.size() + 1, x, y));
    }
}
