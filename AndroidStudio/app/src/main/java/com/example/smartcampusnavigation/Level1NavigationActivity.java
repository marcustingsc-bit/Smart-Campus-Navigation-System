package com.example.smartcampusnavigation;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Level 1: camera + floorplan route only; NO Level 1 BLE beacons.
 * Firebase supplies route points when present, otherwise a labelled DEMO route is used.
 * Level 1 does not use steps, BLE, or live indoor-position tracking. Level 3/4 arrival MUST be manually confirmed
 * before starting that destination floor's existing BLE + Camera + QR navigator.
 */
public class Level1NavigationActivity extends LanguageActivity implements SensorEventListener {

    private static final int REQUEST_PERMISSIONS = 8101;
    private static final double MAP_ASPECT = 1385.0 / 1282.0;
    private static final float MAP_NORTH_OFFSET = 0f; // calibrate real map orientation

    private PreviewView cameraPreview;
    private RouteMapView level1MapView;
    private TextView txtRoute, txtCurrent, txtInstruction, txtArrow, txtArMessage, txtTracking;
    private Button btnLift, btnStairs, btnContinue;
    private Button btnCameraToggle;
    private FrameLayout cameraHost;
    private TextView cameraStatus;
    private ZoomableNavigationMap zoomMap;
    private boolean cameraVisible = true;
    private static final String STATE_CAMERA_VISIBLE = "level1_camera_visible";

    private SensorManager sensors;
    private Sensor rotationSensor;
    private ProcessCameraProvider cameraProvider;
    private boolean cameraRequested;
    private boolean headingReady;
    private float headingDegrees;

    private final List<RouteMapView.RoutePoint> route = new ArrayList<>();
    private int routeRequestVersion;
    private String start;
    private String finalDestination;
    private int targetFloor;
    private boolean viaStairs;
    // The screenshot marks TWO Level 1 staircase entries.
    // Keep the chosen connector consistent with the Level 4 exit.
    private String selectedStairExit = "UPPER";
    private boolean usingFirebase;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_level1_navigation);

        cameraPreview = findViewById(R.id.level1CameraPreview);
        level1MapView = findViewById(R.id.level1MapView);
        txtRoute = findViewById(R.id.txtLevel1Route);
        txtCurrent = findViewById(R.id.txtLevel1Current);
        txtInstruction = findViewById(R.id.txtFloorInstruction);
        txtArrow = findViewById(R.id.txtLevel1ArArrow);
        txtArMessage = findViewById(R.id.txtLevel1ArMessage);
        txtTracking = findViewById(R.id.txtLevel1Tracking);
        btnLift = findViewById(R.id.btnViaLift);
        btnStairs = findViewById(R.id.btnViaStairs);
        btnContinue = findViewById(R.id.btnGoLevel4);
        if (savedInstanceState != null) {
            cameraVisible = savedInstanceState.getBoolean(STATE_CAMERA_VISIBLE, true);
        }

        start = getIntent().getStringExtra("start");
        finalDestination = getIntent().getStringExtra("finalDestination");
        if (start == null || start.trim().isEmpty()) start = "Main Entrance";
        if (finalDestination == null || finalDestination.trim().isEmpty()) {
            finalDestination = "Lift";
        }
        // Explicit floor from Facilities; infer older recent routes for backward compatibility.
        targetFloor = getIntent().getIntExtra("classroomTargetFloor", 0);
        if ("Lift".equalsIgnoreCase(finalDestination) ||
                "Staircase".equalsIgnoreCase(finalDestination)) {
            targetFloor = 1;
        } else if (targetFloor == 0) {
            targetFloor = Level3LocalRoutes.supports(finalDestination) ? 3 : 4;
        }
        if (targetFloor == 4) {
            finalDestination = Level4LocalRoutes.canonicalName(finalDestination);
        }
        if (targetFloor != 1 && targetFloor != 3 && targetFloor != 4 ||
                (targetFloor == 3 && !Level3LocalRoutes.supports(finalDestination)) ||
                (targetFloor == 4 && !Level4LocalRoutes.supports(finalDestination))) {
            Toast.makeText(this,AppLanguage.t(this, "This destination is not supported on Level 3/4."),
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        level1MapView.setFloorPlanResource(R.drawable.level1_map);
        // The blue dot is the static route START, not a tracked user position.
        level1MapView.setShowHeadingArrow(false);
        buildLevel1Ui();

        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensors != null) {
            rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }

        btnLift.setOnClickListener(v -> selectRoute(false));
        btnStairs.setOnClickListener(v -> chooseStaircase());
        btnContinue.setOnClickListener(v -> confirmFloorTransition());

        // Both route buttons stay clickable. Level 3 routes and most Level 4
        // routes start at the destination floor LIFT, even if stairs were used
        // to transfer between floors; the confirmation dialog explains this.
        // Recent Route restores the exact Lift / Staircase selection.
        String rememberedStairExit = getIntent().getStringExtra("recentStairExit");
        if ("UPPER".equals(rememberedStairExit) || "MIDDLE".equals(rememberedStairExit)) {
            selectedStairExit = rememberedStairExit;
        }
        boolean rememberedViaStairs = getIntent().getBooleanExtra("recentViaStairs", false);
        selectRoute("Staircase".equalsIgnoreCase(finalDestination) ||
                (!"Lift".equalsIgnoreCase(finalDestination) && rememberedViaStairs));
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static void detach(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private static GradientDrawable rounded(int color, int radiusDp, float density) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radiusDp * density);
        return bg;
    }

    /**
     * Same on-screen order, purple cards, camera toggle and zoom widget as Level 3/4.
     * Reuses the existing XML views so the project needs NO new XML or resource IDs.
     */
    private void buildLevel1Ui() {
        detach(txtRoute);
        detach(txtCurrent);
        detach(txtInstruction);
        detach(txtArrow);
        detach(txtArMessage);
        detach(txtTracking);
        detach(btnLift);
        detach(btnStairs);
        detach(btnContinue);
        detach(cameraPreview);
        detach(level1MapView);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Color.rgb(250, 248, 255));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(16), dp(20), dp(16), dp(10));
        column.addView(header);
        TextView step = new TextView(this);
        step.setText(NavigationI18n.level1Step(this, targetFloor));
        step.setTextSize(14f);
        step.setGravity(Gravity.CENTER);
        step.setTextColor(Color.rgb(109, 73, 199));
        step.setTypeface(null, Typeface.BOLD);
        header.addView(step);
        TextView title = new TextView(this);
        title.setText(AppLanguage.t(this, "Level 1 Navigation"));
        title.setTextSize(23f);
        title.setTextColor(Color.rgb(37, 33, 44));
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        header.addView(title);
        txtRoute.setTextSize(17f);
        txtRoute.setTextColor(Color.rgb(37, 33, 44));
        txtRoute.setGravity(Gravity.CENTER);
        header.addView(txtRoute);
        txtCurrent.setTextSize(12f);
        txtCurrent.setTextColor(Color.rgb(48, 121, 166));
        txtCurrent.setGravity(Gravity.CENTER);
        header.addView(txtCurrent);

        LinearLayout connectorRow = new LinearLayout(this);
        connectorRow.setOrientation(LinearLayout.HORIZONTAL);
        connectorRow.setPadding(dp(12), dp(4), dp(12), dp(7));
        connectorRow.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(connectorRow);
        TextView label = new TextView(this);
        label.setText(AppLanguage.t(this, "Route via:"));
        label.setTextSize(12f);
        label.setTextColor(Color.rgb(54, 45, 64));
        connectorRow.addView(label);
        for (Button b : new Button[]{btnLift, btnStairs}) {
            b.setText(AppLanguage.t(this, b == btnLift ? "LIFT" : "STAIRS"));
            b.setAllCaps(false);
            b.setTextSize(13f);
            b.setTypeface(null, Typeface.BOLD);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(dp(5), 0, dp(5), 0);
            b.setEnabled(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(43), 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            connectorRow.addView(b, lp);
        }

        cameraHost = new FrameLayout(this);
        cameraHost.setBackgroundColor(Color.rgb(28, 27, 32));
        column.addView(cameraHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(cameraVisible ? 255 : 46)));
        cameraPreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        cameraPreview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        cameraHost.addView(cameraPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        txtArrow.setText(AppLanguage.t(this, "↑"));
        txtArrow.setTextSize(69f);
        txtArrow.setTypeface(null, Typeface.BOLD);
        txtArrow.setGravity(Gravity.CENTER);
        txtArrow.setTextColor(Color.rgb(180, 94, 255));
        txtArrow.setShadowLayer(dp(3), 0, dp(2), Color.argb(190, 0, 0, 0));
        cameraHost.addView(txtArrow, new FrameLayout.LayoutParams(
                dp(120), dp(130), Gravity.CENTER));
        cameraStatus = new TextView(this);
        cameraStatus.setTextSize(11f);
        cameraStatus.setTextColor(Color.WHITE);
        cameraStatus.setPadding(dp(9), dp(8), dp(9), dp(8));
        cameraStatus.setBackgroundColor(Color.rgb(92, 64, 181));
        FrameLayout.LayoutParams statusLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        statusLp.setMargins(dp(6), dp(5), 0, 0);
        cameraHost.addView(cameraStatus, statusLp);
        btnCameraToggle = new Button(this);
        btnCameraToggle.setAllCaps(false);
        btnCameraToggle.setTextSize(12f);
        btnCameraToggle.setTextColor(Color.WHITE);
        btnCameraToggle.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(92, 64, 181)));
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(
                dp(140), dp(44), Gravity.BOTTOM | Gravity.END);
        toggleLp.setMargins(0, 0, dp(5), dp(2));
        cameraHost.addView(btnCameraToggle, toggleLp);
        btnCameraToggle.setOnClickListener(v -> setCameraVisible(!cameraVisible));

        // The older XML TextView may have android:maxLines=2 or an
        // ellipsize/fixed-line setting, which clipped long directions after
        // "At the". Use a fresh TextView so the guidance card grows to
        // show the ENTIRE Lift / Stairs route instruction.
        txtInstruction = new TextView(this);
        txtInstruction.setId(R.id.txtFloorInstruction);
        txtInstruction.setSingleLine(false);
        txtInstruction.setHorizontallyScrolling(false);
        txtInstruction.setMaxLines(Integer.MAX_VALUE);
        txtInstruction.setMaxHeight(Integer.MAX_VALUE);
        txtInstruction.setEllipsize(null);
        txtInstruction.setTextSize(15f);
        txtInstruction.setLineSpacing(dp(3), 1f);
        txtInstruction.setTextColor(Color.WHITE);
        txtInstruction.setPadding(dp(16), dp(12), dp(16), dp(12));
        txtInstruction.setBackground(rounded(Color.rgb(90, 62, 187), 18,
                getResources().getDisplayMetrics().density));
        txtInstruction.setElevation(dp(3));
        LinearLayout.LayoutParams instructionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        instructionLp.setMargins(dp(12), dp(10), dp(12), dp(6));
        column.addView(txtInstruction, instructionLp);

        zoomMap = new ZoomableNavigationMap(this);
        zoomMap.setMapContent(level1MapView);
        zoomMap.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(365));
        mapLp.topMargin = dp(8);
        column.addView(zoomMap, mapLp);

        txtTracking.setTextSize(12f);
        txtTracking.setGravity(Gravity.CENTER);
        txtTracking.setTextColor(Color.rgb(69, 53, 114));
        txtTracking.setBackgroundColor(Color.rgb(238, 232, 251));
        txtTracking.setPadding(dp(12), dp(12), dp(12), dp(12));
        // User preference: hide the bottom explanatory/status strip entirely.
        // Keep TextViews initialized for camera/sensor callbacks, but do not
        // display their technical notes below the floorplan.
        txtTracking.setVisibility(View.GONE);
        column.addView(txtTracking, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        txtArMessage.setTextSize(12f);
        txtArMessage.setTextColor(Color.rgb(84, 70, 106));
        txtArMessage.setGravity(Gravity.CENTER);
        txtArMessage.setPadding(dp(12), dp(9), dp(12), dp(3));
        // Hide the old camera-reference explanation under the map as well.
        txtArMessage.setVisibility(View.GONE);
        column.addView(txtArMessage);

        btnContinue.setAllCaps(false);
        btnContinue.setTextColor(Color.WHITE);
        btnContinue.setTextSize(13f);
        btnContinue.setBackground(rounded(Color.rgb(112, 74, 207), 30,
                getResources().getDisplayMetrics().density));
        LinearLayout.LayoutParams continueLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        continueLp.setMargins(dp(12), dp(12), dp(12), dp(22));
        column.addView(btnContinue, continueLp);
        setContentView(scroll);
        setCameraVisible(cameraVisible);
    }

    private void setCameraVisible(boolean show) {
        cameraVisible = show;
        if (cameraHost == null) return;
        ViewGroup.LayoutParams size = cameraHost.getLayoutParams();
        if (size != null) {
            size.height = dp(cameraVisible ? 255 : 46);
            cameraHost.setLayoutParams(size);
        }
        cameraPreview.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        txtArrow.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        cameraStatus.setText(AppLanguage.t(this, cameraVisible ? "CAMERA · REFERENCE DIRECTION (MAP)"
                : "CAMERA HIDDEN · MAP ONLY"));
        btnCameraToggle.setText(AppLanguage.t(this, cameraVisible ? "Hide camera" : "Show camera"));
        if (!cameraVisible) {
            if (cameraProvider != null) cameraProvider.unbindAll();
            cameraRequested = false;
        } else if (hasPermission(Manifest.permission.CAMERA)) {
            startCamera();
        } else {
            checkPermissions();
        }
    }

    private void styleRouteButton(Button button, boolean selected) {
        button.setAlpha(1f);
        button.setTextColor(selected ? Color.WHITE : Color.rgb(85, 62, 156));
        button.setBackground(rounded(selected ? Color.rgb(112, 74, 207)
                        : Color.rgb(216, 205, 238), 25,
                getResources().getDisplayMetrics().density));
        button.setEnabled(true);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        state.putBoolean(STATE_CAMERA_VISIBLE, cameraVisible);
        super.onSaveInstanceState(state);
    }

    private void chooseStaircase() {
        // Both blue-arrow locations on the Level 1 screenshot are stair entrances.
        // The upper one is beside the toilets; the middle one is beside LT 1.
        String[] options = {
                "Upper Staircase (near Toilet)",
                "Middle Staircase (beside LT 1)"
        };
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Select Level 1 Staircase"))
                .setItems(AppLanguage.options(this, options), (dialog, which) -> {
                    selectedStairExit = which == 0 ? "UPPER" : "MIDDLE";
                    selectRoute(true);
                })
                .setNegativeButton(AppLanguage.t(this, "Cancel"), null)
                .show();
    }

    private void selectRoute(boolean stairs) {
        viaStairs = stairs;
        usingFirebase = false;
        routeRequestVersion++;

        String end = stairs ? "Staircase" : "Lift";
        txtRoute.setText(NavigationI18n.level1Route(this, start, stairs, selectedStairExit));
        txtCurrent.setText(NavigationI18n.level1StaticPosition(this));
        styleRouteButton(btnLift, !stairs);
        styleRouteButton(btnStairs, stairs);
        // Build complete sentences for each locale; do not translate mixed fragments.
        boolean destinationHasStairRoute = stairs && targetFloor == 4
                && Level4LocalRoutes.ANDROID_LAB.equals(finalDestination);
        txtInstruction.setText(NavigationI18n.level1Guidance(this, start, stairs,
                selectedStairExit, targetFloor, destinationHasStairRoute));
        btnContinue.setText(NavigationI18n.level1Continue(this, targetFloor,
                stairs, destinationHasStairRoute));

        setRoute(buildDemoRoute(start, stairs), false);
        loadRouteFromFirestore(end);
        // Level 1 has no beacons; no BLE scanner is started on this screen.
        // Keep the Home recent-route shortcut in sync when the user switches
        // between Lift and either Staircase on this navigation screen.
        RecentRouteStore.updateLevel1Choice(this, start, finalDestination,
                viaStairs, selectedStairExit);
    }

    private void loadRouteFromFirestore(String end) {
        // The screenshot-specified blue path differs from legacy route points.
        // Use a v4 id so existing Firestore coordinates cannot overwrite it.
        // Firestore remains optional: without points use these corrected DEMO paths.
        String targetKey = viaStairs
                ? ("MIDDLE".equals(selectedStairExit) ? "stairs_middle" : "stairs_upper")
                : "lift";
        String routeId = "level1_" + slug(start) + "_to_" + targetKey;
        if ("Main Entrance".equals(start)) routeId += "_v4";
        final int request = routeRequestVersion;
        FirebaseFirestore.getInstance().collection("routes")
                .document(routeId).collection("routePoints")
                .orderBy("order")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (request != routeRequestVersion || isFinishing()) return;
                    List<RouteMapView.RoutePoint> fetched = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Number x = (Number) doc.get("x");
                        Number y = (Number) doc.get("y");
                        Number order = (Number) doc.get("order");
                        if (x == null || y == null || order == null) continue;
                        if (x.doubleValue() < 0 || x.doubleValue() > 1 ||
                                y.doubleValue() < 0 || y.doubleValue() > 1) continue;
                        String name = doc.getString("name");
                        fetched.add(new RouteMapView.RoutePoint(
                                name == null ? "Waypoint" : name,
                                order.intValue(), x.doubleValue(), y.doubleValue()));
                    }
                    if (fetched.size() >= 2) setRoute(fetched, true);
                })
                .addOnFailureListener(e -> {
                    // Offline demo path remains displayed; Firestore is not mandatory here.
                    updateTracking();
                });
    }

    private static String slug(String s) {
        return s.toLowerCase(Locale.US).trim().replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    private void setRoute(List<RouteMapView.RoutePoint> points, boolean firebase) {
        route.clear();
        route.addAll(points);
        usingFirebase = firebase;
        level1MapView.setRoutePoints(route);
        updateGuidance();
    }

    private List<RouteMapView.RoutePoint> buildDemoRoute(String from, boolean stairs) {
        List<RouteMapView.RoutePoint> p = new ArrayList<>();
        // Normalized floorplan coordinates, 0..1, calibrated visually against
        // the user's TWO blue-arrow screenshots (25 Nov 2026). These remain
        // approximate map line positions, not live indoor coordinates.
        // Both routes MUST start at the exterior Main Entrance arrow (x≈.235)
        // instead of beginning halfway through the entrance hall (x≈.340).
        switch (from) {
            case "LT 1":
                point(p, "LT 1", .31, .42);
                point(p, "LT 1 Door", .44, .42);
                point(p, "North Corridor", .47, .42);
                break;
            case "LT 2":
                point(p, "LT 2", .68, .26);
                point(p, "LT 2 Door", .63, .38);
                point(p, "North Corridor", .47, .38);
                break;
            case "Restaurant Lab":
                point(p, "Restaurant Lab", .86, .43);
                point(p, "Restaurant Exit", .86, .57);
                point(p, "East Corridor", .65, .57);
                point(p, "Central Corridor", .47, .57);
                break;
            case "Lift (Level 1)":
                point(p, "Level 1 Lift", .505, .715);
                point(p, "Lift Lobby", .470, .715);
                break;
            case "Main Entrance":
            default:
                // BLUE entrance line on BOTH screenshots:
                // outside door (blue dot) -> diagonal into Main Entrance
                // -> horizontal route toward the corridor junction.
                point(p, "Main Entrance exterior doors", .235, .640);
                point(p, "Follow blue arrow into entrance", .295, .650);
                point(p, "Main Entrance hall", .340, .680);
                point(p, "Main Corridor junction", .470, .680);
                break;
        }

        if (stairs) {
            // Screenshot 1 has TWO blue staircase arrows.
            // Both share the red vertical corridor, then branch LEFT
            // at the selected staircase door. No path through walls.
            if ("MIDDLE".equals(selectedStairExit)) {
                point(p, "Walk north to middle stair door", .470, .570);
                point(p, "Middle staircase (Level 1)", .405, .570);
            } else {
                point(p, "Pass middle staircase", .470, .570);
                point(p, "Continue north past LT 1", .470, .400);
                point(p, "Reach upper staircase landing", .470, .260);
                point(p, "Upper staircase (near Toilet)", .450, .260);
            }
        } else {
            // Screenshot 2 BLUE entrance + RED Lift turn.
            // Move down along the hallway, THEN turn right into the lift;
            // do not shortcut diagonally across the wall.
            point(p, "Turn south into Lift lobby", .470, .715);
            point(p, "Lift door (Level 1)", .505, .715);
        }
        return p;
    }

    private static void point(List<RouteMapView.RoutePoint> list, String name, double x, double y) {
        list.add(new RouteMapView.RoutePoint(name, list.size() + 1, x, y));
    }

    /** Static map guidance only; blue dot is the route START, never live tracking. */
    private void updateGuidance() {
        if (!route.isEmpty()) {
            RouteMapView.RoutePoint first = route.get(0);
            level1MapView.setCurrentLocation("Fixed route start (not tracked)", first.x, first.y);
        } else {
            level1MapView.setCurrentLocation("No route", -1, -1);
        }
        txtCurrent.setText(NavigationI18n.level1StaticPosition(this));
        if (route.size() >= 2) {
            RouteMapView.RoutePoint a = route.get(0);
            RouteMapView.RoutePoint b = route.get(1);
            double bearing = Math.toDegrees(Math.atan2(
                    (b.x - a.x) * MAP_ASPECT, -(b.y - a.y)));
            float turn = angleDifference((float) bearing + MAP_NORTH_OFFSET, headingDegrees);
            // Orientation only indicates the FIRST map segment, not live turn-by-turn position.
            txtArrow.setRotation(headingReady ? turn : 0f);
            txtArMessage.setText(AppLanguage.t(this, "Camera: reference direction at route start only. " +
                    "Follow the red floorplan line and check corridor signs."));
        } else {
            txtArMessage.setText(AppLanguage.t(this, "Follow the red map route to the selected connector."));
        }
        updateTracking();
    }

    private static float wrap360(float value) {
        float v = value % 360f;
        return v < 0 ? v + 360f : v;
    }

    private static float angleDifference(float target, float current) {
        float v = wrap360(target - current);
        return v > 180f ? v - 360f : v;
    }

    private void updateTracking() {
        String source = usingFirebase ? "Firestore route" : "Built-in floorplan route";
        txtTracking.setText(AppLanguage.t(this, source + " · Level 1 map + camera reference"
                + "\nBlue dot = STATIC starting point · No BLE or step tracking."
                + " Confirm the next floor manually."));
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerSensors();
        checkPermissions();
        // Explicitly no BLE scan on Level 1.
    }

    private void registerSensors() {
        if (sensors == null) return;
        sensors.unregisterListener(this);
        if (rotationSensor != null) sensors.registerListener(this, rotationSensor,
                SensorManager.SENSOR_DELAY_UI);
    }

    private boolean hasPermission(String p) {
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkPermissions() {
        if (!cameraVisible) return;
        List<String> missing = new ArrayList<>();
        if (!hasPermission(Manifest.permission.CAMERA)) missing.add(Manifest.permission.CAMERA);
        if (!missing.isEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toArray(new String[0]), REQUEST_PERMISSIONS);
        } else startCamera();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            registerSensors();
            if (cameraVisible && hasPermission(Manifest.permission.CAMERA)) startCamera();
            // Only Camera permission is needed on Level 1.
        }
    }

    private void startCamera() {
        if (!cameraVisible || cameraRequested || !hasPermission(Manifest.permission.CAMERA)) return;
        cameraRequested = true;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                if (!cameraVisible || isFinishing() || isDestroyed()) {
                    cameraRequested = false;
                    return;
                }
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
            } catch (Exception e) {
                cameraRequested = false;
                txtArMessage.setText(AppLanguage.t(this, "Camera unavailable: " + e.getMessage()));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] matrix = new float[9], orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            SensorManager.getOrientation(matrix, orientation);
            float latest = wrap360((float) Math.toDegrees(orientation[0]));
            headingDegrees = headingReady ?
                    wrap360(headingDegrees + .18f * angleDifference(latest, headingDegrees)) : latest;
            headingReady = true;
            updateGuidance();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    /** Stairwell/lift transition is manual: Level 1 has no BLE; destination floor must be confirmed. */
    private void confirmFloorTransition() {
        if (targetFloor == 1) {
            new AlertDialog.Builder(this)
                    .setTitle(NavigationI18n.level1ConfirmTitle(this, 1, viaStairs))
                    .setMessage(NavigationI18n.level1ConfirmSameFloor(this, viaStairs))
                    .setPositiveButton(AppLanguage.t(this, "Yes"), (d, w) -> finish())
                    .setNegativeButton(AppLanguage.t(this, "Not yet"), null).show();
            return;
        }
        boolean hasDestinationStairRoute = targetFloor == 4 && viaStairs
                && Level4LocalRoutes.ANDROID_LAB.equals(finalDestination);
        boolean needLiftAtDestination = viaStairs && !hasDestinationStairRoute;
        String requiredEntry = needLiftAtDestination ? "Lift" : (viaStairs ? "Staircase" : "Lift");
        new AlertDialog.Builder(this)
                .setTitle(NavigationI18n.level1ConfirmTitle(this, targetFloor,
                        !"Lift".equals(requiredEntry)))
                .setMessage(NavigationI18n.level1ConfirmBody(this,
                        targetFloor, viaStairs, needLiftAtDestination))
                .setNegativeButton(AppLanguage.t(this, "Not yet"), null)
                .setPositiveButton(NavigationI18n.level1Continue(this, targetFloor, viaStairs, !"Lift".equals(requiredEntry)),
                        (dialog, which) -> openDestinationFloor())
                .show();
    }

    private void openDestinationFloor() {
        Intent next;
        if (targetFloor == 3) {
            // Existing Level 3 forward navigator: local/Firestore route,
            // L3B1-L3B4 BLE, camera direction arrow and destination QR.
            next = new Intent(this, Level3NavigationActivity.class);
            next.putExtra("start", Level3LocalRoutes.LIFT);
            next.putExtra("destination", finalDestination);
        } else if (targetFloor == 4) {
            // Existing Level 4 forward navigator with BLE, camera and QR.
            next = new Intent(this, Level4NavigationActivity.class);
            boolean destinationStairs = viaStairs
                    && Level4LocalRoutes.ANDROID_LAB.equals(finalDestination);
            next.putExtra("viaStairs", destinationStairs);
            next.putExtra("stairExit", destinationStairs ? selectedStairExit : "");
            next.putExtra("autoBleScanOnEntry", true);
            next.putExtra("start", destinationStairs ? "Staircase" : "Lift");
            next.putExtra("destination", finalDestination);
        } else {
            Toast.makeText(this,AppLanguage.t(this, "Unsupported transfer floor"), Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(next);
        finish();
    }

    @Override protected void onPause() {
        if (sensors != null) sensors.unregisterListener(this);
        if (cameraProvider != null) cameraProvider.unbindAll();
        cameraRequested = false;
        super.onPause();
    }
}
