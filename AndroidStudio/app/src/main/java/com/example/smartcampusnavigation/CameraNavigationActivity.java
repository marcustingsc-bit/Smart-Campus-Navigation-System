package com.example.smartcampusnavigation;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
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
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Camera guidance driven by Firestore routePoints, walking steps and BLE checkpoints.
 * The arrow direction is relative to the phone's compass heading.
 * It is NOT precise AR tracking; between beacons position is an estimate.
 */
public class CameraNavigationActivity extends LanguageActivity
        implements SensorEventListener {

    private static final int PERMISSION_REQUEST = 4101;
    private static final String LAB_MAC = "02:00:00:00:04:02";
    private static final String LIFT_MAC = "02:00:00:00:04:01";

    // Adjust ONLY after measuring where the TOP of level4_map points with a compass.
    // Example: if the top of the floorplan points East, use 90f.
    private static final float MAP_UP_AZIMUTH_DEGREES = 0f;
    private static final double ESTIMATED_ROUTE_METRES = 65.0;
    private static final double ESTIMATED_STEP_METRES = 0.65;
    private static final double MAP_ASPECT_RATIO = 1122.0 / 1402.0;
    private static final long SIGNAL_FRESH_MS = 6000L;
    private static final double NEAR_RSSI = -72.0;
    private static final int REQUIRED_NEAR_SAMPLES = 3;

    private PreviewView previewView;
    private TextView txtCameraRoute, txtArrow, txtInstruction, txtCameraStatus;
    private String start, destination;
    private FirebaseFirestore firestore;
    private final List<RouteMapView.RoutePoint> points = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BluetoothLeScanner bleScanner;
    private boolean bleScanning = false;
    private SensorManager sensorManager;
    private Sensor rotationSensor, stepSensor;
    private boolean active = false;
    private boolean cameraStarted = false;
    private boolean headingReady = false;
    private boolean arrived = false;
    private float headingDegrees = 0f;
    private double progress = 0.0;
    private String locationSource = "Waiting for Firestore route";
    private String scanStatus = "BLE not started";

    private Double labRssi, liftRssi;
    private long labSeen, liftSeen;
    private String nearCandidate = "";
    private int nearCount = 0;
    private String confirmedAnchor = "";

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!active) return;
            updateGuidance();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera_navigation);

        previewView = findViewById(R.id.previewView);
        txtCameraRoute = findViewById(R.id.txtCameraRoute);
        txtArrow = findViewById(R.id.txtArrow);
        txtInstruction = findViewById(R.id.txtInstruction);
        txtCameraStatus = findViewById(R.id.txtCameraStatus);

        start = getIntent().getStringExtra("start");
        destination = getIntent().getStringExtra("destination");
        if (start == null || start.trim().isEmpty()) start = "Android Lab";
        if (destination == null || destination.trim().isEmpty()) destination = "Lift";
        txtCameraRoute.setText(AppLanguage.t(this, start + " → " + destination));
        txtArrow.setVisibility(View.INVISIBLE);

        firestore = FirebaseFirestore.getInstance();
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        }

        loadRouteFromFirebase();
    }

    /** The same Firestore format as IndoorNavigationActivity: routes/id/routePoints. */
    private void loadRouteFromFirebase() {
        boolean reverse = "Lift".equals(start) && !"Lift".equals(destination);
        String room = reverse ? destination : start;
        if (!"Lift".equals(start) && !"Lift".equals(destination)) {
            showRouteError("Current Camera Navigation supports routes to/from Lift.");
            return;
        }
        // Keep Camera Mode aligned with the three corrected Level 4
        // doorways. All three use the SAME local geometry as map navigation
        // and are reversed only when returning from a classroom to Lift.
        if (Level4LocalRoutes.hasUpdatedDoorway(room)) {
            List<RouteMapView.RoutePoint> corrected = new ArrayList<>(
                    Level4LocalRoutes.fromLift(room));
            if (!"Lift".equals(start)) Collections.reverse(corrected);
            points.clear();
            points.addAll(corrected);
            progress = 0.0;
            arrived = false;
            confirmedAnchor = "";
            locationSource = "Locally corrected Level 4 entrance";
            updateGuidance();
            return;
        }
        String routeId = routeIdForRoom(room);
        if (routeId == null) {
            showRouteError("No Firestore route mapping for " + room);
            return;
        }

        txtInstruction.setText(AppLanguage.t(this, "Loading route from Firebase…"));
        firestore.collection("routes").document(routeId)
                .collection("routePoints").orderBy("order").get()
                .addOnSuccessListener(snapshot -> {
                    List<RouteMapView.RoutePoint> loaded = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        String name = doc.getString("name");
                        Number order = (Number) doc.get("order");
                        Number x = (Number) doc.get("x");
                        Number y = (Number) doc.get("y");
                        if (order != null && x != null && y != null) {
                            double px = x.doubleValue(), py = y.doubleValue();
                            if (px >= 0 && px <= 1 && py >= 0 && py <= 1) {
                                loaded.add(new RouteMapView.RoutePoint(
                                        name == null ? "Waypoint" : name,
                                        order.intValue(), px, py));
                            }
                        }
                    }
                    if (loaded.size() < 2) {
                        showRouteError("Firebase route has fewer than two valid points.");
                        return;
                    }
                    if (reverse) Collections.reverse(loaded);
                    points.clear();
                    points.addAll(loaded);
                    progress = 0.0;
                    arrived = false;
                    confirmedAnchor = "";
                    locationSource = "Firestore route · walking position is estimated";
                    updateGuidance();
                })
                .addOnFailureListener(e ->
                        showRouteError("Firebase loading failed: " + e.getMessage()));
    }

    private String routeIdForRoom(String room) {
        switch (room) {
            case "Android Lab": return "android_lab_to_lift";
            case "I.T Lecture Room": return "it_lecture_room_to_lift";
            case "Software Engineering Lab 2": return "software_engineering_lab_2_to_lift";
            case "Information Technology Lab 2": return "information_technology_lab_2_to_lift";
            case "Software Engineering Lab 1": return "software_engineering_lab_1_to_lift";
            case "Information Technology Lab 1": return "information_technology_lab_1_to_lift";
            case "I.T Lecture Room (A3A01)": return "it_lecture_room_a3a01_to_lift";
            case "I.T Office": return "it_office_to_lift";
            case "Office": return "office_to_lift";
            default: return null;
        }
    }

    private void showRouteError(String message) {
        points.clear();
        txtArrow.setVisibility(View.INVISIBLE);
        txtInstruction.setText(AppLanguage.t(this, message));
        locationSource = message;
        updateStatus();
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        checkAndRequestPermissions();
        startAvailableFeatures();
    }

    @Override protected void onPause() {
        active = false;
        handler.removeCallbacks(ticker);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        stopBleScan();
        super.onPause();
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void checkAndRequestPermissions() {
        List<String> missing = new ArrayList<>();
        if (!hasPermission(Manifest.permission.CAMERA)) missing.add(Manifest.permission.CAMERA);
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION))
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!hasPermission(Manifest.permission.BLUETOOTH_SCAN))
                missing.add(Manifest.permission.BLUETOOTH_SCAN);
            if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT))
                missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stepSensor != null
                && !hasPermission(Manifest.permission.ACTIVITY_RECOGNITION)) {
            missing.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (!missing.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    missing.toArray(new String[0]), PERMISSION_REQUEST);
        }
    }

    private void startAvailableFeatures() {
        if (!active) return;
        if (hasPermission(Manifest.permission.CAMERA)) startCamera();
        if (sensorManager != null) {
            if (rotationSensor != null) {
                sensorManager.registerListener(this, rotationSensor,
                        SensorManager.SENSOR_DELAY_UI);
            }
            if (stepSensor != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                    || hasPermission(Manifest.permission.ACTIVITY_RECOGNITION))) {
                sensorManager.registerListener(this, stepSensor,
                        SensorManager.SENSOR_DELAY_NORMAL);
            }
        }
        boolean bleAllowed = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        (hasPermission(Manifest.permission.BLUETOOTH_SCAN)
                                && hasPermission(Manifest.permission.BLUETOOTH_CONNECT)));
        if (bleAllowed) startBleScan();
        updateStatus();
    }

    @Override public void onRequestPermissionsResult(int requestCode,
                                                     @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST) startAvailableFeatures();
    }

    private void startCamera() {
        if (cameraStarted) return;
        cameraStarted = true;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
            } catch (Exception e) {
                cameraStarted = false;
                Toast.makeText(this,AppLanguage.t(this, "Camera error: " + e.getMessage()),
                        Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (!active) return;
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] matrix = new float[9], orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            SensorManager.getOrientation(matrix, orientation);
            float newHeading = wrap360((float) Math.toDegrees(orientation[0]));
            if (!headingReady) {
                headingDegrees = newHeading;
                headingReady = true;
            } else {
                headingDegrees = wrap360(headingDegrees +
                        0.22f * angleDifference(newHeading, headingDegrees));
            }
            updateArrowRotation();
        } else if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR
                && event.values.length > 0 && event.values[0] > 0
                && !points.isEmpty() && !arrived) {
            // Indoor distance is estimated, not read from BLE or Firebase.
            progress = Math.min(0.97,
                    progress + ESTIMATED_STEP_METRES / ESTIMATED_ROUTE_METRES);
            locationSource = "Walking estimate · verify endpoint with BLE";
            updateGuidance();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            try {
                String mac = result.getDevice().getAddress();
                int rssi = result.getRssi();
                if (mac == null) return;
                runOnUiThread(() -> receiveBeacon(mac, rssi));
            } catch (SecurityException ignored) {
                // Nearby devices permission may have changed.
            }
        }

        @Override public void onScanFailed(int errorCode) {
            runOnUiThread(() -> {
                bleScanning = false;
                scanStatus = "BLE scan failed (" + errorCode + ")";
                updateStatus();
            });
        }
    };

    private void startBleScan() {
        if (!active || bleScanning) return;
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                scanStatus = "Enable Bluetooth";
                updateStatus();
                return;
            }
            bleScanner = adapter.getBluetoothLeScanner();
            if (bleScanner == null) {
                scanStatus = "BLE scanner unavailable";
                updateStatus();
                return;
            }
            List<ScanFilter> filters = new ArrayList<>();
            filters.add(new ScanFilter.Builder().setDeviceAddress(LAB_MAC).build());
            filters.add(new ScanFilter.Builder().setDeviceAddress(LIFT_MAC).build());
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L)
                    .build();
            bleScanner.startScan(filters, settings, scanCallback);
            bleScanning = true;
            scanStatus = "Scanning two BP108B beacons";
        } catch (SecurityException e) {
            scanStatus = "Bluetooth permission required";
        } catch (RuntimeException e) {
            scanStatus = "BLE error: " + e.getMessage();
        }
        updateStatus();
    }

    private void stopBleScan() {
        if (!bleScanning) return;
        bleScanning = false;
        try {
            if (bleScanner != null) bleScanner.stopScan(scanCallback);
        } catch (RuntimeException ignored) { }
        bleScanner = null;
    }

    private void receiveBeacon(String mac, int rawRssi) {
        if (!active) return;
        long timeMillis = SystemClock.elapsedRealtime();
        if (mac.equalsIgnoreCase(LAB_MAC)) {
            labRssi = labRssi == null ? (double) rawRssi :
                    (0.55 * rawRssi + 0.45 * labRssi);
            labSeen = timeMillis;
        } else if (mac.equalsIgnoreCase(LIFT_MAC)) {
            liftRssi = liftRssi == null ? (double) rawRssi :
                    (0.55 * rawRssi + 0.45 * liftRssi);
            liftSeen = timeMillis;
        } else return;
        confirmBeaconCheckpoint();
        updateStatus();
    }

    private void confirmBeaconCheckpoint() {
        long now = SystemClock.elapsedRealtime();
        boolean labFresh = labRssi != null && now - labSeen < SIGNAL_FRESH_MS;
        boolean liftFresh = liftRssi != null && now - liftSeen < SIGNAL_FRESH_MS;
        boolean labNear = labFresh && labRssi >= NEAR_RSSI &&
                (!liftFresh || labRssi > liftRssi + 8);
        boolean liftNear = liftFresh && liftRssi >= NEAR_RSSI &&
                (!labFresh || liftRssi > labRssi + 8);
        String nearby = labNear ? "Android Lab" : (liftNear ? "Lift" : "");
        if (nearby.isEmpty()) {
            nearCandidate = "";
            nearCount = 0;
            return;
        }
        if (!nearby.equals(nearCandidate)) {
            nearCandidate = nearby;
            nearCount = 1;
        } else {
            nearCount++;
        }
        if (nearCount < REQUIRED_NEAR_SAMPLES || points.isEmpty()
                || nearby.equals(confirmedAnchor)) return;

        if (nearby.equals(start) && progress < 0.15) {
            confirmedAnchor = nearby;
            progress = 0;
            locationSource = start + " Beacon · start confirmed";
            updateGuidance();
        } else if (nearby.equals(destination) && progress >= 0.65) {
            // Never claim destination arrival based only on step count.
            confirmedAnchor = nearby;
            progress = 1;
            arrived = true;
            locationSource = destination + " Beacon · arrival confirmed";
            updateGuidance();
        }
    }

    private void updateGuidance() {
        if (points.size() < 2) {
            updateStatus();
            return;
        }
        if (arrived) {
            txtArrow.setVisibility(View.VISIBLE);
            txtArrow.setText(AppLanguage.t(this, "✓"));
            txtArrow.setRotation(0f);
            txtInstruction.setText(AppLanguage.t(this, "Arrived at " + destination + " · Beacon confirmed"));
            updateStatus();
            return;
        }

        double total = 0;
        for (int i = 1; i < points.size(); i++) total += segmentLength(i - 1, i);
        if (total < 0.000001) {
            showRouteError("Invalid Firestore route: points overlap.");
            return;
        }
        double remaining = total * progress;
        int segment = 0;
        double segmentFraction = 0;
        for (int i = 0; i < points.size() - 1; i++) {
            double length = segmentLength(i, i + 1);
            if (remaining <= length || i == points.size() - 2) {
                segment = i;
                segmentFraction = length < 0.000001 ? 0 :
                        Math.min(1.0, remaining / length);
                break;
            }
            remaining -= length;
        }

        RouteMapView.RoutePoint a = points.get(segment);
        RouteMapView.RoutePoint b = points.get(segment + 1);
        float routeBearing = segmentBearing(a, b);
        currentRouteBearing = routeBearing;

        double nextMetres = (1 - segmentFraction) * segmentLength(segment, segment + 1)
                / total * ESTIMATED_ROUTE_METRES;
        String instruction;
        if (segment + 2 < points.size()) {
            float nextBearing = segmentBearing(b, points.get(segment + 2));
            float turn = angleDifference(nextBearing, routeBearing);
            String turnText = Math.abs(turn) < 30 ? "continue straight" :
                    (Math.abs(turn) > 150 ? "turn around" :
                     (turn > 0 ? "turn right" : "turn left"));
            instruction = String.format(Locale.US,
                    "Follow route toward %s · in ~%.0f m, %s",
                    b.name, nextMetres, turnText);
        } else {
            instruction = String.format(Locale.US,
                    "Follow route to %s · about %.0f m remaining",
                    destination, (1 - progress) * ESTIMATED_ROUTE_METRES);
        }
        if (progress >= 0.97) instruction = "Near destination · waiting for "
                + destination + " Beacon confirmation";

        txtArrow.setText(AppLanguage.t(this, "↑"));
        txtArrow.setVisibility(View.VISIBLE);
        txtInstruction.setText(AppLanguage.t(this, instruction));
        updateArrowRotation();
        updateStatus();
    }

    private float currentRouteBearing = 0f;

    private double segmentLength(int i, int j) {
        RouteMapView.RoutePoint a = points.get(i), b = points.get(j);
        return Math.hypot((b.x - a.x) * MAP_ASPECT_RATIO, b.y - a.y);
    }

    /** 0=up on floorplan, 90=right, 180=down, 270=left. */
    private float segmentBearing(RouteMapView.RoutePoint a, RouteMapView.RoutePoint b) {
        return wrap360((float) Math.toDegrees(
                Math.atan2((b.x - a.x) * MAP_ASPECT_RATIO, -(b.y - a.y))));
    }

    private static float wrap360(float angle) {
        angle %= 360f;
        return angle < 0 ? angle + 360f : angle;
    }

    private static float angleDifference(float target, float current) {
        float delta = wrap360(target - current);
        return delta > 180f ? delta - 360f : delta;
    }

    private void updateArrowRotation() {
        if (arrived || points.size() < 2) return;
        // Rotate the on-screen arrow relative to the direction the phone is facing.
        float absoluteRoute = wrap360(currentRouteBearing + MAP_UP_AZIMUTH_DEGREES);
        txtArrow.setRotation(headingReady ? angleDifference(absoluteRoute, headingDegrees) : 0);
    }

    private void updateStatus() {
        if (txtCameraStatus == null) return;
        long now = SystemClock.elapsedRealtime();
        String lab = labRssi != null && now - labSeen < SIGNAL_FRESH_MS ?
                String.format(Locale.US, "%.0f", labRssi) : "--";
        String lift = liftRssi != null && now - liftSeen < SIGNAL_FRESH_MS ?
                String.format(Locale.US, "%.0f", liftRssi) : "--";
        String steps = stepSensor == null ? "No step detector" :
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        !hasPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                 ? "Allow physical activity" : "Steps active");
        txtCameraStatus.setText(AppLanguage.t(this, String.format(Locale.US,
                "%s\n%s · Lab %s dBm · Lift %s dBm\n%s · Approx. %.0f%% of route",
                locationSource, scanStatus, lab, lift, steps, progress * 100)));
    }
}
