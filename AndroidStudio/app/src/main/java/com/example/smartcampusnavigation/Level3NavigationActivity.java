package com.example.smartcampusnavigation;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.List;

/**
 * Level 3 Lift <-> room navigation. Uses the same verified local/Firestore
 * geometry in both directions. Level 3 has 4 floor-specific BLE checkpoints; QR confirms arrival.
 * CameraX is an optional visual aid, NOT an AR position fix.
 * UI is built from existing views to avoid requiring a replacement XML file.
 */
public class Level3NavigationActivity extends LanguageActivity
        implements FloorBeaconScanner.Listener, SensorEventListener {

    private static final int CAMERA_PERMISSION_REQUEST = 3303;
    private static final int BLE_PERMISSION_REQUEST = 3304;
    private static final String STATE_CAMERA_VISIBLE = "l3_camera_visible";
    // This aligns with the Level 4 camera overlay. Verify the floorplan's
    // actual map-to-north bearing on site before treating the arrow as calibrated.
    private static final float MAP_NORTH_OFFSET_DEGREES = 0f;
    private static final double MAP_ASPECT = 1122.0 / 1402.0;

    private RouteMapView routeMap;
    private ZoomableRouteContainer zoomContainer;
    private TextView destinationText, noteText;
    private FrameLayout cameraHost;
    private PreviewView cameraPreview;
    private TextView cameraStatus;
    private TextView cameraArrow;
    private SensorManager directionSensorManager;
    private Sensor rotationVectorSensor;
    private float headingDegrees;
    private boolean headingReady;
    private TextView routeInstruction;
    private ZoomableNavigationMap unifiedZoomMap;
    private String selectedRoom;
    private Button cameraToggle;
    private boolean cameraVisible = true;
    private boolean cameraActive;
    private boolean cameraPending;
    private boolean cameraBound;
    private ProcessCameraProvider cameraProvider;
    private boolean reverseRoute;
    private Button qrButton;
    private boolean qrScanInProgress;
    private boolean qrVerified;
    private FloorBeaconScanner level3BleScanner;
    private final BeaconVisitGate level3BleGate = new BeaconVisitGate();
    private List<String> bleRouteCheckpoints = new ArrayList<>();
    private List<RouteMapView.RoutePoint> activeRoute = new ArrayList<>();
    private String lastConfirmedL3Beacon = "";
    private int nextCheckpointIndex;
    private String routeSourceText = "LOCAL ROUTE";
    private String bleScanStatus = "Waiting for Level 3 BLE scanner";


    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_level3_navigation);

        routeMap = findViewById(R.id.level3RouteMap);
        zoomContainer = findViewById(R.id.level3ZoomContainer);
        destinationText = findViewById(R.id.level3DestinationLabel);
        noteText = findViewById(R.id.level3StatusLabel);
        if (savedInstanceState != null) {
            cameraVisible = savedInstanceState.getBoolean(STATE_CAMERA_VISIBLE, true);
        }

        String start = Level3LocalRoutes.canonicalName(getIntent().getStringExtra("start"));
        String destination = Level3LocalRoutes.canonicalName(getIntent().getStringExtra("destination"));
        reverseRoute = Level3LocalRoutes.LIFT.equals(destination)
                && Level3LocalRoutes.supports(start);
        String room = reverseRoute ? start : destination;
        selectedRoom = room;
        bleRouteCheckpoints = Level3LocalRoutes.checkpointsFor(room, reverseRoute);
        if (!Level3LocalRoutes.supports(room)
                || (!reverseRoute && start != null && !Level3LocalRoutes.LIFT.equals(start))) {
            Toast.makeText(this,AppLanguage.t(this, "Unsupported Level 3 route"), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Move only the existing map widget into the consistent header/camera/map
        // arrangement. Existing level3_map drawable and route renderer are kept.
        if (zoomContainer == null || routeMap == null) {
            Toast.makeText(this,AppLanguage.t(this, "Level 3 map view missing"), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        detach(zoomContainer);
        detach(destinationText);
        detach(noteText);
        buildNavigationUi();

        destinationText.setText(AppLanguage.t(this, reverseRoute
                ? room + "  →  " + Level3LocalRoutes.LIFT
                : Level3LocalRoutes.LIFT + "  →  " + room));
        int imageId = getResources().getIdentifier(
                "level3_map", "drawable", getPackageName());
        if (imageId == 0) {
            noteText.setText(AppLanguage.t(this, "Map missing: add res/drawable/level3_map.png"));
            Toast.makeText(this,AppLanguage.t(this, "Level 3 floor image not found"), Toast.LENGTH_LONG).show();
            return;
        }
        routeMap.setFloorPlanResource(imageId);
        routeMap.setVisibleRouteStartFraction(0);
        routeMap.setShowHeadingArrow(false);
        level3BleScanner = new FloorBeaconScanner(this);
        directionSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (directionSensorManager != null) {
            rotationVectorSensor = directionSensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        updateCameraDirection();

        List<RouteMapView.RoutePoint> forwardPoints = Level3LocalRoutes.fromLift(room);
        applyRoute(forwardPoints, "LOCAL ROUTE • Verify corridor and doorway positions on site.");
        loadPublishedRoute(room, forwardPoints);
    }

    private static void detach(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(AppLanguage.t(this, label));
        button.setAllCaps(false);
        button.setTextSize(12f);
        button.setTextColor(Color.rgb(67, 50, 125));
        return button;
    }

    /** Level 3 uses the same presentation order as BOTH Level 4 directions. */
    private void buildNavigationUi() {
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
        header.setPadding(dp(16), dp(20), dp(16), dp(12));
        column.addView(header);
        TextView step = new TextView(this);
        step.setText(AppLanguage.t(this, "STEP 2 OF 2 · LEVEL 3"));
        step.setTextColor(Color.rgb(109, 73, 199));
        step.setGravity(Gravity.CENTER);
        step.setTextSize(14f);
        step.setTypeface(null, Typeface.BOLD);
        header.addView(step);
        TextView pageTitle = new TextView(this);
        pageTitle.setText(AppLanguage.t(this, "Level 3 Navigation"));
        pageTitle.setTextColor(Color.rgb(37, 33, 44));
        pageTitle.setGravity(Gravity.CENTER);
        pageTitle.setTextSize(23f);
        pageTitle.setTypeface(null, Typeface.BOLD);
        header.addView(pageTitle);
        destinationText.setGravity(Gravity.CENTER);
        destinationText.setTextColor(Color.rgb(37, 33, 44));
        destinationText.setTextSize(17f);
        header.addView(destinationText);

        // Collapsing the host itself avoids the large black camera placeholder.
        cameraHost = new FrameLayout(this);
        cameraHost.setBackgroundColor(Color.rgb(28, 27, 32));
        column.addView(cameraHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(cameraVisible ? 255 : 46)));
        cameraPreview = new PreviewView(this);
        cameraPreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        cameraPreview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        cameraHost.addView(cameraPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cameraPreview.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);

        // CameraX PreviewView renders the live image; this second view is the
        // actual directional overlay absent from the previous Level 3 version.
        // It uses the next route segment and the phone rotation sensor.
        cameraArrow = new TextView(this);
        cameraArrow.setText(AppLanguage.t(this, "↑"));
        cameraArrow.setTextSize(69f);
        cameraArrow.setTypeface(null, Typeface.BOLD);
        cameraArrow.setTextColor(Color.rgb(180, 94, 255));
        cameraArrow.setGravity(Gravity.CENTER);
        cameraArrow.setShadowLayer(dp(3), 0f, dp(2), Color.argb(190, 0, 0, 0));
        FrameLayout.LayoutParams arrowLp = new FrameLayout.LayoutParams(
                dp(120), dp(130), Gravity.CENTER);
        cameraHost.addView(cameraArrow, arrowLp);
        cameraArrow.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);

        cameraStatus = new TextView(this);
        cameraStatus.setText(AppLanguage.t(this, cameraVisible
                ? "CAMERA · APPROX. DIRECTION (BLE + MAP)"
                : "CAMERA HIDDEN · MAP-ONLY"));
        cameraStatus.setTextColor(Color.WHITE);
        cameraStatus.setTextSize(11f);
        cameraStatus.setPadding(dp(9), dp(8), dp(9), dp(8));
        cameraStatus.setBackgroundColor(Color.rgb(92, 64, 181));
        FrameLayout.LayoutParams stateLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        stateLp.setMargins(dp(6), dp(5), 0, 0);
        cameraHost.addView(cameraStatus, stateLp);

        cameraToggle = makeButton(cameraVisible ? "Hide camera" : "Show camera");
        cameraToggle.setTextColor(Color.WHITE);
        cameraToggle.setBackgroundTintList(
                ColorStateList.valueOf(Color.rgb(92, 64, 181)));
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(
                dp(140), dp(44), Gravity.BOTTOM | Gravity.END);
        toggleLp.setMargins(0, 0, dp(5), dp(2));
        cameraHost.addView(cameraToggle, toggleLp);
        cameraToggle.setOnClickListener(v -> setCameraVisible(!cameraVisible));

        routeInstruction = new TextView(this);
        routeInstruction.setTextSize(15f);
        routeInstruction.setLineSpacing(dp(3), 1f);
        routeInstruction.setTextColor(Color.WHITE);
        routeInstruction.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable instructionBg = new GradientDrawable();
        instructionBg.setColor(Color.rgb(90, 62, 187));
        instructionBg.setCornerRadius(dp(18));
        routeInstruction.setBackground(instructionBg);
        routeInstruction.setElevation(dp(3));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(dp(12), dp(10), dp(12), dp(6));
        column.addView(routeInstruction, cardLp);
        updateLevel3Instruction();

        // The identical zoom controls now live in the map wrapper (as for L4).
        // We detach the existing XML RouteMapView; its coordinates stay intact.
        detach(routeMap);
        unifiedZoomMap = new ZoomableNavigationMap(this);
        unifiedZoomMap.setMapContent(routeMap);
        unifiedZoomMap.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(365));
        mapLp.topMargin = dp(8);
        column.addView(unifiedZoomMap, mapLp);

        noteText.setGravity(Gravity.CENTER);
        noteText.setTextSize(12f);
        noteText.setTextColor(Color.rgb(69, 53, 114));
        noteText.setBackgroundColor(Color.rgb(238, 232, 251));
        noteText.setPadding(dp(12), dp(14), dp(12), dp(14));
        column.addView(noteText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        qrButton = makeButton("SCAN DESTINATION QR TO CONFIRM");
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        backLp.setMargins(dp(12), dp(14), dp(12), dp(22));
        qrButton.setTextColor(Color.WHITE);
        GradientDrawable buttonBg = new GradientDrawable();
        buttonBg.setColor(Color.rgb(112, 74, 207));
        buttonBg.setCornerRadius(dp(30));
        qrButton.setBackground(buttonBg);
        column.addView(qrButton, backLp);
        qrButton.setOnClickListener(v -> {
            if (qrVerified) finish();
            else scanDestinationQr();
        });
        setContentView(scroll);
    }

    private void updateLevel3Instruction() {
        if (routeInstruction == null || selectedRoom == null || qrVerified) return;
        // Translate the whole sentences, not English fragments. The previous
        // word-replacement produced "开始 from 3 楼 电梯" and mixed-language text.
        String title = Level3GuideText.title(this, selectedRoom, reverseRoute, lastConfirmedL3Beacon);
        String details = Level3GuideText.guidance(this, selectedRoom, reverseRoute, lastConfirmedL3Beacon);
        routeInstruction.setText("📍 " + title + "\n" + details);
        updateCameraDirection();
    }

    /** Each floor beacon anchors a map checkpoint, NOT continuous user coordinates. */
    private void showL3BleStatus() {
        if (noteText == null || qrVerified) return;
        String point = lastConfirmedL3Beacon.isEmpty() ? "none"
                : lastConfirmedL3Beacon + " (approximate)";
        noteText.setText(AppLanguage.t(this, routeSourceText + " · Stampin Level 3 BLE\n" + bleScanStatus
                + "\nLast confirmed: " + point
                + " · Blue marker stays at the last confirmed zone."
                + "\nDestination QR is required to finish."));
    }

    @Override public void status(String message) {
        bleScanStatus = message == null ? "BLE scanning" : message;
        showL3BleStatus();
    }

    @Override public void checkpoint(String mac, int rssi, long receivedAtMs) {
        if (qrVerified || qrScanInProgress || isFinishing() || isDestroyed()) return;
        // History is interested in every nearby Level 3 zone, not just the next
        // checkpoint on the selected route. Consent + stable RSSI are still required.
        BeaconTrackingService.observeNavigationSignal(this, mac, rssi, receivedAtMs);
        String id = Level3LocalRoutes.beaconIdFromMac(mac);
        int index = bleRouteCheckpoints.indexOf(id);
        // A beacon on another Level 3 route cannot advance this route.
        if (index < nextCheckpointIndex || index < 0) return;
        // Require 3 strong samples; -72 dBm is an initial setting for field testing.
        if (!level3BleGate.accept(id, rssi, receivedAtMs)) return;
        nextCheckpointIndex = index + 1;
        lastConfirmedL3Beacon = id;
        // Navigation and History used to run independent scanners. Forward the
        // real, confirmed L3 checkpoint to History after explicit tracking opt-in.
        BeaconTrackingService.recordConfirmedNavigationBeacon(this, mac, rssi);
        bleScanStatus = "BLE " + id + " proximity confirmed · " + rssi + " dBm";
        updateLevel3Instruction();
        updateL3BlueMarker();
        showL3BleStatus();
    }

    private double fractionAtL3Anchor(double x, double y) {
        if (activeRoute.size() < 2) return 0.0;
        double aspect = routeMap == null || routeMap.getHeight() <= 0 ? 0.80
                : (double) routeMap.getWidth() / routeMap.getHeight();
        double bestDistance = Double.MAX_VALUE;
        double bestLength = 0.0, travelled = 0.0;
        for (int i = 1; i < activeRoute.size(); ++i) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1), b = activeRoute.get(i);
            double dx = (b.x - a.x) * aspect, dy = b.y - a.y;
            double length2 = dx * dx + dy * dy;
            double along = length2 == 0 ? 0.0 : Math.max(0.0, Math.min(1.0,
                    (((x - a.x) * aspect) * dx + (y - a.y) * dy) / length2));
            double px = (a.x + along * (b.x - a.x) - x) * aspect;
            double py = a.y + along * (b.y - a.y) - y;
            double error = px * px + py * py;
            double length = Math.sqrt(length2);
            if (error < bestDistance) {
                bestDistance = error;
                bestLength = travelled + along * length;
            }
            travelled += length;
        }
        return travelled < 0.000001 ? 0.0 : Math.max(0.0, Math.min(1.0, bestLength / travelled));
    }

    private void updateL3BlueMarker() {
        if (activeRoute.isEmpty()) return;
        if (lastConfirmedL3Beacon.isEmpty()) {
            RouteMapView.RoutePoint start = activeRoute.get(0);
            routeMap.setCurrentLocation("Selected starting point (not BLE confirmed)", start.x, start.y);
            routeMap.setVisibleRouteStartFraction(0);
            updateCameraDirection();
            return;
        }
        double[] position = Level3LocalRoutes.anchorFor(lastConfirmedL3Beacon);
        if (position == null) return;
        // The B4 beacon is wall-mounted: the point is an approximate zone.
        routeMap.setCurrentLocation(lastConfirmedL3Beacon + " BLE zone", position[0], position[1]);
        routeMap.setVisibleRouteStartFraction(fractionAtL3Anchor(position[0], position[1]));
        routeMap.postInvalidateOnAnimation();
        updateCameraDirection();
    }

    /**
     * Draw a heading-relative arrow to the next map segment. BLE only
     * identifies an approximate checkpoint, NOT precise device location.
     * A rotation sensor can orient the arrow relative to the phone, but
     * map-to-geographic-north still needs physical calibration.
     */
    private void updateCameraDirection() {
        if (cameraArrow == null || cameraStatus == null) return;
        cameraArrow.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        if (qrVerified) {
            cameraArrow.setText(AppLanguage.t(this, "✓"));
            cameraArrow.setRotation(0f);
            return;
        }
        cameraArrow.setText(AppLanguage.t(this, "↑"));
        if (activeRoute == null || activeRoute.size() < 2) {
            cameraArrow.setRotation(0f);
            return;
        }
        double progressFraction = 0.0;
        if (!lastConfirmedL3Beacon.isEmpty()) {
            double[] anchor = Level3LocalRoutes.anchorFor(lastConfirmedL3Beacon);
            if (anchor != null) progressFraction = fractionAtL3Anchor(anchor[0], anchor[1]);
        }
        double total = 0.0;
        for (int i = 1; i < activeRoute.size(); i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1);
            RouteMapView.RoutePoint b = activeRoute.get(i);
            total += Math.hypot((b.x - a.x) * MAP_ASPECT, b.y - a.y);
        }
        // Advance very slightly beyond an exactly confirmed corner so the
        // arrow points to the NEXT segment, not the segment just completed.
        double target = total * Math.min(1.0, progressFraction + 0.001);
        double travelled = 0.0;
        int segment = activeRoute.size() - 2;
        for (int i = 0; i < activeRoute.size() - 1; i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i);
            RouteMapView.RoutePoint b = activeRoute.get(i + 1);
            double d = Math.hypot((b.x - a.x) * MAP_ASPECT, b.y - a.y);
            if (d > 1e-9 && travelled + d > target) {
                segment = i;
                break;
            }
            travelled += d;
        }
        RouteMapView.RoutePoint from = activeRoute.get(segment);
        RouteMapView.RoutePoint to = activeRoute.get(segment + 1);
        float mapBearing = wrap360((float) Math.toDegrees(Math.atan2(
                (to.x - from.x) * MAP_ASPECT, -(to.y - from.y))));
        float targetHeading = wrap360(mapBearing + MAP_NORTH_OFFSET_DEGREES);
        cameraArrow.setRotation(headingReady
                ? angleDifference(targetHeading, headingDegrees) : 0f);
    }

    private static float wrap360(float value) {
        float result = value % 360f;
        return result < 0f ? result + 360f : result;
    }

    private static float angleDifference(float target, float current) {
        float d = wrap360(target - current);
        return d > 180f ? d - 360f : d;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!cameraActive || event == null || event.values == null
                || event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        float[] matrix = new float[9];
        float[] orientation = new float[3];
        SensorManager.getRotationMatrixFromVector(matrix, event.values);
        SensorManager.getOrientation(matrix, orientation);
        float newHeading = wrap360((float) Math.toDegrees(orientation[0]));
        headingDegrees = headingReady
                ? wrap360(headingDegrees + 0.18f * angleDifference(newHeading, headingDegrees))
                : newHeading;
        headingReady = true;
        updateCameraDirection();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void startLevel3Ble() {
        if (level3BleScanner == null || qrVerified) return;
        String[] missing = BlePrerequisites.permissionsToRequest(this);
        if (missing.length > 0) {
            bleScanStatus = "Allow Nearby Devices and precise Location to use Level 3 BLE";
            showL3BleStatus();
            ActivityCompat.requestPermissions(this, missing, BLE_PERMISSION_REQUEST);
            return;
        }
        if (!BlePrerequisites.bluetoothOn(this) || !BlePrerequisites.locationOn(this)) {
            bleScanStatus = BlePrerequisites.status(this);
            showL3BleStatus();
            return;
        }
        level3BleScanner.start("Stampin", 3, this);
    }

    private static List<RouteMapView.RoutePoint> reversed(
            List<RouteMapView.RoutePoint> forward) {
        List<RouteMapView.RoutePoint> result = new ArrayList<>();
        for (int i = forward.size() - 1; i >= 0; i--) {
            RouteMapView.RoutePoint point = forward.get(i);
            result.add(new RouteMapView.RoutePoint(
                    point.name, result.size() + 1, point.x, point.y));
        }
        return result;
    }

    private void applyRoute(List<RouteMapView.RoutePoint> fromLift, String status) {
        if (fromLift == null || fromLift.isEmpty()) return;
        activeRoute = reverseRoute ? reversed(fromLift) : new ArrayList<>(fromLift);
        routeMap.setRoutePoints(activeRoute);
        updateCameraDirection();
        routeSourceText = status;
        if (qrVerified) {
            noteText.setText(AppLanguage.t(this, "QR VERIFIED · Stampin Level 3 destination confirmed."));
        } else {
            updateL3BlueMarker(); // Preserve confirmed BLE progress after Firestore reload.
            showL3BleStatus();
        }
    }

    /** Read published forward points, validate, and reverse in memory if needed. */
    private void loadPublishedRoute(String room,
                                    List<RouteMapView.RoutePoint> localPoints) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        String id = FirestoreSync.routeId(3, room);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("routes").document(id).get(Source.SERVER)
                .addOnSuccessListener(this, parent -> {
                    if (!parent.exists() || !Boolean.TRUE.equals(parent.getBoolean("published")))
                        return;
                    Number floor = (Number) parent.get("floor");
                    Number expected = (Number) parent.get("waypointCount");
                    if (!"Stampin".equals(parent.getString("campus"))
                            || floor == null || floor.intValue() != 3
                            || !(room.equals(parent.getString("destination"))
                            || (Level3LocalRoutes.HALL.equals(room) && Level3LocalRoutes.LEGACY_HALL.equals(parent.getString("destination"))))
                            || expected == null || expected.intValue() < 3
                            || expected.intValue() > 50) return;
                    db.collection("routes").document(id).collection("routePoints")
                            .orderBy("order").get(Source.SERVER)
                            .addOnSuccessListener(this, snapshot -> {
                                List<RouteMapView.RoutePoint> cloud =
                                        readValidatedWaypoints(snapshot, expected.intValue());
                                if (cloud == null || cloud.isEmpty()) return;
                                RouteMapView.RoutePoint first = cloud.get(0);
                                RouteMapView.RoutePoint localFirst = localPoints.get(0);
                                if (Math.abs(first.x - localFirst.x) > 0.000001
                                        || Math.abs(first.y - localFirst.y) > 0.000001) return;
                                applyRoute(cloud, "FIRESTORE ROUTE LOADED •");
                            });
                });
    }

    private static List<RouteMapView.RoutePoint> readValidatedWaypoints(
            QuerySnapshot snapshot, int count) {
        if (snapshot.size() != count) return null;
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        int order = 1;
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            Number numOrder = (Number) doc.get("order");
            Number x = (Number) doc.get("x");
            Number y = (Number) doc.get("y");
            String name = doc.getString("name");
            if (numOrder == null || numOrder.intValue() != order
                    || x == null || y == null || name == null || name.isEmpty()) return null;
            double xx = x.doubleValue(), yy = y.doubleValue();
            if (!Double.isFinite(xx) || !Double.isFinite(yy)
                    || xx < 0 || xx > 1 || yy < 0 || yy > 1) return null;
            points.add(new RouteMapView.RoutePoint(name, order++, xx, yy));
        }
        return points;
    }

    /** Confirm the actual requested Level 3 destination, not a generic QR. */
    private void scanDestinationQr() {
        if (qrScanInProgress || qrVerified || selectedRoom == null) return;
        final String expectedPlace = reverseRoute ? Level3LocalRoutes.LIFT : selectedRoom;
        final String roomId = Level3LocalRoutes.qrRoomId(expectedPlace);
        if (roomId.isEmpty()) {
            Toast.makeText(this,AppLanguage.t(this, "No QR ID configured for this destination"), Toast.LENGTH_LONG).show();
            return;
        }
        qrScanInProgress = true;
        qrButton.setEnabled(false);
        qrButton.setText(AppLanguage.t(this, "OPENING QR SCANNER..."));
        // Google Code Scanner owns the camera while its Activity is displayed.
        stopCamera();
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try { future.get().unbindAll(); } catch (Exception ignored) { }
            if (isFinishing() || isDestroyed()) return;
            try {
                ClassroomQrVerifier.scan(this, "STAMPIN", "L3", roomId,
                        new ClassroomQrVerifier.Callback() {
                            @Override public void onVerified() { qrResult(true, null); }
                            @Override public void onWrongRoom(String scannedId) {
                                qrResult(false, "Wrong QR / floor. Scan the Level 3 "
                                        + expectedPlace + " QR at the destination.");
                            }
                            @Override public void onInvalidCode() {
                                qrResult(false, "This is not a Smart Campus QR code.");
                            }
                            @Override public void onCancelled() { qrResult(false, null); }
                            @Override public void onError(String message) {
                                qrResult(false, "Scanner unavailable: " + message);
                            }
                        });
            } catch (RuntimeException error) {
                qrResult(false, "Unable to open QR scanner. Check Google Play services.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void qrResult(boolean verified, String error) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            qrScanInProgress = false;
            qrButton.setEnabled(true);
            if (verified) {
                qrVerified = true;
                if (level3BleScanner != null) level3BleScanner.stop();
                String location = reverseRoute ? Level3LocalRoutes.LIFT : selectedRoom;
                qrButton.setText(AppLanguage.t(this, "QR VERIFIED · FINISH NAVIGATION"));
                updateCameraDirection();
                routeInstruction.setText(AppLanguage.t(this, "✓ " + location + " QR verified\n"
                        + "Correct Stampin Level 3 destination. Arrival confirmed."));
                noteText.setText(AppLanguage.t(this, "QR VERIFIED · " + location + " · Level 3\n"
                        + "QR confirms the destination; BLE only estimates nearby checkpoints."));
            } else {
                qrButton.setText(AppLanguage.t(this, "SCAN DESTINATION QR TO CONFIRM"));
                if (error != null) {
                    Toast.makeText(this,AppLanguage.t(this, error), Toast.LENGTH_LONG).show();
                    noteText.setText(AppLanguage.t(this, error));
                }
            }
            if (cameraActive && cameraVisible) startCameraIfAllowed();
        });
    }

    private void setCameraVisible(boolean visible) {
        if (cameraVisible == visible) return;
        cameraVisible = visible;
        cameraToggle.setText(AppLanguage.t(this, cameraVisible ? "Hide camera" : "Show camera"));
        cameraPreview.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        if (cameraArrow != null) cameraArrow.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        cameraStatus.setText(AppLanguage.t(this, cameraVisible
                ? "CAMERA · APPROX. DIRECTION (BLE + MAP)"
                : "CAMERA HIDDEN · MAP-ONLY"));
        ViewGroup.LayoutParams params = cameraHost.getLayoutParams();
        params.height = dp(cameraVisible ? 255 : 46);
        cameraHost.setLayoutParams(params);
        if (cameraVisible) startCameraIfAllowed();
        else stopCamera();
    }

    private void startCameraIfAllowed() {
        if (!cameraVisible || !cameraActive || cameraPreview == null || qrScanInProgress) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            cameraStatus.setText(AppLanguage.t(this, "CAMERA · PERMISSION REQUIRED"));
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return;
        }
        if (cameraBound || cameraPending) return;
        cameraPending = true;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            cameraPending = false;
            if (!cameraActive || !cameraVisible || qrScanInProgress
                    || isFinishing() || isDestroyed()) return;
            try {
                cameraProvider = future.get();
                cameraProvider.unbindAll();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                cameraBound = true;
                cameraStatus.setText(AppLanguage.t(this, "CAMERA · APPROX. DIRECTION (BLE + MAP)"));
            } catch (Exception error) {
                cameraBound = false;
                cameraStatus.setText(AppLanguage.t(this, "Camera unavailable · Map still works"));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void stopCamera() {
        if (cameraProvider != null) cameraProvider.unbindAll();
        cameraBound = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        cameraActive = true;
        if (directionSensorManager != null && rotationVectorSensor != null) {
            directionSensorManager.registerListener(this, rotationVectorSensor,
                    SensorManager.SENSOR_DELAY_UI);
        }
        if (cameraVisible) startCameraIfAllowed();
        startLevel3Ble();
    }

    @Override
    protected void onPause() {
        cameraActive = false;
        if (directionSensorManager != null) directionSensorManager.unregisterListener(this);
        if (level3BleScanner != null) level3BleScanner.stop();
        stopCamera();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean(STATE_CAMERA_VISIBLE, cameraVisible);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == BLE_PERMISSION_REQUEST) {
            if (BlePrerequisites.permitted(this)) startLevel3Ble();
            else {
                bleScanStatus = "BLE permission denied; red map and QR remain available";
                showL3BleStatus();
            }
            return;
        }
        if (requestCode == CAMERA_PERMISSION_REQUEST && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCameraIfAllowed();
        } else if (requestCode == CAMERA_PERMISSION_REQUEST && cameraStatus != null) {
            cameraStatus.setText(AppLanguage.t(this, "Camera permission denied · Map remains available"));
        }
    }
}
