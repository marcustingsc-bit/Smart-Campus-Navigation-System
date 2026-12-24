package com.example.smartcampusnavigation;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Two-stage Stampin cross-floor navigation: source floor -> lift, then
 * destination floor lift -> selected classroom. Does NOT fake a BLE fix.
 * Each leg requires real Firestore routePoints to draw a red route.
 * The floor-change button is a manual confirmation until indoor floor detection
 * has actually been validated on site.
 */
public class CrossFloorNavigationActivity extends LanguageActivity {
    private String startLevel, start, destinationLevel, destination;
    private RouteMapView mapView;
    private TextView title, routeLabel, status;
    private final List<RouteMapView.RoutePoint> points = new ArrayList<>();
    private boolean firstLegAvailable;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cross_floor_navigation);
        startLevel = extra("startLevel");
        start = extra("start");
        destinationLevel = extra("destinationLevel");
        destination = extra("destination");
        title = findViewById(R.id.crossTitle);
        routeLabel = findViewById(R.id.crossRouteLabel);
        status = findViewById(R.id.crossStatus);
        mapView = findViewById(R.id.crossFloorMap);
        findViewById(R.id.crossBack).setOnClickListener(v -> finish());
        findViewById(R.id.crossNext).setOnClickListener(v -> confirmFloorChange());

        if (!CampusNavigationScope.allows(this, CampusNavigationScope.STAMPIN)) {
            Toast.makeText(this,AppLanguage.t(this, "This navigation belongs to Stampin."), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        title.setText(NavigationI18n.crossTitle(this, startLevel));
        routeLabel.setText(NavigationI18n.crossRoute(this, start, destinationLevel, destination));
        int image = imageFor(startLevel);
        if (image == 0) {
            status.setText(AppLanguage.t(this, "Starting floor image not found; cannot display map."));
            return;
        }
        mapView.setFloorPlanResource(image);
        mapView.setRoutePoints(Collections.emptyList());
        // For verified Level 3/4 rooms use the same local geometry as the
        // regular navigation screens, so outdated Firestore points cannot
        // replace the approved doorway routes.
        if (!showApprovedLocalFirstLeg()) {
            status.setText(NavigationI18n.crossChecking(this, start, startLevel));
            fetchLeg(false);
        }
    }

    private boolean showApprovedLocalFirstLeg() {
        boolean onLevel2 = "Level 2".equals(startLevel);
        boolean onLevel3 = "Level 3".equals(startLevel);
        boolean onLevel4 = "Level 4".equals(startLevel);
        if (!onLevel2 && !onLevel3 && !onLevel4) return false;
        String lift = liftFor(startLevel);
        if (lift.equals(start)) {
            firstLegAvailable = true;
            List<RouteMapView.RoutePoint> noWalkingLeg = new ArrayList<>();
            mapView.setRoutePoints(noWalkingLeg);
            status.setText(AppLanguage.t(this,
                    "You are starting at the lift. Take the lift and manually confirm the destination floor before continuing."));
            return true;
        }
        List<RouteMapView.RoutePoint> localRoute;
        if (onLevel2 && Level2LocalRoutes.supports(start)) {
            localRoute = new ArrayList<>(Level2LocalRoutes.read(this, start));
        } else if (onLevel3 && Level3LocalRoutes.supports(start)) {
            localRoute = new ArrayList<>(Level3LocalRoutes.fromLift(start));
        } else if (onLevel4 && Level4LocalRoutes.supports(start)) {
            localRoute = new ArrayList<>(Level4LocalRoutes.fromLift(start));
        } else return false;
        if (localRoute.size() < 2) return false;
        Collections.reverse(localRoute);
        points.clear();
        points.addAll(localRoute);
        firstLegAvailable = true;
        mapView.setRoutePoints(points);
        RouteMapView.RoutePoint first = points.get(0);
        mapView.setCurrentLocation("Selected start (not BLE)", first.x, first.y);
        status.setText(AppLanguage.t(this,
                "Follow the approved map route to the lift. The blue point shows your selected starting point, not your live BLE position. Confirm the destination floor after taking the lift."));
        return true;
    }

    private String extra(String key) {
        String value = getIntent().getStringExtra(key);
        return value == null ? "" : value;
    }

    private static String liftFor(String level) {
        if ("Level 1".equals(level)) return "Lift (Level 1)";
        if ("Level 3".equals(level)) return Level3LocalRoutes.LIFT;
        if ("Level 4".equals(level)) return "Lift (Level 4)";
        return "Lift";
    }

    private int imageFor(String level) {
        switch (level) {
            case "Level 1": return R.drawable.level1_map;
            case "Level 2": return R.drawable.level2_map;
            case "Level 3": return R.drawable.level3_map;
            case "Level 4": return R.drawable.level4_map;
            default: return 0;
        }
    }

    private static String slug(String value) {
        return value.toLowerCase(Locale.US).trim()
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    private String routeId(boolean reverse) {
        if ("Level 4".equals(startLevel) && "Android Lab".equals(start)) {
            return "android_lab_to_lift"; // known route in the existing project
        }
        String floor = startLevel.replaceAll("[^0-9]", "");
        String first = reverse ? liftFor(startLevel) : start;
        String second = reverse ? start : liftFor(startLevel);
        return "stampin_l" + floor + "_" + slug(first) + "_to_" + slug(second);
    }

    private void fetchLeg(boolean reverse) {
        boolean knownL4Route = "Level 4".equals(startLevel) && "Android Lab".equals(start);
        if (reverse && knownL4Route) return;
        FirebaseFirestore.getInstance().collection("routes").document(routeId(reverse))
                .collection("routePoints").orderBy("order").get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    List<RouteMapView.RoutePoint> result = parse(snapshot);
                    if (result.size() < 2) {
                        if (!reverse && !knownL4Route) fetchLeg(true);
                        else noFirstLeg();
                        return;
                    }
                    if (reverse) Collections.reverse(result);
                    firstLegAvailable = true;
                    points.clear();
                    points.addAll(result);
                    mapView.setRoutePoints(points);
                    RouteMapView.RoutePoint first = points.get(0);
                    mapView.setCurrentLocation("Selected start (not BLE)", first.x, first.y);
                    status.setText(NavigationI18n.crossLoaded(this, start, liftFor(startLevel), destinationLevel));
                }).addOnFailureListener(error -> {
                    if (!reverse && !knownL4Route) fetchLeg(true);
                    else noFirstLeg();
                });
    }

    private List<RouteMapView.RoutePoint> parse(QuerySnapshot snapshot) {
        List<RouteMapView.RoutePoint> result = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            Object xRaw = document.get("x");
            Object yRaw = document.get("y");
            Object orderRaw = document.get("order");
            if (!(xRaw instanceof Number) || !(yRaw instanceof Number)
                    || !(orderRaw instanceof Number)) continue;
            double x = ((Number) xRaw).doubleValue();
            double y = ((Number) yRaw).doubleValue();
            if (x < 0 || x > 1 || y < 0 || y > 1) continue;
            String name = document.getString("name");
            result.add(new RouteMapView.RoutePoint(
                    name == null ? "Waypoint" : name,
                    ((Number) orderRaw).intValue(), x, y));
        }
        return result;
    }

    private void noFirstLeg() {
        firstLegAvailable = false;
        mapView.setRoutePoints(Collections.emptyList());
        mapView.setCurrentLocation("", -1, -1);
        status.setText(NavigationI18n.crossMissing(this, start, liftFor(startLevel)));
    }

    private void confirmFloorChange() {
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Confirm destination floor"))
                .setMessage(NavigationI18n.crossConfirm(this, destinationLevel, firstLegAvailable))
                .setNegativeButton(AppLanguage.t(this, "Not yet"), null)
                .setPositiveButton(AppLanguage.t(this, "Continue"), (dialog, which) -> openDestinationFloor())
                .show();
    }

    private void openDestinationFloor() {
        Intent go;
        if ("Level 3".equals(destinationLevel) && Level3LocalRoutes.supports(destination)) {
            go = new Intent(this, Level3NavigationActivity.class);
            go.putExtra("start", Level3LocalRoutes.LIFT);
            go.putExtra("destination", destination);
        } else if ("Level 4".equals(destinationLevel) && Level4LocalRoutes.supports(destination)) {
            go = new Intent(this, Level4NavigationActivity.class);
            go.putExtra("viaStairs", false);
            go.putExtra("start", "Lift");
            go.putExtra("destination", Level4LocalRoutes.canonicalName(destination));
        } else {
            // Level 1/2 floor map: route only appears if Firestore has its points.
            go = new Intent(this, CampusRouteActivity.class);
            go.putExtra("campus", "Stampin");
            go.putExtra("level", destinationLevel);
            go.putExtra("start", liftFor(destinationLevel));
            go.putExtra("destination", destination);
        }
        startActivity(go);
        finish();
    }
}
