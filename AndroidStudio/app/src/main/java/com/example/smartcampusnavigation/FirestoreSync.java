package com.example.smartcampusnavigation;

import android.app.Activity;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Central Firestore publisher for local Stampin floor routes.
 * Levels 3 and 4 share the same upload pipeline and administrator check.
 * Future Levels 1 and 2 can be added in sourceFor() without duplicating Firestore code.
 * Uploads NEVER intentionally overwrite an existing route; Office has an
 * explicit, separate update path. Firestore Security Rules must enforce admin writes.
 *
 * This class writes data only after an admin taps an explicit confirmation dialog.
 */
public final class FirestoreSync {
    private FirestoreSync() { }

    private static final String COLLECTION = "routes";
    private static final String OFFICE_ROUTE_ID = "stampin_l4_lift_to_office";
    private static final String BACKUP_FIELD = "officeRouteBackupBeforeB3UpRight";
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    /** Minimal adapter for a floor's VERIFIED local routes. */
    private interface RouteSource {
        List<String> destinations();
        boolean supports(String destination);
        String canonicalName(String destination);
        List<RouteMapView.RoutePoint> fromLift(String destination);
        String mapResource();
        String sourceName();
    }

    private static RouteSource sourceFor(int floor) {
        switch (floor) {
            case 3:
                return new RouteSource() {
                    public List<String> destinations() { return Level3LocalRoutes.destinations(); }
                    public boolean supports(String d) { return Level3LocalRoutes.supports(d); }
                    public String canonicalName(String d) { return Level3LocalRoutes.canonicalName(d); }
                    public List<RouteMapView.RoutePoint> fromLift(String d) { return Level3LocalRoutes.fromLift(d); }
                    public String mapResource() { return "level3_map"; }
                    public String sourceName() { return "Level3LocalRoutes (verified 2026-12-03)"; }
                };
            case 4:
                return new RouteSource() {
                    public List<String> destinations() { return Level4LocalRoutes.firestoreDestinations(); }
                    public boolean supports(String d) { return Level4LocalRoutes.supports(d); }
                    public String canonicalName(String d) { return Level4LocalRoutes.canonicalName(d); }
                    public List<RouteMapView.RoutePoint> fromLift(String d) { return Level4LocalRoutes.fromLift(d); }
                    public String mapResource() { return "level4_map"; }
                    public String sourceName() { return "Level4LocalRoutes (verified locally)"; }
                };
            // Future Level 1 or Level 2: add ONE new case here returning
            // destinations(), supports(), canonicalName(), fromLift(), etc.
            // publishFloor() and Firestore document shape remain unchanged.
            default:
                throw new IllegalArgumentException("No verified Firestore route provider for Level " + floor);
        }
    }

    /** One canonical ID function for navigation reads and admin writes. */
    public static String routeId(int floor, String destination) {
        RouteSource src = sourceFor(floor);
        String canonical = src.canonicalName(destination);
        if (floor == 4 && Level4LocalRoutes.TOILET.equals(canonical)) {
            throw new IllegalArgumentException("Toilet route is local-only and must not use Firestore.");
        }
        if (!src.supports(canonical)) {
            throw new IllegalArgumentException("Unsupported Level " + floor + " destination: " + destination);
        }
        // Keep the previously published hall document ID stable after renaming the UI label.
        String storageName = floor == 3 && Level3LocalRoutes.HALL.equals(canonical)
                ? Level3LocalRoutes.LEGACY_HALL : canonical;
        String slug = storageName.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return "stampin_l" + floor + "_lift_to_" + slug;
    }

    public static void publishLevel3(Activity activity, Runnable afterSuccess) {
        publishFloor(3, activity, afterSuccess);
    }

    public static void publishLevel4(Activity activity, Runnable afterSuccess) {
        publishFloor(4, activity, afterSuccess);
    }

    /** Shared initial-upload operation; intentionally refuses to replace existing routes. */
    public static void publishFloor(int floor, Activity activity, Runnable afterSuccess) {
        final RouteSource source;
        try { source = sourceFor(floor); }
        catch (RuntimeException e) { show(activity, message(e)); return; }
        if (BUSY.get()) { show(activity, "A Firebase route operation is already running."); return; }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { show(activity, "Sign in as an administrator first."); return; }
        final String uid = user.getUid();
        final FirebaseFirestore db = FirebaseFirestore.getInstance();
        verifyAdmin(activity, db, uid, () -> {
            List<String> rooms = source.destinations();
            new AlertDialog.Builder(activity)
                    .setTitle("Upload Level " + floor + " Lift routes (" + rooms.size() + ")?")
                    .setMessage("This publishes the verified Level " + floor
                            + " routes to routes/stampin_l" + floor + "_lift_to_* .\n\n"
                            + "Existing route documents and routePoints will not be replaced."
                            + " If any already exists, this floor's upload is cancelled.\n\n"
                            + "Other floors, BLE and QR settings stay unchanged.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Upload Level " + floor, (dialog, which) -> {
                        if (!BUSY.compareAndSet(false, true)) {
                            show(activity, "Another route upload/update is in progress.");
                            return;
                        }
                        prepareAndUpload(floor, source, activity, db, uid, afterSuccess);
                    }).show();
        }, e -> show(activity, "Admin verification failed: " + message(e)));
    }

    private interface FailureCallback { void onError(Exception e); }

    private static void verifyAdmin(Activity activity, FirebaseFirestore db,
                                    String uid, Runnable onVerified,
                                    FailureCallback onError) {
        db.collection("admins").document(uid).get(Source.SERVER)
                .addOnSuccessListener(activity, admin -> {
                    FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                    if (current == null || !uid.equals(current.getUid())
                            || !admin.exists() || !"admin".equals(admin.getString("role"))) {
                        onError.onError(new SecurityException("Administrator permission required."));
                        return;
                    }
                    onVerified.run();
                }).addOnFailureListener(activity, onError::onError);
    }

    private static void prepareAndUpload(int floor, RouteSource source, Activity activity,
                                         FirebaseFirestore db, String uid,
                                         Runnable afterSuccess) {
        final List<String> rooms;
        try {
            rooms = new ArrayList<>(source.destinations());
            if (rooms.isEmpty() || (floor == 3 && rooms.size() != 9)
                    || (floor == 4 && rooms.size() != 10))
                throw new IllegalStateException("Expected verified Level " + floor + " route list.");
            Set<String> ids = new HashSet<>();
            int writes = 0;
            for (String room : rooms) {
                if (!ids.add(routeId(floor, room)))
                    throw new IllegalStateException("Duplicate route ID: " + room);
                List<RouteMapView.RoutePoint> points = source.fromLift(room);
                validateFloorRoute(floor, room, points);
                writes += 1 + points.size();
            }
            if (writes > 450) throw new IllegalStateException("Too many writes for one batch.");
        } catch (RuntimeException e) {
            fail(activity, "Upload preparation failed: " + message(e));
            return;
        }
        // Re-check admin on the server immediately before reading current routes.
        verifyAdmin(activity, db, uid,
                () -> checkExisting(floor, source, rooms, activity, db, afterSuccess),
                e -> fail(activity, "Admin check failed: " + message(e)));
    }

    private static void checkExisting(int floor, RouteSource source,
                                      List<String> rooms, Activity activity,
                                      FirebaseFirestore db, Runnable afterSuccess) {
        List<Task<?>> checks = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (String room : rooms) {
            String id = routeId(floor, room);
            DocumentReference parent = db.collection(COLLECTION).document(id);
            checks.add(parent.get(Source.SERVER));
            labels.add(id);
            // Guard against orphaned subcollections even when the parent is absent.
            checks.add(parent.collection("routePoints").limit(1).get(Source.SERVER));
            labels.add(id + "/routePoints");
        }
        Tasks.whenAllComplete(checks).addOnSuccessListener(activity, ignored -> {
            for (int i = 0; i < checks.size(); i++) {
                Task<?> check = checks.get(i);
                if (!check.isSuccessful()) {
                    fail(activity, "Unable to verify " + labels.get(i) + ": " + message(check.getException()));
                    return;
                }
                Object result = check.getResult();
                if ((result instanceof DocumentSnapshot && ((DocumentSnapshot) result).exists())
                        || (result instanceof QuerySnapshot && !((QuerySnapshot) result).isEmpty())) {
                    fail(activity, "Existing route found at " + labels.get(i)
                            + ". No route from this floor was uploaded.");
                    return;
                }
            }
            writeRoutes(floor, source, rooms, activity, db, afterSuccess);
        }).addOnFailureListener(activity, e -> fail(activity, "Route preflight failed: " + message(e)));
    }

    private static void writeRoutes(int floor, RouteSource source, List<String> rooms,
                                    Activity activity, FirebaseFirestore db,
                                    Runnable afterSuccess) {
        try {
            WriteBatch batch = db.batch();
            int pointCount = 0;
            for (String room : rooms) {
                List<RouteMapView.RoutePoint> points = source.fromLift(room);
                validateFloorRoute(floor, room, points);
                DocumentReference parent = db.collection(COLLECTION).document(routeId(floor, room));
                Map<String, Object> meta = new HashMap<>();
                meta.put("campus", "Stampin");
                meta.put("floor", floor);
                meta.put("start", "Lift");
                meta.put("destination", room);
                meta.put("published", true);
                meta.put("coordinateSystem", "normalized_0_to_1");
                meta.put("mapResource", source.mapResource());
                meta.put("source", source.sourceName());
                meta.put("waypointCount", points.size());
                meta.put("updatedAt", FieldValue.serverTimestamp());
                batch.set(parent, meta);
                for (int i = 0; i < points.size(); i++) {
                    RouteMapView.RoutePoint p = points.get(i);
                    Map<String, Object> fields = new HashMap<>();
                    fields.put("name", p.name);
                    fields.put("order", i + 1);
                    fields.put("x", p.x);
                    fields.put("y", p.y);
                    batch.set(parent.collection("routePoints").document(pointId(i + 1)), fields);
                    pointCount++;
                }
            }
            final int count = pointCount;
            batch.commit().addOnSuccessListener(activity, ignored -> {
                BUSY.set(false);
                Toast.makeText(activity, "Level " + floor + " Firestore upload completed", Toast.LENGTH_LONG).show();
                show(activity, "Uploaded " + rooms.size() + " routes, " + count
                        + " waypoints to Level " + floor + ". Check Firestore Console.");
                if (afterSuccess != null && !activity.isFinishing()) afterSuccess.run();
            }).addOnFailureListener(activity, e -> fail(activity, "Firebase write failed: " + message(e)));
        } catch (RuntimeException e) {
            fail(activity, "Upload cancelled: " + message(e));
        }
    }

    private static void validateFloorRoute(int floor, String room,
                                           List<RouteMapView.RoutePoint> points) {
        if (points == null || points.size() < (floor == 3 ? 3 : 2) || points.size() > 50)
            throw new IllegalStateException("Incomplete route: " + room);
        for (RouteMapView.RoutePoint p : points) {
            if (p == null || p.name == null || p.name.isEmpty()
                    || !Double.isFinite(p.x) || !Double.isFinite(p.y)
                    || p.x < 0 || p.x > 1 || p.y < 0 || p.y > 1)
                throw new IllegalStateException("Invalid coordinate in " + room);
        }
        if (floor == 3) {
            RouteMapView.RoutePoint start = points.get(0);
            if (Math.abs(start.x - 0.482) > 0.000001 || Math.abs(start.y - 0.731) > 0.000001)
                throw new IllegalStateException("Level 3 Lift starting position changed: " + room);
            RouteMapView.RoutePoint last = points.get(points.size() - 1);
            if (Level3LocalRoutes.A306.equals(room)
                    && (Math.abs(last.x - 0.650) > 0.000001
                    || Math.abs(last.y - 0.405) > 0.000001))
                throw new IllegalStateException("A306 latest doorway coordinates not present.");
            if (Level3LocalRoutes.SCIENCE.equals(room)
                    && (Math.abs(last.x - 0.766) > 0.000001
                    || Math.abs(last.y - 0.665) > 0.000001))
                throw new IllegalStateException("Science Lab latest doorway coordinates not present.");
        }
    }

    // ------------------------------------------------------------------
    // Update one existing Office route after its coordinates were verified.
    // Preserves old waypoints under BACKUP_FIELD before replacing them.
    // The other nine routes, BLE settings, and QR records are not touched.
    // ------------------------------------------------------------------

    public static void updateLevel4Office(Activity activity, Runnable afterSuccess) {
        if (BUSY.get()) {
            show(activity, "An Office update is already in progress.");
            return;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            show(activity, "Sign in as a Firebase administrator first.");
            return;
        }

        final List<RouteMapView.RoutePoint> localPoints =
                Level4LocalRoutes.fromLift(Level4LocalRoutes.OFFICE);
        if (!validLocalRoute(localPoints)) {
            show(activity, "Your Level4LocalRoutes.java has invalid Office points. "
                    + "Install the confirmed B3 -> UP -> RIGHT version first.");
            return;
        }

        new AlertDialog.Builder(activity)
                .setTitle("Update ONLY Lift to Office?")
                .setMessage("Target: routes/" + OFFICE_ROUTE_ID + "/routePoints\n\n"
                        + "B3: (0.820, 0.280)\n"
                        + "UP: (0.820, 0.245)\n"
                        + "RIGHT to Office: (0.920, 0.245)\n\n"
                        + "Other Level 4 routes, BLE and QR are unchanged. "
                        + "Existing Office waypoints will be backed up before replacement.\n\n"
                        + "Upload the confirmed Office coordinates now?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update Office", (dialog, which) -> {
                    if (BUSY.get()) {
                        show(activity, "Another route operation is already running.");
                        return;
                    }
                    if (!BUSY.compareAndSet(false, true)) {
                        show(activity, "Another route operation is already running.");
                        return;
                    }
                    verifyAdminAndPublish(activity, user.getUid(), localPoints, afterSuccess);
                }).show();
    }

    private static boolean validLocalRoute(List<RouteMapView.RoutePoint> points) {
        if (points == null || points.size() < 7 || points.size() > 50) return false;
        int n = points.size();
        RouteMapView.RoutePoint b3 = points.get(n - 3);
        RouteMapView.RoutePoint up = points.get(n - 2);
        RouteMapView.RoutePoint right = points.get(n - 1);
        if (!"B3 Second Turn".equals(b3.name)
                || Math.abs(b3.x - 0.820) > 0.000001
                || Math.abs(b3.y - 0.280) > 0.000001
                || Math.abs(up.x - 0.820) > 0.000001
                || Math.abs(up.y - 0.245) > 0.000001
                || Math.abs(right.x - 0.920) > 0.000001
                || Math.abs(right.y - 0.245) > 0.000001) return false;
        for (RouteMapView.RoutePoint p : points) {
            if (!Double.isFinite(p.x) || !Double.isFinite(p.y)
                    || p.x < 0 || p.x > 1 || p.y < 0 || p.y > 1) return false;
        }
        return true;
    }

    private static void verifyAdminAndPublish(Activity activity, String userId,
                                              List<RouteMapView.RoutePoint> points,
                                              Runnable afterSuccess) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("admins").document(userId).get(Source.SERVER)
                .addOnSuccessListener(activity, admin -> {
                    FirebaseUser now = FirebaseAuth.getInstance().getCurrentUser();
                    if (now == null || !userId.equals(now.getUid())
                            || !admin.exists() || !"admin".equals(admin.getString("role"))) {
                        fail(activity, "Admin permission required. No data was changed.");
                        return;
                    }
                    readExistingOffice(activity, db, points, afterSuccess);
                })
                .addOnFailureListener(activity, e -> fail(activity,
                        "Could not verify administrator: " + message(e)));
    }

    private static void readExistingOffice(Activity activity, FirebaseFirestore db,
                                           List<RouteMapView.RoutePoint> points,
                                           Runnable afterSuccess) {
        DocumentReference route = db.collection(COLLECTION).document(OFFICE_ROUTE_ID);
        route.get(Source.SERVER).addOnSuccessListener(activity, parent -> {
            if (!parent.exists()) {
                fail(activity, "Office route does not exist in Firestore. "
                        + "Use the initial route importer first. No data was changed.");
                return;
            }
            route.collection("routePoints").orderBy("order").get(Source.SERVER)
                    .addOnSuccessListener(activity, old ->
                            replaceOfficePoints(activity, db, route, parent, old,
                                    points, afterSuccess))
                    .addOnFailureListener(activity, e -> fail(activity,
                            "Cannot read existing Office points: " + message(e)));
        }).addOnFailureListener(activity, e -> fail(activity,
                "Cannot read Office route: " + message(e)));
    }

    private static void replaceOfficePoints(Activity activity, FirebaseFirestore db,
                                            DocumentReference route,
                                            DocumentSnapshot parent,
                                            QuerySnapshot oldSnapshot,
                                            List<RouteMapView.RoutePoint> newPoints,
                                            Runnable afterSuccess) {
        List<DocumentSnapshot> oldPoints = oldSnapshot.getDocuments();
        if (oldPoints.isEmpty() || oldPoints.size() > 50) {
            fail(activity, "Expected an existing Office route with 1–50 points. "
                    + "Nothing was changed.");
            return;
        }
        // Protect customized or unexpected Firestore structures. Only the
        // original importer numbering scheme is automatically replaceable.
        for (int i = 0; i < oldPoints.size(); i++) {
            DocumentSnapshot d = oldPoints.get(i);
            String expectedId = pointId(i + 1);
            Object order = d.get("order");
            Object x = d.get("x");
            Object y = d.get("y");
            if (!expectedId.equals(d.getId())
                    || !(order instanceof Number)
                    || ((Number) order).intValue() != i + 1
                    || !(x instanceof Number) || !(y instanceof Number)) {
                fail(activity, "Office waypoints do not use point_01, point_02... "
                        + "with sequential order. Back up and edit manually instead. "
                        + "No data was changed.");
                return;
            }
        }

        if (sameRoute(oldPoints, newPoints)) {
            BUSY.set(false);
            show(activity, "Office Firestore route already matches your confirmed "
                    + "local route. No update required.");
            return;
        }

        WriteBatch batch = db.batch();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("waypointCount", newPoints.size());
        metadata.put("source", "Level4LocalRoutes Office B3-UP-RIGHT 2026-12-02");
        metadata.put("updatedAt", FieldValue.serverTimestamp());
        // Save the entire previous Office path once so it can be recovered.
        if (parent.get(BACKUP_FIELD) == null) {
            List<Map<String, Object>> backup = new ArrayList<>();
            for (DocumentSnapshot d : oldPoints) {
                Map<String, Object> b = new HashMap<>();
                b.put("documentId", d.getId());
                b.put("fields", d.getData());
                backup.add(b);
            }
            metadata.put(BACKUP_FIELD, backup);
            metadata.put("officeRouteBackupAt", FieldValue.serverTimestamp());
        }
        batch.set(route, metadata, SetOptions.merge());

        for (int i = 0; i < newPoints.size(); i++) {
            RouteMapView.RoutePoint p = newPoints.get(i);
            Map<String, Object> fields = new HashMap<>();
            fields.put("name", p.name);
            fields.put("order", i + 1);
            fields.put("x", p.x);
            fields.put("y", p.y);
            batch.set(route.collection("routePoints").document(pointId(i + 1)),
                    fields, SetOptions.merge());
        }
        // The previous Office route may contain an extra intermediate turn.
        // Delete only its surplus point_XX documents after backing them up.
        for (int i = newPoints.size(); i < oldPoints.size(); i++) {
            batch.delete(oldPoints.get(i).getReference());
        }

        batch.commit().addOnSuccessListener(activity, ignored -> {
            BUSY.set(false);
            Toast.makeText(activity, "Office Firestore route updated", Toast.LENGTH_LONG).show();
            if (afterSuccess != null && !activity.isFinishing()) afterSuccess.run();
            show(activity, "Office route updated: " + newPoints.size()
                    + " points. Reopen Lift → Office to verify Firebase data. "
                    + "The old Office waypoints are stored in the route document's "
                    + BACKUP_FIELD + " field.");
        }).addOnFailureListener(activity, e -> fail(activity,
                "Firestore update failed: " + message(e)
                        + "\nNo partial update was committed."));
    }

    private static boolean sameRoute(List<DocumentSnapshot> existing,
                                     List<RouteMapView.RoutePoint> target) {
        if (existing.size() != target.size()) return false;
        for (int i = 0; i < target.size(); i++) {
            RouteMapView.RoutePoint p = target.get(i);
            DocumentSnapshot d = existing.get(i);
            Object oldName = d.get("name");
            Number oldX = (Number) d.get("x");
            Number oldY = (Number) d.get("y");
            if (!p.name.equals(oldName)
                    || Math.abs(p.x - oldX.doubleValue()) > 0.0000001
                    || Math.abs(p.y - oldY.doubleValue()) > 0.0000001) return false;
        }
        return true;
    }

    private static String pointId(int order) {
        return String.format(Locale.US, "point_%02d", order);
    }

    private static void fail(Activity activity, String text) {
        BUSY.set(false);
        show(activity, text);
    }

    private static String message(Exception e) {
        return e == null ? "Unknown error" : String.valueOf(e.getMessage());
    }

    private static void show(Activity activity, String text) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity).setMessage(text)
                .setPositiveButton("OK", null).show();
    }
}
