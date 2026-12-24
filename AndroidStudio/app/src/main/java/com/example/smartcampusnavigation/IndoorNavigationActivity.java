package com.example.smartcampusnavigation;

import android.Manifest;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import androidx.appcompat.app.AlertDialog;
import android.widget.ScrollView;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import com.google.common.util.concurrent.ListenableFuture;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.util.Collections;
import java.util.Locale;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

public class IndoorNavigationActivity extends LanguageActivity implements SensorEventListener, DualBeaconScanner.Listener {

    private RouteMapView routeMapView;

    private TextView txtRoute;
    private TextView txtCurrentPosition;

    private Button btnCameraMode;
    // Shared forward/reverse presentation: CameraX preview + zoomable BLE route map.
    // Reverse navigation keeps its own verified route/BLE logic; the UI is reused.
    private ZoomableNavigationMap reverseZoomMap;
    private FrameLayout reverseCameraPanel;
    private FrameLayout reverseCameraHost;
    private FrameLayout reverseGuidanceSlot;
    private Button reverseFinishButton;
    private boolean liftQrScanInProgress;
    private boolean liftQrVerified;
    private PreviewView reverseCameraPreview;
    private TextView reverseCameraState;
    private boolean cameraPanelExpanded = true;
    private boolean cameraPreviewPending;
    private boolean cameraPreviewBound;
    private boolean waitingForBlePermission;
    private ProcessCameraProvider reverseCameraProvider;
    private static final int REVERSE_CAMERA_PERMISSION_REQUEST = 6102;
    private static final String STATE_CAMERA_PANEL_EXPANDED = "reverse_camera_panel_expanded";

    private FirebaseFirestore db;

    private String start;
    private String destination;

    private TextView txtLocalizationStatus;
    private DualBeaconScanner beaconScanner;
    private BleGuidanceBanner guidanceBanner;
    private Double secondTurnRssi;
    private long secondTurnSeen;
    private Double firstTurnRssi;
    private long firstTurnSeen;
    private String lastReverseZone = "";
    private long lastReverseSwitch;
    private final StableZone reverseLabCandidate = new StableZone();
    private final StableZone reverseTurnCandidate = new StableZone();
    private final StableZone reverseFirstCandidate = new StableZone();
    private final StableZone reverseLiftCandidate = new StableZone();

    private static final class StableZone {
        int samples;
        long firstAt, lastAt;
        void reset() { samples = 0; firstAt = lastAt = 0L; }
        void add(long now) {
            if (samples == 0 || now <= lastAt || now - lastAt > 3000L) {
                samples = 0;
                firstAt = now;
            }
            ++samples;
            lastAt = now;
        }
        boolean stable() { return samples >= 2 && lastAt - firstAt >= 850L; }
    }

    private boolean isAndroidLabToLift() {
        return "Android Lab".equals(start) && "Lift".equals(destination);
    }

    private boolean isLevel4RoomToLift() {
        return "Lift".equals(destination) && Level4LocalRoutes.supports(start);
    }
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private final Handler updateHandler = new Handler(Looper.getMainLooper());
    private boolean pageActive = false;
    private boolean headingInitialized = false;
    private float smoothedHeading = 0f;

    // Set this after checking the North orientation of the actual floorplan.
    private static final float MAP_NORTH_OFFSET_DEGREES = 0f;
    private static final long FRESH_SIGNAL_MS = 3500L; // stale competing signal expires sooner
    private static final double NEAR_BEACON_RSSI = -72.0;
    private static final int REQUIRED_BEACON_SAMPLES = 3;

    private final List<RouteMapView.RoutePoint> activeRoute = new ArrayList<>();
    private double routeProgress = 0.0;  // 0=start, 1=destination
    private Double labRssi = null;
    private Double liftRssi = null;
    private long labSeen = 0L;
    private long liftSeen = 0L;
    private String lastAnchor = "";
    private String candidateAnchor = "";
    private int candidateCount = 0;
    private String routeDataSource = "Loading Firebase route";
    private String scannerState = "Waiting for BLE permission";

    private final Runnable signalTicker = new Runnable() {
        @Override public void run() {
            if (!pageActive) return;
            refreshLocalizationStatus();
            updateHandler.postDelayed(this, 1000L);
        }
    };


    // =====================================
    // LEVEL 4 COMMON CORRIDOR COORDINATES
    // =====================================

    private static final double MAIN_X = 0.485;

    private static final double TOP_Y = 0.28;

    private static final double RIGHT_X = 0.82;

    private static final double MAIN_MIDDLE_Y = 0.52;

    private static final double MAIN_LOWER_Y = 0.66;

    private static final double LOBBY_X = 0.50;
    private static final double LOBBY_Y = 0.69;

    private static final double LIFT_X = 0.53;
    private static final double LIFT_Y = 0.69;


    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_indoor_navigation
        );


        // =====================================
        // FIREBASE
        // =====================================

        db = FirebaseFirestore.getInstance();


        // =====================================
        // CONNECT XML
        // =====================================

        routeMapView =
                findViewById(R.id.routeMapView);

        txtRoute =
                findViewById(R.id.txtRoute);

        txtCurrentPosition =
                findViewById(R.id.txtCurrentPosition);

        txtLocalizationStatus = findViewById(R.id.txtLocalizationStatus);

        btnCameraMode =
                findViewById(R.id.btnCameraMode);

        if (savedInstanceState != null) {
            cameraPanelExpanded = savedInstanceState.getBoolean(
                    STATE_CAMERA_PANEL_EXPANDED, true);
        }
        installReverseScreenshotLayout();


        // =====================================
        // GET ROUTE
        // =====================================

        start =
                getIntent().getStringExtra("start");

        destination =
                getIntent().getStringExtra("destination");


        if (start == null) {
            start = "Android Lab";
        }

        if (destination == null) {
            destination = "Lift";
        }
        // Keep current printed QR/display names consistent with Level 4 menu.
        start = Level4LocalRoutes.canonicalName(start);
        destination = Level4LocalRoutes.canonicalName(destination);


        txtRoute.setText(AppLanguage.t(this, 
                start + " → " + destination
        ));


        txtCurrentPosition.setText(AppLanguage.t(this, "📍 You are here:")
                + " " + NavigationI18n.room(this, start));


        // =====================================
        // LEVEL 4 MAP
        // =====================================

        routeMapView.setFloorPlanResource(
                R.drawable.level4_map
        );
        routeMapView.setShowHeadingArrow(true);
        beaconScanner = new DualBeaconScanner(this, this);
        guidanceBanner = new BleGuidanceBanner(this);
        guidanceBanner.setPreferredSlot(reverseGuidanceSlot);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }


        // =====================================
        // LOAD ROUTE
        // =====================================

        loadRoute();


        // =====================================
        // CAMERA
        // =====================================

        // Camera is a live visual aid and does NOT require a Firestore route.
        // This also works for Toilet, whose route intentionally remains local.
        if (btnCameraMode != null) {
            btnCameraMode.setEnabled(true);
            updateReverseCameraButton();
            btnCameraMode.setOnClickListener(v -> toggleReverseCamera());
            // Preserve the existing separate Camera Mode for older classroom
            // routes. Toilet remains local-only, but now has the live preview.
            btnCameraMode.setOnLongClickListener(v -> {
                if (Level4LocalRoutes.TOILET.equals(start)) {
                    Toast.makeText(this,AppLanguage.t(this, "Toilet uses local camera + map guidance."),
                            Toast.LENGTH_SHORT).show();
                    return true;
                }
                Intent legacyMode = new Intent(this, CameraNavigationActivity.class);
                legacyMode.putExtra("start", start);
                legacyMode.putExtra("destination", destination);
                startActivity(legacyMode);
                return true;
            });
        }
    }


    // =========================================
    // REVERSE UI: SAME MAP TOOLS & CAMERA AS FORWARD
    // =========================================

    private int reverseDp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    /**
     * Match the forward Level 4 screenshot's reading order:
     * header -> live camera -> persistent BLE guidance -> zoomable map ->
     * BLE status -> arrival action.  Reuses the five existing XML views,
     * so no additional XML resources, IDs or Java classes are required.
     * RouteMapView stays the SAME instance and preserves Firestore/blue-dot data.
     */
    private void installReverseScreenshotLayout() {
        if (routeMapView == null || txtRoute == null
                || txtCurrentPosition == null || txtLocalizationStatus == null) return;

        // Take the original widgets out of their XML parents before setting the
        // new container.  All existing Java references and IDs remain valid.
        detachReverseView(routeMapView);
        detachReverseView(txtRoute);
        detachReverseView(txtCurrentPosition);
        detachReverseView(txtLocalizationStatus);
        if (btnCameraMode != null) detachReverseView(btnCameraMode);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Color.rgb(250, 248, 255));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(Color.rgb(250, 248, 255));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(reverseDp(16), reverseDp(20),
                reverseDp(16), reverseDp(12));
        column.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView stepTitle = new TextView(this);
        stepTitle.setText(AppLanguage.t(this, "STEP 2 OF 2 \u2022 LEVEL 4"));
        stepTitle.setTextColor(Color.rgb(109, 73, 199));
        stepTitle.setTextSize(14f);
        stepTitle.setTypeface(null, Typeface.BOLD);
        stepTitle.setGravity(Gravity.CENTER);
        header.addView(stepTitle);

        TextView pageTitle = new TextView(this);
        pageTitle.setText(AppLanguage.t(this, "Level 4 Navigation"));
        pageTitle.setTextColor(Color.rgb(37, 33, 44));
        pageTitle.setTextSize(23f);
        pageTitle.setTypeface(null, Typeface.BOLD);
        pageTitle.setGravity(Gravity.CENTER);
        header.addView(pageTitle);

        txtRoute.setTextSize(17f);
        txtRoute.setTextColor(Color.rgb(37, 33, 44));
        txtRoute.setGravity(Gravity.CENTER);
        header.addView(txtRoute, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        txtCurrentPosition.setGravity(Gravity.CENTER);
        txtCurrentPosition.setTextColor(Color.rgb(26, 158, 211));
        txtCurrentPosition.setTextSize(12f);
        txtCurrentPosition.setPadding(0, reverseDp(3), 0, 0);
        header.addView(txtCurrentPosition, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // Camera is the first large visual block. Its toggle remains reachable
        // even when preview is hidden (the host collapses to a 46dp toolbar).
        reverseCameraHost = new FrameLayout(this);
        reverseCameraHost.setBackgroundColor(Color.rgb(28, 27, 32));
        column.addView(reverseCameraHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                reverseDp(cameraPanelExpanded ? 255 : 46)));

        reverseCameraPanel = new FrameLayout(this);
        reverseCameraPanel.setBackgroundColor(Color.rgb(28, 27, 32));
        reverseCameraHost.addView(reverseCameraPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        reverseCameraPreview = new PreviewView(this);
        reverseCameraPreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        reverseCameraPreview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        reverseCameraPanel.addView(reverseCameraPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        reverseCameraState = new TextView(this);
        reverseCameraState.setText(AppLanguage.t(this, cameraPanelExpanded
                ? "CAMERA · LIVE VIEW (follow BLE + red map)"
                : "CAMERA HIDDEN · MAP-ONLY"));
        reverseCameraState.setTextColor(Color.WHITE);
        reverseCameraState.setTextSize(11f);
        reverseCameraState.setBackgroundColor(Color.rgb(92, 64, 181));
        reverseCameraState.setPadding(reverseDp(9), reverseDp(8),
                reverseDp(9), reverseDp(8));
        FrameLayout.LayoutParams stateLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        stateLp.setMargins(reverseDp(8), reverseDp(8), 0, 0);
        reverseCameraHost.addView(reverseCameraState, stateLp);

        if (btnCameraMode != null) {
            btnCameraMode.setAllCaps(false);
            btnCameraMode.setTextSize(11f);
            btnCameraMode.setTextColor(Color.WHITE);
            btnCameraMode.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.rgb(92, 64, 181)));
            FrameLayout.LayoutParams cameraButtonLp = new FrameLayout.LayoutParams(
                    reverseDp(140), reverseDp(45), Gravity.BOTTOM | Gravity.END);
            cameraButtonLp.setMargins(0, 0, reverseDp(5), reverseDp(3));
            reverseCameraHost.addView(btnCameraMode, cameraButtonLp);
        }
        reverseCameraPanel.setVisibility(cameraPanelExpanded ? View.VISIBLE : View.GONE);

        // The guidance card must be a REAL slot between camera and map.
        // Without this, BleGuidanceBanner falls back to a temporary overlay.
        reverseGuidanceSlot = new FrameLayout(this);
        reverseGuidanceSlot.setVisibility(View.GONE);
        reverseGuidanceSlot.setBackgroundColor(Color.rgb(250, 248, 255));
        column.addView(reverseGuidanceSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        reverseZoomMap = new ZoomableNavigationMap(this);
        reverseZoomMap.setBackgroundColor(Color.WHITE);
        reverseZoomMap.setMapContent(routeMapView);
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, reverseDp(365));
        mapLp.topMargin = reverseDp(8);
        column.addView(reverseZoomMap, mapLp);

        txtLocalizationStatus.setGravity(Gravity.CENTER);
        txtLocalizationStatus.setTextSize(12f);
        txtLocalizationStatus.setTextColor(Color.rgb(62, 48, 115));
        txtLocalizationStatus.setBackgroundColor(Color.rgb(235, 230, 251));
        txtLocalizationStatus.setPadding(reverseDp(12), reverseDp(12),
                reverseDp(12), reverseDp(12));
        LinearLayout.LayoutParams bleStatusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bleStatusLp.topMargin = reverseDp(10);
        column.addView(txtLocalizationStatus, bleStatusLp);

        reverseFinishButton = new Button(this);
        reverseFinishButton.setText(AppLanguage.t(this, "SCAN LEVEL 4 LIFT QR TO CONFIRM"));
        reverseFinishButton.setAllCaps(false);
        reverseFinishButton.setTextSize(14f);
        reverseFinishButton.setTextColor(Color.WHITE);
        reverseFinishButton.setTypeface(null, Typeface.BOLD);
        GradientDrawable purpleButton = new GradientDrawable();
        purpleButton.setColor(Color.rgb(112, 74, 207));
        purpleButton.setCornerRadius(reverseDp(30));
        reverseFinishButton.setBackground(purpleButton);
        LinearLayout.LayoutParams finishLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, reverseDp(54));
        finishLp.setMargins(reverseDp(12), reverseDp(14),
                reverseDp(12), reverseDp(22));
        column.addView(reverseFinishButton, finishLp);
        reverseFinishButton.setOnClickListener(v -> {
            if (liftQrVerified) finish();
            else startLiftQrScan();
        });
        setContentView(scroll);
    }

    /** All Level 4 room -> Lift paths finish by scanning the L4 Lift code. */
    private void startLiftQrScan() {
        if (liftQrScanInProgress || liftQrVerified) return;
        liftQrScanInProgress = true;
        reverseFinishButton.setEnabled(false);
        reverseFinishButton.setText(AppLanguage.t(this, "OPENING QR SCANNER..."));
        stopReverseCamera();
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try { future.get().unbindAll(); } catch (Exception ignored) { }
            if (isFinishing() || isDestroyed()) return;
            try {
                ClassroomQrVerifier.scan(this, "STAMPIN", "L4", "LIFT",
                        new ClassroomQrVerifier.Callback() {
                            @Override public void onVerified() { liftQrResult(true, null); }
                            @Override public void onWrongRoom(String roomId) {
                                liftQrResult(false, "Wrong QR or floor. Scan the LEVEL 4 LIFT QR.");
                            }
                            @Override public void onInvalidCode() {
                                liftQrResult(false, "This is not a Smart Campus QR code.");
                            }
                            @Override public void onCancelled() { liftQrResult(false, null); }
                            @Override public void onError(String error) {
                                liftQrResult(false, "QR scanner unavailable: " + error);
                            }
                        });
            } catch (RuntimeException error) {
                liftQrResult(false, "Unable to open QR scanner. Check Google Play services.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void liftQrResult(boolean verified, String error) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            liftQrScanInProgress = false;
            reverseFinishButton.setEnabled(true);
            if (verified) {
                liftQrVerified = true;
                reverseFinishButton.setText(AppLanguage.t(this, "QR VERIFIED · FINISH NAVIGATION"));
                txtLocalizationStatus.setText(AppLanguage.t(this, "✓ Stampin Level 4 Lift QR verified · Destination reached"));
                if (guidanceBanner != null) guidanceBanner.show("lift_qr_verified",
                        "Level 4 Lift verified", "Correct Lift QR scanned. Navigation completed.");
            } else {
                reverseFinishButton.setText(AppLanguage.t(this, "SCAN LEVEL 4 LIFT QR TO CONFIRM"));
                if (error != null) {
                    Toast.makeText(this,AppLanguage.t(this, error), Toast.LENGTH_LONG).show();
                    if (guidanceBanner != null) guidanceBanner.show("lift_qr_wrong",
                            "Lift not verified", error);
                }
            }
            if (pageActive && cameraPanelExpanded) startReverseCameraIfAllowed();
        });
    }

    private void detachReverseView(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private void updateReverseCameraButton() {
        if (btnCameraMode == null) return;
        boolean hasLegacyCamera = !Level4LocalRoutes.TOILET.equals(start);
        btnCameraMode.setText(AppLanguage.t(this, cameraPanelExpanded ? "Hide camera" : "Show camera"));
        btnCameraMode.setContentDescription(AppLanguage.t(this, hasLegacyCamera
                ? "Toggle live camera; long press to open full camera mode"
                : "Toggle live camera preview"));
    }

    private void toggleReverseCamera() {
        cameraPanelExpanded = !cameraPanelExpanded;
        if (reverseCameraPanel != null) {
            reverseCameraPanel.setVisibility(cameraPanelExpanded ? View.VISIBLE : View.GONE);
        }
        if (reverseCameraHost != null) {
            ViewGroup.LayoutParams layout = reverseCameraHost.getLayoutParams();
            layout.height = reverseDp(cameraPanelExpanded ? 255 : 46);
            reverseCameraHost.setLayoutParams(layout);
        }
        updateReverseCameraButton();
        if (cameraPanelExpanded) {
            startReverseCameraIfAllowed();
        } else {
            stopReverseCamera();
            if (reverseCameraState != null) {
                reverseCameraState.setText(AppLanguage.t(this, "CAMERA HIDDEN · MAP-ONLY"));
            }
        }
    }

    private void startReverseCameraIfAllowed() {
        if (!pageActive || !cameraPanelExpanded || reverseCameraPreview == null
                || liftQrScanInProgress) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            // Android cannot show both Camera and Nearby Devices dialogs at once.
            if (waitingForBlePermission) {
                reverseCameraState.setText(AppLanguage.t(this, "Allow BLE permissions first, then enable camera"));
                return;
            }
            reverseCameraState.setText(AppLanguage.t(this, "Camera permission is needed for live view"));
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA},
                    REVERSE_CAMERA_PERMISSION_REQUEST);
            return;
        }
        if (cameraPreviewBound || cameraPreviewPending) return;
        cameraPreviewPending = true;
        reverseCameraState.setText(AppLanguage.t(this, "CAMERA • STARTING LIVE PREVIEW"));
        ListenableFuture<ProcessCameraProvider> providerFuture =
                ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            cameraPreviewPending = false;
            if (!pageActive || !cameraPanelExpanded || liftQrScanInProgress
                    || isFinishing() || isDestroyed()) return;
            try {
                reverseCameraProvider = providerFuture.get();
                reverseCameraProvider.unbindAll();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(reverseCameraPreview.getSurfaceProvider());
                reverseCameraProvider.bindToLifecycle(
                        this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                cameraPreviewBound = true;
                reverseCameraState.setText(AppLanguage.t(this, "CAMERA • LIVE VIEW (follow BLE + red map)"));
            } catch (Exception error) {
                cameraPreviewBound = false;
                reverseCameraState.setText(AppLanguage.t(this, "Camera unavailable; map navigation still works"));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void stopReverseCamera() {
        if (reverseCameraProvider != null && cameraPreviewBound) {
            reverseCameraProvider.unbindAll();
        }
        cameraPreviewBound = false;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean(STATE_CAMERA_PANEL_EXPANDED, cameraPanelExpanded);
        super.onSaveInstanceState(outState);
    }

    // =========================================
    // LOAD ROUTE
    // =========================================

    private void loadRoute() {

        // The Toilet route is saved on this device only. NEVER query Firestore.
        if (Level4LocalRoutes.TOILET.equals(start) && "Lift".equals(destination)) {
            loadLocalRoute();
            return;
        }
        // Level 4 has one authoritative Lift -> room route for each destination.
        // Reverse its points instead of using stale room_to_lift documents.
        if (isLevel4RoomToLift()) {
            if (Level4LocalRoutes.OFFICE.equals(start)
                    || Level4LocalRoutes.hasUpdatedDoorway(start)) {
                // Reverse the corrected locally marked entrance; do not
                // reverse an outdated Firestore doorway path.
                loadLocalRoute();
                return;
            }
            String canonicalId = FirestoreSync.routeId(4, start);
            db.collection("routes").document(canonicalId)
                    .collection("routePoints").orderBy("order").get()
                    .addOnSuccessListener(snapshot -> {
                        List<RouteMapView.RoutePoint> points = new ArrayList<>();
                        for (QueryDocumentSnapshot document : snapshot) {
                            String name = document.getString("name");
                            Number orderValue = (Number) document.get("order");
                            Number xValue = (Number) document.get("x");
                            Number yValue = (Number) document.get("y");
                            if (orderValue == null || xValue == null || yValue == null) continue;
                            double x = xValue.doubleValue(), y = yValue.doubleValue();
                            if (!Double.isFinite(x) || !Double.isFinite(y) ||
                                    x < 0 || x > 1 || y < 0 || y > 1) continue;
                            points.add(new RouteMapView.RoutePoint(
                                    name == null ? "Waypoint" : name, orderValue.intValue(), x, y));
                        }
                        if (points.size() < 2) {
                            loadLocalRoute();
                            return;
                        }
                        Collections.reverse(points);
                        routeMapView.setRoutePoints(points);
                        onRouteReady(points, "Firestore Lift route reversed");
                    })
                    .addOnFailureListener(e -> loadLocalRoute());
            return;
        }

        // The reverse journey uses the same Firestore points in reverse order.
        final boolean reverseAndroidRoute = start.equals("Lift") && destination.equals("Android Lab");
        String routeId = reverseAndroidRoute ? "android_lab_to_lift" :
                getRouteId(start, destination);


        // No Firebase route ID
        if (routeId == null) {

            loadLocalRoute();

            return;
        }


        // =====================================
        // TRY FIREBASE FIRST
        // =====================================

        db.collection("routes")
                .document(routeId)
                .collection("routePoints")
                .orderBy("order")
                .get()

                .addOnSuccessListener(snapshot -> {

                    // Firebase route doesn't exist yet
                    if (snapshot.isEmpty()) {

                        loadLocalRoute();

                        return;
                    }


                    List<RouteMapView.RoutePoint> points =
                            new ArrayList<>();


                    for (QueryDocumentSnapshot document :
                            snapshot) {


                        String name =
                                document.getString("name");


                        Number orderValue =
                                (Number)
                                        document.get("order");


                        Number xValue =
                                (Number)
                                        document.get("x");


                        Number yValue =
                                (Number)
                                        document.get("y");


                        if (
                                name != null
                                        &&
                                        orderValue != null
                                        &&
                                        xValue != null
                                        &&
                                        yValue != null
                        ) {

                            points.add(
                                    new RouteMapView.RoutePoint(

                                            name,

                                            orderValue.intValue(),

                                            xValue.doubleValue(),

                                            yValue.doubleValue()

                                    )
                            );
                        }
                    }


                    if (points.size() < 2) {

                        loadLocalRoute();

                        return;
                    }


                    if (reverseAndroidRoute) Collections.reverse(points);

                    // Firestore is the source of route coordinates.
                    routeMapView.setRoutePoints(points);


                    // First point = current location
                    RouteMapView.RoutePoint first =
                            points.get(0);


                    routeMapView.setCurrentLocation(
                            start,
                            first.x,
                            first.y
                    );
                    onRouteReady(points, "Firestore route loaded");

                })

                .addOnFailureListener(e -> {

                    // Firebase error → use local backup
                    loadLocalRoute();

                });
    }


    // =========================================
    // FIREBASE ROUTE ID
    // =========================================

    private String getRouteId(
            String start,
            String destination) {


        // =====================================
        // ROOM → LIFT
        // =====================================

        if (destination.equals("Lift")) {

            switch (start) {

                case "Android Lab":

                    return "android_lab_to_lift";


                case "I.T Lecture Room":

                    return "it_lecture_room_to_lift";


                case "Software Engineering Lab 2":

                    return "software_engineering_lab_2_to_lift";


                case "Information Technology Lab 2":

                    return "information_technology_lab_2_to_lift";


                case "Software Engineering Lab 1":

                    return "software_engineering_lab_1_to_lift";


                case "Information Technology Lab 1":

                    return "information_technology_lab_1_to_lift";


                case "I.T Lecture Room (A3A01)":

                    return "it_lecture_room_a3a01_to_lift";


                case "I.T Office":

                    return "it_office_to_lift";


                case "Office":

                    return "office_to_lift";
            }
        }


        // =====================================
        // LIFT → LEVEL 4 ROOMS
        // =====================================

        if (start.equals("Lift")) {

            switch (destination) {

                case "Android Lab":
                    return "lift_to_android_lab";

                case "I.T Lecture Room":
                    return "lift_to_it_lecture_room";

                case "Software Engineering Lab 2":
                    return "lift_to_software_engineering_lab_2";

                case "Information Technology Lab 2":
                    return "lift_to_information_technology_lab_2";

                case "Software Engineering Lab 1":
                    return "lift_to_software_engineering_lab_1";

                case "Information Technology Lab 1":
                    return "lift_to_information_technology_lab_1";

                case "I.T Lecture Room (A3A01)":
                    return "lift_to_it_lecture_room_a3a01";

                case "I.T Office":
                    return "lift_to_it_office";

                case "Office":
                    return "lift_to_office";
            }
        }


        return null;
    }


    // =========================================
    // LOCAL ROUTES
    // =========================================

    private void loadLocalRoute() {

        if (isLevel4RoomToLift()) {
            List<RouteMapView.RoutePoint> points =
                    Level4LocalRoutes.TOILET.equals(start)
                            ? Level4LocalRoutes.loadToiletRoute(this)
                            : new ArrayList<>(Level4LocalRoutes.fromLift(start));
            if (points.size() < 2 && Level4LocalRoutes.TOILET.equals(start)) {
                txtCurrentPosition.setText(AppLanguage.t(this, "Toilet route unavailable: check local map data."));
                return;
            }
            if (points.size() >= 2) {
                Collections.reverse(points);
                routeMapView.setRoutePoints(points);
                onRouteReady(points, Level4LocalRoutes.TOILET.equals(start)
                        ? "Built-in local Toilet route reversed • no Firebase"
                        : "Verified local Lift route reversed");
            }
            return;
        }

        List<RouteMapView.RoutePoint> points =
                new ArrayList<>();


        // =====================================
        // ANDROID LAB → LIFT
        // =====================================

        if (
                start.equals("Android Lab")
                        &&
                        destination.equals("Lift")
        ) {

            addAndroidLabToLift(points);

            routeMapView.setCurrentLocation(
                    "Android Lab",
                    0.73,
                    0.50
            );
        }


        // =====================================
        // INFORMATION TECHNOLOGY LAB 2 → LIFT
        //
        // CORRECT SCHOOL ROUTE:
        //
        // IT Lab 2
        //     →
        // Right Corridor
        //     ↑
        // Top Corridor
        //     ←
        // Main Corridor
        //     ↓
        // Lobby
        //     →
        // Lift
        // =====================================

        else if (
                start.equals(
                        "Information Technology Lab 2"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addITLab2ToLift(points);

            routeMapView.setCurrentLocation(

                    "Information Technology Lab 2",

                    0.70,
                    0.43

            );
        }


        // =====================================
        // SOFTWARE ENGINEERING LAB 2 → LIFT
        // =====================================

        else if (
                start.equals(
                        "Software Engineering Lab 2"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addSELab2ToLift(points);

            routeMapView.setCurrentLocation(

                    "Software Engineering Lab 2",

                    0.70,
                    0.35

            );
        }


        // =====================================
        // I.T LECTURE ROOM → LIFT
        // =====================================

        else if (
                start.equals(
                        "I.T Lecture Room"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addITLectureRoomToLift(points);

            routeMapView.setCurrentLocation(

                    "I.T Lecture Room",

                    0.58,
                    0.35

            );
        }


        // =====================================
        // SOFTWARE ENGINEERING LAB 1 → LIFT
        // =====================================

        else if (
                start.equals(
                        "Software Engineering Lab 1"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addRightSideRoomToLift(

                    points,

                    "Software Engineering Lab 1",

                    0.91,
                    0.35,

                    0.84,
                    0.35

            );


            routeMapView.setCurrentLocation(

                    start,

                    0.91,
                    0.35

            );
        }


        // =====================================
        // INFORMATION TECHNOLOGY LAB 1 → LIFT
        // =====================================

        else if (
                start.equals(
                        "Information Technology Lab 1"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addRightSideRoomToLift(

                    points,

                    "Information Technology Lab 1",

                    0.91,
                    0.45,

                    0.84,
                    0.45

            );


            routeMapView.setCurrentLocation(

                    start,

                    0.91,
                    0.45

            );
        }


        // =====================================
        // I.T LECTURE ROOM A3A01 → LIFT
        // =====================================

        else if (
                start.equals(
                        "I.T Lecture Room (A3A01)"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addRightSideRoomToLift(

                    points,

                    "I.T Lecture Room (A3A01)",

                    0.91,
                    0.57,

                    0.84,
                    0.57

            );


            routeMapView.setCurrentLocation(

                    start,

                    0.91,
                    0.57

            );
        }


        // =====================================
        // I.T OFFICE → LIFT
        // =====================================

        else if (
                start.equals(
                        "I.T Office"
                )
                        &&
                        destination.equals("Lift")
        ) {

            addITOfficeToLift(points);

            routeMapView.setCurrentLocation(

                    start,

                    0.73,
                    0.20

            );
        }


        // =====================================
        // OFFICE → LIFT
        // =====================================

        else if (
                start.equals("Office")
                        &&
                        destination.equals("Lift")
        ) {

            addOfficeToLift(points);

            routeMapView.setCurrentLocation(

                    start,

                    0.91,
                    0.20

            );
        }


        // =====================================
        // LIFT → ANDROID LAB
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Android Lab")
        ) {

            addLiftToAndroidLab(points);

            routeMapView.setCurrentLocation(

                    "Lift",

                    LIFT_X,
                    LIFT_Y

            );
        }


        // =====================================
        // LIFT → I.T LECTURE ROOM
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("I.T Lecture Room")
        ) {

            addLiftToITLectureRoom(points);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → SOFTWARE ENGINEERING LAB 2
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Software Engineering Lab 2")
        ) {

            addLiftToSELab2(points);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → INFORMATION TECHNOLOGY LAB 2
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Information Technology Lab 2")
        ) {

            addLiftToITLab2(points);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → SOFTWARE ENGINEERING LAB 1
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Software Engineering Lab 1")
        ) {

            addLiftToRightSideRoom(points,
                    "Software Engineering Lab 1",
                    0.84,
                    0.35,
                    0.91,
                    0.35);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → INFORMATION TECHNOLOGY LAB 1
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Information Technology Lab 1")
        ) {

            addLiftToRightSideRoom(points,
                    "Information Technology Lab 1",
                    0.84,
                    0.45,
                    0.91,
                    0.45);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → I.T LECTURE ROOM A3A01
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("I.T Lecture Room (A3A01)")
        ) {

            addLiftToRightSideRoom(points,
                    "I.T Lecture Room (A3A01)",
                    0.84,
                    0.57,
                    0.91,
                    0.57);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → I.T OFFICE
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("I.T Office")
        ) {

            addLiftToITOffice(points);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        // =====================================
        // LIFT → OFFICE
        // =====================================

        else if (
                start.equals("Lift")
                        &&
                        destination.equals("Office")
        ) {

            addLiftToOffice(points);
            routeMapView.setCurrentLocation("Lift", LIFT_X, LIFT_Y);
        }


        else {

            Toast.makeText(

                    this,AppLanguage.t(this, "This route is not available yet."),

                    Toast.LENGTH_SHORT

            ).show();

            return;
        }


        routeMapView.setRoutePoints(points);
        onRouteReady(points, "Offline route fallback (Firebase route unavailable)");
    }


    // ==================================================
    // IT LAB 2 → LIFT
    // CORRECTED ROUTE
    // ==================================================

    private void addITLab2ToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        // 1. Inside IT Lab 2
        p.add(
                new RouteMapView.RoutePoint(

                        "Information Technology Lab 2",

                        order++,

                        0.70,
                        0.43
                )
        );


        // 2. Door on RIGHT side
        p.add(
                new RouteMapView.RoutePoint(

                        "IT Lab 2 Door",

                        order++,

                        0.79,
                        0.43
                )
        );


        // 3. Enter right corridor
        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        0.43
                )
        );


        // 4. Go UP
        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor Top",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        // 5. Turn LEFT along top corridor
        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        // 6 onward → Lift
        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // ANDROID LAB → LIFT
    // ==================================================

    private void addAndroidLabToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "Android Lab",

                        order++,

                        0.73,
                        0.50
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Android Lab Door",

                        order++,

                        0.79,
                        0.50
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        0.50
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor Top",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // SOFTWARE ENGINEERING LAB 2 → LIFT
    // ==================================================

    private void addSELab2ToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "Software Engineering Lab 2",

                        order++,

                        0.70,
                        0.35
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "SE Lab 2 Door",

                        order++,

                        0.79,
                        0.35
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        0.35
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor Top",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // I.T LECTURE ROOM → LIFT
    // ==================================================

    private void addITLectureRoomToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "I.T Lecture Room",

                        order++,

                        0.58,
                        0.35
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "I.T Lecture Room Door",

                        order++,

                        0.51,
                        0.35
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Main Corridor",

                        order++,

                        MAIN_X,
                        0.35
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // RIGHT-SIDE ROOM → LIFT
    // ==================================================

    private void addRightSideRoomToLift(
            List<RouteMapView.RoutePoint> p,
            String name,
            double startX,
            double startY,
            double doorX,
            double doorY) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        name,

                        order++,

                        startX,
                        startY
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        name + " Door",

                        order++,

                        doorX,
                        doorY
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        doorY
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor Top",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // I.T OFFICE → LIFT
    // ==================================================

    private void addITOfficeToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "I.T Office",

                        order++,

                        0.73,
                        0.20
                )
        );


        // Exit down to top corridor
        p.add(
                new RouteMapView.RoutePoint(

                        "I.T Office Door",

                        order++,

                        0.77,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // OFFICE → LIFT
    // ==================================================

    private void addOfficeToLift(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "Office",

                        order++,

                        0.91,
                        0.20
                )
        );


        // Exit to right corridor
        p.add(
                new RouteMapView.RoutePoint(

                        "Office Door",

                        order++,

                        0.84,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        addMainCorridorToLift(
                p,
                order
        );
    }


    // ==================================================
    // COMMON MAIN CORRIDOR → LIFT
    // ==================================================

    private void addMainCorridorToLift(
            List<RouteMapView.RoutePoint> p,
            int order) {


        p.add(
                new RouteMapView.RoutePoint(

                        "Main Corridor 1",

                        order++,

                        MAIN_X,
                        MAIN_MIDDLE_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Main Corridor 2",

                        order++,

                        MAIN_X,
                        MAIN_LOWER_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Lobby",

                        order++,

                        LOBBY_X,
                        LOBBY_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Lift",

                        order,

                        LIFT_X,
                        LIFT_Y
                )
        );
    }


    // ==================================================
    // LIFT → ANDROID LAB
    // ==================================================

    private void addLiftToAndroidLab(
            List<RouteMapView.RoutePoint> p) {

        int order = 1;


        p.add(
                new RouteMapView.RoutePoint(

                        "Lift",

                        order++,

                        LIFT_X,
                        LIFT_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Lobby",

                        order++,

                        LOBBY_X,
                        LOBBY_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Main Corridor Lower",

                        order++,

                        MAIN_X,
                        MAIN_LOWER_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Main Corridor",

                        order++,

                        MAIN_X,
                        MAIN_MIDDLE_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Top Corridor",

                        order++,

                        MAIN_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor Top",

                        order++,

                        RIGHT_X,
                        TOP_Y
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Right Corridor",

                        order++,

                        RIGHT_X,
                        0.50
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Android Lab Door",

                        order++,

                        0.79,
                        0.50
                )
        );


        p.add(
                new RouteMapView.RoutePoint(

                        "Android Lab",

                        order,

                        0.73,
                        0.50
                )
        );
    }

    // ==================================================
    // COMMON LIFT → CORRIDOR START
    // ==================================================

    private int addLiftBaseToTopCorridor(
            List<RouteMapView.RoutePoint> p,
            int order) {

        p.add(new RouteMapView.RoutePoint("Lift", order++, LIFT_X, LIFT_Y));
        p.add(new RouteMapView.RoutePoint("Lobby", order++, LOBBY_X, LOBBY_Y));
        p.add(new RouteMapView.RoutePoint("Main Corridor Lower", order++, MAIN_X, MAIN_LOWER_Y));
        p.add(new RouteMapView.RoutePoint("Main Corridor", order++, MAIN_X, MAIN_MIDDLE_Y));
        p.add(new RouteMapView.RoutePoint("Top Corridor", order++, MAIN_X, TOP_Y));
        return order;
    }


    // ==================================================
    // LIFT → I.T LECTURE ROOM
    // ==================================================

    private void addLiftToITLectureRoom(
            List<RouteMapView.RoutePoint> p) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("I.T Lecture Room Door", order++, 0.51, 0.35));
        p.add(new RouteMapView.RoutePoint("I.T Lecture Room", order, 0.58, 0.35));
    }


    // ==================================================
    // LIFT → SOFTWARE ENGINEERING LAB 2
    // ==================================================

    private void addLiftToSELab2(
            List<RouteMapView.RoutePoint> p) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("Right Corridor Top", order++, RIGHT_X, TOP_Y));
        p.add(new RouteMapView.RoutePoint("SE Lab 2 Door", order++, 0.79, 0.35));
        p.add(new RouteMapView.RoutePoint("Software Engineering Lab 2", order, 0.70, 0.35));
    }


    // ==================================================
    // LIFT → INFORMATION TECHNOLOGY LAB 2
    // ==================================================

    private void addLiftToITLab2(
            List<RouteMapView.RoutePoint> p) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("Right Corridor Top", order++, RIGHT_X, TOP_Y));
        p.add(new RouteMapView.RoutePoint("IT Lab 2 Door", order++, 0.79, 0.43));
        p.add(new RouteMapView.RoutePoint("Information Technology Lab 2", order, 0.70, 0.43));
    }


    // ==================================================
    // LIFT → RIGHT-SIDE ROOMS
    // ==================================================

    private void addLiftToRightSideRoom(
            List<RouteMapView.RoutePoint> p,
            String roomName,
            double doorX,
            double doorY,
            double roomX,
            double roomY) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("Right Corridor Top", order++, RIGHT_X, TOP_Y));
        p.add(new RouteMapView.RoutePoint("Right Corridor", order++, RIGHT_X, doorY));
        p.add(new RouteMapView.RoutePoint(roomName + " Door", order++, doorX, doorY));
        p.add(new RouteMapView.RoutePoint(roomName, order, roomX, roomY));
    }


    // ==================================================
    // LIFT → I.T OFFICE
    // ==================================================

    private void addLiftToITOffice(
            List<RouteMapView.RoutePoint> p) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("I.T Office Door", order++, 0.77, TOP_Y));
        p.add(new RouteMapView.RoutePoint("I.T Office", order, 0.73, 0.20));
    }


    // ==================================================
    // LIFT → OFFICE
    // ==================================================

    private void addLiftToOffice(
            List<RouteMapView.RoutePoint> p) {

        int order = addLiftBaseToTopCorridor(p, 1);

        p.add(new RouteMapView.RoutePoint("Right Corridor Top", order++, RIGHT_X, TOP_Y));
        p.add(new RouteMapView.RoutePoint("Office Door", order++, 0.84, TOP_Y));
        p.add(new RouteMapView.RoutePoint("Office", order, 0.91, 0.20));
    }


    // ==================================================
    // LIVE POSITION: Firebase route + confirmed BLE checkpoints + compass heading
    // ==================================================

    private void onRouteReady(List<RouteMapView.RoutePoint> points, String source) {
        // Firestore may finish loading after a BLE checkpoint was confirmed.
        // Preserve confirmed progress and keep completed route segments hidden.
        String verifiedReverseZone = lastReverseZone;
        String verifiedEndpoint = lastAnchor;
        activeRoute.clear();
        activeRoute.addAll(points);
        routeDataSource = source;
        if (isLevel4RoomToLift() && !verifiedReverseZone.isEmpty()) {
            routeProgress = "Lift".equals(verifiedReverseZone) ? 1.0 :
                    "First".equals(verifiedReverseZone) ? fractionAtCoordinate(.485, .28) :
                    "Turn".equals(verifiedReverseZone) ? fractionAtCoordinate(.82, .28) :
                    "Lab".equals(verifiedReverseZone) ? fractionAtCoordinate(.79, .50) : 0.0;
            displayRouteProgress("BLE " + verifiedReverseZone + " zone confirmed");
        } else if (!isLevel4RoomToLift() && !verifiedEndpoint.isEmpty() &&
                (verifiedEndpoint.equals(start) || verifiedEndpoint.equals(destination))) {
            routeProgress = verifiedEndpoint.equals(destination) ? 1.0 : 0.0;
            displayRouteProgress(verifiedEndpoint + " Beacon confirmed");
        } else {
            routeProgress = 0.0;
            routeMapView.setVisibleRouteStartFraction(0.0);
            if (!activeRoute.isEmpty()) {
                RouteMapView.RoutePoint first = activeRoute.get(0);
                routeMapView.setCurrentLocation("Route start (unconfirmed)", first.x, first.y);
            }
        }
        if (isLevel4RoomToLift() && lastReverseZone.isEmpty()) {
            showReverseStartGuidance();
        }
        refreshLocalizationStatus();
    }

    private void showReverseStartGuidance() {
        if (!isLevel4RoomToLift() || !lastReverseZone.isEmpty()) return;
        String instruction = NavigationI18n.level4ReverseStart(this, start);
        if (instruction == null) return;
        // No BLE signal at most classroom doors; do not call this a BLE fix.
        txtCurrentPosition.setText(AppLanguage.t(this, "Starting from") + " " + NavigationI18n.room(this,start)
                + " • " + AppLanguage.t(this, "awaiting BLE checkpoint"));
        if (pageActive && guidanceBanner != null) {
            guidanceBanner.show("reverse_depart_" + start,
                    NavigationI18n.reverseTitle(this, start), instruction);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        pageActive = true;
        if (isLevel4RoomToLift()) showReverseStartGuidance();
        if (sensorManager != null) {
            if (rotationSensor != null) {
                sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
            }
        }
        ensureBlePermissionsAndStart();
        startReverseCameraIfAllowed();
        updateHandler.removeCallbacks(signalTicker);
        updateHandler.post(signalTicker);
    }

    @Override protected void onPause() {
        pageActive = false;
        updateHandler.removeCallbacks(signalTicker);
        if (beaconScanner != null) beaconScanner.stop();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (guidanceBanner != null) guidanceBanner.dismiss();
        stopReverseCamera();
        super.onPause();
    }

    private void ensureBlePermissionsAndStart() {
        if (!pageActive) return;
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.BLUETOOTH_SCAN);
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                            != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            }
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (!missing.isEmpty()) {
            waitingForBlePermission = true;
            txtLocalizationStatus.setText(AppLanguage.t(this, "Please allow Nearby Devices and Location for BLE scanning"));
            ActivityCompat.requestPermissions(this, missing.toArray(new String[0]), 6101);
            return;
        }
        waitingForBlePermission = false;
        beaconScanner.start();
    }



    @Override public void onRequestPermissionsResult(int requestCode,
                                                     String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REVERSE_CAMERA_PERMISSION_REQUEST) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) startReverseCameraIfAllowed();
            else if (reverseCameraState != null) {
                reverseCameraState.setText(AppLanguage.t(this, "Camera permission denied • map and BLE remain available"));
            }
            return;
        }
        if (requestCode == 6101) {
            waitingForBlePermission = false;
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) granted = false;
            }
            if (granted) ensureBlePermissionsAndStart();
            else txtLocalizationStatus.setText(AppLanguage.t(this, "BLE permission denied; position is not verified"));
            // Camera preview is separate from BLE and may still work without BLE.
            startReverseCameraIfAllowed();
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        // Compass only; steps are NOT used to guess a location.
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] rotation = new float[9];
            float[] orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            SensorManager.getOrientation(rotation, orientation);
            float heading = (float) (Math.toDegrees(orientation[0]) + 360.0);
            heading = (heading + MAP_NORTH_OFFSET_DEGREES) % 360f;
            if (!headingInitialized) {
                smoothedHeading = heading;
                headingInitialized = true;
            } else {
                float delta = ((heading - smoothedHeading + 540f) % 360f) - 180f;
                smoothedHeading = (smoothedHeading + 0.20f * delta + 360f) % 360f;
            }
            routeMapView.setUserHeading(smoothedHeading);
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    @Override public void onSignal(String mac, double rssi, long seenAtElapsedMillis) {
        if (!pageActive) return;
        if (mac.equalsIgnoreCase(DualBeaconScanner.LAB_MAC)) {
            labRssi = rssi;
            labSeen = seenAtElapsedMillis;
        } else if (mac.equalsIgnoreCase(DualBeaconScanner.LIFT_MAC)) {
            liftRssi = rssi;
            liftSeen = seenAtElapsedMillis;
        } else if (mac.equalsIgnoreCase(DualBeaconScanner.FIRST_TURN_MAC)) {
            firstTurnRssi = rssi;
            firstTurnSeen = seenAtElapsedMillis;
        } else if (beaconScanner.isSecondTurn(mac)) {
            secondTurnRssi = rssi;
            secondTurnSeen = seenAtElapsedMillis;
        } else return;
        BeaconTrackingService.observeNavigationSignal(this, mac,
                (int) Math.round(rssi), seenAtElapsedMillis);
        // Route-aware reverse checkpoints for all ten Level 4 rooms -> Lift.
        if (isLevel4RoomToLift()) considerReverseCheckpoint(mac, seenAtElapsedMillis);
        else considerCheckpoint();
        refreshLocalizationStatus();
    }

    @Override public void onScanState(String status) {
        scannerState = status;
        if (pageActive) refreshLocalizationStatus();
    }

    /** Reverse routes use only the checkpoints physically on their path. */
    private void considerReverseCheckpoint(String mac, long seenAt) {
        long now = SystemClock.elapsedRealtime();
        List<String> expected = Level4LocalRoutes.reverseZones(start);
        boolean labFresh = expected.contains("Lab") && labRssi != null && now - labSeen < FRESH_SIGNAL_MS;
        boolean secondFresh = expected.contains("Turn") && secondTurnRssi != null && now - secondTurnSeen < FRESH_SIGNAL_MS;
        boolean firstFresh = expected.contains("First") && firstTurnRssi != null && now - firstTurnSeen < FRESH_SIGNAL_MS;
        boolean liftFresh = expected.contains("Lift") && liftRssi != null && now - liftSeen < FRESH_SIGNAL_MS;
        String zone = "";
        StableZone candidate = null;
        if (mac.equalsIgnoreCase(DualBeaconScanner.LAB_MAC) && labFresh && labRssi >= -65 &&
                (!secondFresh || labRssi >= secondTurnRssi + 6) &&
                (!firstFresh || labRssi >= firstTurnRssi + 6) &&
                (!liftFresh || labRssi >= liftRssi + 6)) {
            zone = "Lab"; candidate = reverseLabCandidate;
        } else if (beaconScanner.isSecondTurn(mac) && secondFresh && secondTurnRssi >= -70 &&
                (!labFresh || secondTurnRssi >= labRssi + 6) &&
                (!firstFresh || secondTurnRssi >= firstTurnRssi + 6) &&
                (!liftFresh || secondTurnRssi >= liftRssi + 6)) {
            zone = "Turn"; candidate = reverseTurnCandidate;
        } else if (mac.equalsIgnoreCase(DualBeaconScanner.FIRST_TURN_MAC) && firstFresh && firstTurnRssi >= -70 &&
                (!labFresh || firstTurnRssi >= labRssi + 6) &&
                (!secondFresh || firstTurnRssi >= secondTurnRssi + 6) &&
                (!liftFresh || firstTurnRssi >= liftRssi + 6)) {
            zone = "First"; candidate = reverseFirstCandidate;
        } else if (mac.equalsIgnoreCase(DualBeaconScanner.LIFT_MAC) && liftFresh && liftRssi >= -72 &&
                (!labFresh || liftRssi >= labRssi + 6) &&
                (!secondFresh || liftRssi >= secondTurnRssi + 6) &&
                (!firstFresh || liftRssi >= firstTurnRssi + 6)) {
            zone = "Lift"; candidate = reverseLiftCandidate;
        }
        if (candidate == null || activeRoute.size() < 2) return;
        candidate.add(seenAt);
        if (!candidate.stable()) return;
        int next = expected.indexOf(zone);
        int prev = expected.indexOf(lastReverseZone);
        if (next < 0 || next <= prev) return;
        // A genuinely confirmed later beacon may replace one that was missed.
        // Never move backward or claim an unconfirmed intermediate location.
        if (lastReverseSwitch > 0 && seenAt - lastReverseSwitch < 1500L) return;
        lastReverseZone = zone;
        lastReverseSwitch = seenAt;
        BeaconTrackingService.recordConfirmedNavigationBeacon(this, mac,
                (int) Math.round(rssiForReverseCheckpoint(zone)));
        routeProgress = "Lift".equals(zone) ? 1.0 :
                "First".equals(zone) ? fractionAtCoordinate(.485, .28) :
                "Turn".equals(zone) ? fractionAtCoordinate(.82, .28) :
                "Lab".equals(zone) ? fractionAtCoordinate(.79, .50) : 0.0;
        displayRouteProgress("BLE " + zone + " zone confirmed");
        // Use the same route-matched wording as the Level 4 forward directions.
        String instruction = NavigationI18n.level4Reverse(this, start, zone);
        if (instruction != null) {
            String checkpointId = "Lab".equals(zone) ? "B4"
                    : "Turn".equals(zone) ? "B3"
                      : "First".equals(zone) ? "B2" : "B1";
            String title = NavigationI18n.level4BeaconTitle(this, zone);
            guidanceBanner.show("reverse_" + start + "_" + checkpointId, title, instruction);
        }
    }

    private double rssiForReverseCheckpoint(String zone) {
        Double value = "Lab".equals(zone) ? labRssi
                : "Turn".equals(zone) ? secondTurnRssi
                  : "First".equals(zone) ? firstTurnRssi : liftRssi;
        return value == null ? -127.0 : value;
    }

    private double fractionAtCoordinate(double x, double y) {
        if (activeRoute.size() < 2) return 0;
        final double aspect = 1122.0 / 1402.0;
        double total = 0, best = 0, cumulative = 0, bestSq = Double.POSITIVE_INFINITY;
        for (int i = 1; i < activeRoute.size(); i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1), b = activeRoute.get(i);
            total += Math.hypot((b.x-a.x)*aspect, b.y-a.y);
        }
        if (total < 1e-8) return 0;
        for (int i = 1; i < activeRoute.size(); i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1), b = activeRoute.get(i);
            double vx = (b.x-a.x)*aspect, vy = b.y-a.y;
            double denom = vx*vx+vy*vy;
            double t = denom < 1e-10 ? 0 : Math.max(0,Math.min(1,
                    (((x-a.x)*aspect)*vx+(y-a.y)*vy)/denom));
            double sq = Math.pow((a.x+t*(b.x-a.x)-x)*aspect,2)+
                    Math.pow((a.y+t*(b.y-a.y)-y),2);
            if (sq < bestSq) { bestSq = sq; best = cumulative + Math.sqrt(denom)*t; }
            cumulative += Math.sqrt(denom);
        }
        return Math.min(1, Math.max(0, best/total));
    }



    private void considerCheckpoint() {
        final long now = SystemClock.elapsedRealtime();
        final boolean labActive = labRssi != null && now - labSeen < FRESH_SIGNAL_MS;
        final boolean liftActive = liftRssi != null && now - liftSeen < FRESH_SIGNAL_MS;
        // Only allow a known route endpoint to calibrate its matching beacon.
        final boolean labEndpoint = start.equals("Android Lab") || destination.equals("Android Lab");
        final boolean liftEndpoint = start.equals("Lift") || destination.equals("Lift");
        boolean labNear = labEndpoint && labActive && labRssi >= NEAR_BEACON_RSSI &&
                (!liftActive || !liftEndpoint || labRssi >= liftRssi + 10.0);
        boolean liftNear = liftEndpoint && liftActive && liftRssi >= NEAR_BEACON_RSSI &&
                (!labActive || !labEndpoint || liftRssi >= labRssi + 10.0);
        String near = labNear ? "Android Lab" : (liftNear ? "Lift" : "");
        if (near.isEmpty()) {
            candidateAnchor = "";
            candidateCount = 0;
            return;
        }
        if (!near.equals(candidateAnchor)) {
            candidateAnchor = near;
            candidateCount = 1;
        } else {
            candidateCount++;
        }
        if (candidateCount < REQUIRED_BEACON_SAMPLES || near.equals(lastAnchor) || activeRoute.isEmpty())
            return;
        // Confirmed checkpoint, but never treat noisy RSSI as precise intermediate coordinates.
        lastAnchor = near;
        // Do not bring already hidden route segments back if the starting
        // beacon remains audible after the destination was confirmed.
        if (routeProgress >= 1.0 && near.equals(start)) return;
        routeProgress = near.equals(start) ? 0.0 : 1.0;
        displayRouteProgress(near + " Beacon confirmed");
    }

    private void displayRouteProgress(String label) {
        if (activeRoute.isEmpty()) return;
        double widthRatio = 1122.0 / 1402.0; // Same ratio as level4_map.png.
        double length = 0.0;
        for (int i = 1; i < activeRoute.size(); i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1), b = activeRoute.get(i);
            length += Math.hypot((b.x - a.x) * widthRatio, b.y - a.y);
        }
        if (length <= 0.000001) return;
        routeProgress = Math.max(0.0, Math.min(1.0, routeProgress));
        routeMapView.setVisibleRouteStartFraction(routeProgress);
        double target = length * routeProgress;
        for (int i = 1; i < activeRoute.size(); i++) {
            RouteMapView.RoutePoint a = activeRoute.get(i - 1), b = activeRoute.get(i);
            double segment = Math.hypot((b.x - a.x) * widthRatio, b.y - a.y);
            if (target <= segment || i == activeRoute.size() - 1) {
                double t = segment < 0.000001 ? 0.0 : Math.min(1.0, target / segment);
                routeMapView.setCurrentLocation(label, a.x + (b.x - a.x) * t,
                        a.y + (b.y - a.y) * t);
                txtCurrentPosition.setText(AppLanguage.t(this, String.format(Locale.getDefault(),
                        "📍 %s · approx. %.0f%% of route", label, routeProgress * 100)));
                return;
            }
            target -= segment;
        }
    }

    private void refreshLocalizationStatus() {
        if (txtLocalizationStatus == null) return;
        if (liftQrVerified) {
            txtLocalizationStatus.setText(AppLanguage.t(this, "✓ Stampin Level 4 Lift QR verified · Destination reached"));
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean lab = labRssi != null && now - labSeen < FRESH_SIGNAL_MS;
        boolean lift = liftRssi != null && now - liftSeen < FRESH_SIGNAL_MS;
        String labText = lab ? String.format(Locale.US, "%.0f dBm", labRssi) : "--";
        String liftText = lift ? String.format(Locale.US, "%.0f dBm", liftRssi) : "--";
        boolean turn = secondTurnRssi != null && now - secondTurnSeen < FRESH_SIGNAL_MS;
        boolean first = firstTurnRssi != null && now - firstTurnSeen < FRESH_SIGNAL_MS;
        String turnText = turn ? String.format(Locale.US, "%.0f dBm", secondTurnRssi) : "--";
        String firstText = first ? String.format(Locale.US, "%.0f dBm", firstTurnRssi) : "--";
        txtLocalizationStatus.setText(AppLanguage.t(this, routeDataSource + " · " + scannerState +
                "\nB4 Lab: " + labText + "  B3 Second: " + turnText +
                "  B2 First: " + firstText + "  B1 Lift: " + liftText +
                "\nBLE checkpoints only. Blue marker stays at the last confirmed zone."));
    }

}