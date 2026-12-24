package com.example.smartcampusnavigation;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Stampin Level 2 routes: a floorplan-traced DRAFT for A201-A208, plus
 * independently saved, user-confirmed routes for any supported destination.
 *
 * NOTE: The draft is not surveyed or verified on site. Some doors/connecting
 * passages need confirmation. Never present a draft as measured navigation,
 * BLE positioning, an accessibility route, or a guaranteed walkable path.
 *
 * Pixel positions match the supplied, unaltered 1086 x 1448 Level 2 image
 * distributed as drawable-nodpi/level2_route_plan.png. Do not use these values
 * with a cropped/reframed image or with a different floorplan asset.
 *
 * Points use the same 0..1 convention as RouteMapView.
 */
public final class Level2LocalRoutes {
    public static final String LIFT = "Lift";
    private static final int WIDTH = 1086, HEIGHT = 1448;
    private static final String PREFS = "scns_stampin_l2_routes_v1";
    private static final String[] DESTINATIONS = {
            "A201", "A202", "A203", "A204", "A205", "A206", "A207", "A208",
            "Academic Office", "Open Computer Lab", "Lounge",
            "ASSA i-Universiti Office", "LYN Room", "Lecturer Room",
            "Student Management Room", "Toilet"
    };

    private Level2LocalRoutes() { }

    public static List<String> destinations() {
        List<String> rooms = new ArrayList<>();
        Collections.addAll(rooms, DESTINATIONS);
        return rooms;
    }

    public static boolean supports(String room) {
        if (room == null) return false;
        for (String item : DESTINATIONS) if (item.equals(room)) return true;
        return false;
    }

    public static boolean hasSuggestedRoute(String room) {
        return room != null && room.matches("A20[1-8]");
    }

    private static String key(String room) {
        return "l2_lift_to_" + room.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
    }

    public static boolean hasUserRoute(Context context, String room) {
        if (!supports(room)) return false;
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(room), "");
        return raw != null && !raw.isEmpty() && !isUneditedV1Draft(raw, room);
    }

    private static RouteMapView.RoutePoint point(String name, int order, int x, int y) {
        return new RouteMapView.RoutePoint(name, order,
                x / (double) WIDTH, y / (double) HEIGHT);
    }

    private static void add(List<RouteMapView.RoutePoint> points, String label, int x, int y) {
        points.add(point(label, points.size() + 1, x, y));
    }

    /**
     * Floorplan TRACE version 2 (NOT an on-site verified accessible route).
     * The common parts trace the walkable L2 CORRIDOR CENTERLINES.
     * Branches end at the DOORWAY, not inside a classroom.
     *
     * NOTE: x/y refer to the ORIGINAL 1086x1448 image, not a resized screen.
     * A208 sits above the short E-W connecting passage at y≈605. The passage
     * below its south wall has two doors (near x≈460 and x≈375); do NOT draw
     * through the A208 classroom itself. This transition must be confirmed
     * on site before treating these draft routes as real public paths.
     */
    public static List<RouteMapView.RoutePoint> suggestedRoute(String room) {
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        if (!hasSuggestedRoute(room)) return points;

        // Fixed BLUE start in the public main corridor next to the Lift lobby;
        // this is NOT live positioning or a claim that the lift door is here.
        add(points, "Lift-side corridor", 480, 990);

        if ("A201".equals(room) || "A202".equals(room)
                || "A203".equals(room) || "A204".equals(room)) {
            // Enter LOUNGE at right-hand doorway. NEVER cut through its wall.
            add(points, "Lounge doorway", 450, 990);
            add(points, "Lounge centre aisle", 422, 990);
            switch (room) {
                case "A201":
                    add(points, "A201 south aisle turn", 399, 990);
                    add(points, "Approach A201 entrance", 399, 1050);
                    add(points, "A201 doorway (verify)", 399, 1063);
                    break;
                case "A202":
                    add(points, "A202 south aisle turn", 365, 990);
                    add(points, "Approach A202 entrance", 365, 1050);
                    add(points, "A202 doorway (verify)", 365, 1063);
                    break;
                case "A203":
                    add(points, "A203 north aisle turn", 307, 990);
                    add(points, "Approach A203 entrance", 307, 955);
                    add(points, "A203 doorway (verify)", 307, 945);
                    break;
                case "A204":
                    add(points, "A204 north aisle turn", 387, 990);
                    add(points, "Approach A204 entrance", 387, 955);
                    add(points, "A204 doorway (verify)", 387, 945);
                    break;
            }
        } else {
            // Main public corridor -> short passage BELOW A208 -> narrow
            // classroom corridor. Turns are kept orthogonal as L3/L4 routes.
            add(points, "Main corridor middle", 480, 800);
            add(points, "Main corridor north", 480, 605);
            add(points, "Connecting passage east doorway (verify)", 459, 605);
            add(points, "Connecting passage centre", 428, 605);
            add(points, "Classroom corridor junction", 389, 605);
            switch (room) {
                case "A205":
                    add(points, "A205 doorway (verify)", 374, 605);
                    break;
                case "A206":
                    add(points, "Classroom corridor north", 389, 482);
                    add(points, "A206 doorway (verify)", 375, 482);
                    break;
                case "A207":
                    add(points, "Classroom corridor north", 389, 405);
                    add(points, "A207 doorway (verify)", 375, 405);
                    break;
                case "A208":
                    add(points, "Classroom corridor north", 389, 562);
                    add(points, "A208 doorway (verify)", 401, 562);
                    break;
            }
        }
        return points;
    }

    /**
     * Some users saved the PREVIOUS UNEDITED draft in SharedPreferences.
     * Recognize only the exact old untouched array, never delete custom work.
     * When matched, show the corrected version 2 suggestion automatically.
     */
    private static boolean isUneditedV1Draft(String raw, String room) {
        int[][] tail;
        switch (room) {
            case "A201": tail = new int[][] {{478,948},{449,948},{419,960},{400,965},{400,1015},{405,1034}}; break;
            case "A202": tail = new int[][] {{478,948},{449,948},{419,960},{350,960},{344,1014},{343,1034}}; break;
            case "A203": tail = new int[][] {{478,948},{449,948},{419,960},{314,958},{310,936},{309,918}}; break;
            case "A204": tail = new int[][] {{478,948},{449,948},{419,960},{390,951},{390,935},{388,919}}; break;
            case "A205": tail = new int[][] {{478,602},{467,605},{438,605},{388,605},{368,606}}; break;
            case "A206": tail = new int[][] {{478,602},{467,605},{438,605},{388,605},{388,560},{369,561}}; break;
            case "A207": tail = new int[][] {{478,602},{467,605},{438,605},{388,605},{388,393},{371,393}}; break;
            case "A208": tail = new int[][] {{478,602},{467,605},{438,605},{388,605},{388,562},{400,562}}; break;
            default: return false;
        }
        try {
            JSONArray data = new JSONArray(raw);
            if (data.length() != tail.length + 3) return false;
            int[][] header = {{525,961},{508,935},{478,935}};
            for (int i=0; i<data.length(); i++) {
                int[] xy = i < header.length ? header[i] : tail[i-header.length];
                JSONObject obj = data.getJSONObject(i);
                if (Math.abs(obj.getDouble("x") - xy[0]/(double)WIDTH) > 0.00001
                        || Math.abs(obj.getDouble("y") - xy[1]/(double)HEIGHT) > 0.00001) return false;
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Return locally SAVED route when possible. If none exists, use the clearly
     * labelled, map-traced suggestion for A201-A208. Other rooms stay blank.
     */
    public static List<RouteMapView.RoutePoint> read(Context context, String room) {
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        if (!supports(room)) return points;
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(room), "");
        if (raw == null || raw.isEmpty() || isUneditedV1Draft(raw, room))
            return suggestedRoute(room);
        try {
            JSONArray data = new JSONArray(raw);
            if (data.length() < 2 || data.length() > 80) return suggestedRoute(room);
            for (int i = 0; i < data.length(); i++) {
                JSONObject obj = data.getJSONObject(i);
                double x = obj.getDouble("x"), y = obj.getDouble("y");
                if (!Double.isFinite(x) || !Double.isFinite(y)
                        || x < 0 || x > 1 || y < 0 || y > 1) return suggestedRoute(room);
                points.add(new RouteMapView.RoutePoint(i == 0 ? LIFT :
                        i == data.length() - 1 ? room : "Corridor", i + 1, x, y));
            }
        } catch (JSONException | IllegalArgumentException ex) {
            return suggestedRoute(room);
        }
        return points;
    }

    public static boolean save(Context context, String room, List<RouteMapView.RoutePoint> points) {
        if (!supports(room) || points == null || points.size() < 2 || points.size() > 80)
            return false;
        JSONArray data = new JSONArray();
        for (RouteMapView.RoutePoint p : points) {
            if (p == null || !Double.isFinite(p.x) || !Double.isFinite(p.y)
                    || p.x < 0 || p.x > 1 || p.y < 0 || p.y > 1) return false;
            JSONObject obj = new JSONObject();
            try { obj.put("x", p.x); obj.put("y", p.y); }
            catch (JSONException e) { return false; }
            data.put(obj);
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(key(room), data.toString()).commit();
    }
}
