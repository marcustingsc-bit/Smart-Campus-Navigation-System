package com.example.smartcampusnavigation;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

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
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Level 4: BLE-only checkpoint progress, with remaining-route trimming.
 * The blue position stays at the last CONFIRMED BLE zone. There is no step estimate.
 * A beacon identifies a known zone, not a precise indoor XY coordinate.
 * Two stair exits still require manual selection (no separate stair beacons).
 */
public class Level4NavigationActivity extends LanguageActivity
        implements SensorEventListener, DualBeaconScanner.Listener {

    private static final int REQUEST_PERMISSIONS = 8402;
    private static final double MAP_ASPECT = 1101.0 / 1408.0;
    private static final float MAP_NORTH_OFFSET_DEGREES = 0f;
    private static final long SIGNAL_FRESH_MS = 3500L; // Ignore fading signals sooner
    private static final long CHECKPOINT_DWELL_MS = 850L; // >=2 consistent packets across time
    private static final int NEAR_SAMPLES_NEEDED = 2; // faster stable checkpoint confirmation
    // Field-tuning starting thresholds, NOT reliable distance measurements.
    private static final double LIFT_NEAR_RSSI_DBM = -72.0;
    private static final double FIRST_NEAR_RSSI_DBM = -70.0;
    // B3 only: two distinct BLE advertisements within 3 seconds; no 850ms dwell
    // and no 6dB dominance requirement. A weak RSSI floor limits distant triggers.
    private static final double B3_MIN_VALID_RSSI_DBM = -85.0;
    private static final double LAB_NEAR_RSSI_DBM = -65.0;
    private static final double DOMINANCE_DB = 6.0; // tolerate minor overlap but keep dominance validation
    // Avoid corrections from short RSSI spikes or a beacon lingering behind a wall.
    private static final long ZONE_SWITCH_COOLDOWN_MS = 1500L;
    // Only true when this beacon is actually placed near the Stampin Android Lab.
    private static final boolean STAMPIN_LAB_BEACON_INSTALLED_HERE = true;

    private PreviewView cameraPreview;
    private RouteMapView mapView;
    private TextView txtRoute, txtPosition, txtArrow, txtCameraHint, txtTracking, txtInstruction;
    private Button btnFinish;
    private TextView txtAutoBleStatus;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private String progressSource = "Awaiting confirmed BLE checkpoint";
    private boolean headingReady;
    private float headingDegrees;
    private boolean cameraRequested;
    // Same camera collapse/expand control for every Level 4 Lift -> room route.
    private static final String STATE_FORWARD_CAMERA_VISIBLE = "l4_forward_camera_visible";
    private boolean forwardCameraVisible = true;
    private ViewGroup forwardCameraHost;
    private Button forwardCameraToggle;
    private int forwardCameraArrowVisibility = View.VISIBLE;
    private ProcessCameraProvider forwardCameraProvider;
    private TextView forwardCameraState;
    private FrameLayout forwardCameraPanel;
    private FrameLayout forwardGuidanceSlot;
    private ZoomableNavigationMap forwardZoomMap;

    private DualBeaconScanner beaconScanner;
    private BleGuidanceBanner guidanceBanner;
    private Double labRssi, liftRssi, firstTurnRssi, secondTurnRssi;
    private long labLastSeen, liftLastSeen, firstTurnLastSeen, secondTurnLastSeen;
    private boolean labCheckpoint, liftCheckpoint, firstTurnCheckpoint, secondTurnCheckpoint;
    private static final class BeaconCandidate {
        private int samples;
        private long firstAt, lastAt;
        void reset() { samples = 0; firstAt = 0L; lastAt = 0L; }
        void receive(long at) {
            if (samples == 0 || at <= lastAt || at - lastAt > 3000L) {
                reset();
                firstAt = at;
            }
            samples++;
            lastAt = at;
        }
        boolean isStable() {
            return samples >= NEAR_SAMPLES_NEEDED &&
                    lastAt - firstAt >= CHECKPOINT_DWELL_MS;
        }
    }
    // Separate candidates prevent interleaved Lift / Turn / Lab broadcasts
    // from constantly resetting one another's confirmation streak.
    private final BeaconCandidate liftCandidate = new BeaconCandidate();
    private final BeaconCandidate firstCandidate = new BeaconCandidate();
    private final BeaconCandidate turnCandidate = new BeaconCandidate();
    private final BeaconCandidate labCandidate = new BeaconCandidate();
    private String lastBleAnchorZone = "";
    private long lastBleCalibrationAt;
    private String latestBleCorrection = "";
    private String scanState = "BLE starting";
    private long lastSignalStatusUiAt; // throttle nonessential labels; checkpoints redraw immediately
    private boolean arrived;
    private boolean qrScanning;
    private boolean qrVerified;
    private boolean active;
    private boolean viaStairs;
    private boolean firestoreRoute;
    private String startingPoint;
    private String destinationRoom = Level4LocalRoutes.ANDROID_LAB;
    private boolean editingToiletRoute;
    private final List<RouteMapView.RoutePoint> toiletDraft = new ArrayList<>();
    private String stairExit = "UPPER";
    private double progress;
    private int routeRequestVersion;
    private final List<RouteMapView.RoutePoint> route = new ArrayList<>();

    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private final Runnable statusTick = new Runnable() {
        @Override public void run() {
            if (!active) return;
            updateTracking();
            if (!bleCheckPending) updateBleFeedback();
            statusHandler.postDelayed(this, 800L);
        }
    };
    private final Handler bleCheckHandler = new Handler(Looper.getMainLooper());
    private boolean autoBleCheckRequested, autoBleCheckFinished, bleCheckPending;
    private final Runnable bleCheckResult = () -> {
        bleCheckPending = false;
        if (active && !isFinishing()) {
            autoBleCheckFinished = true;
            showBleProximityResult();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_level4_navigation);
        cameraPreview = findViewById(R.id.level4CameraPreview);
        mapView = findViewById(R.id.level4MapView);
        txtRoute = findViewById(R.id.txtLevel4Route);
        txtPosition = findViewById(R.id.txtLevel4Current);
        txtArrow = findViewById(R.id.txtLevel4ArArrow);
        txtCameraHint = findViewById(R.id.txtLevel4ArMessage);
        txtTracking = findViewById(R.id.txtLevel4Tracking);
        txtInstruction = findViewById(R.id.txtLevel4Instruction);
        btnFinish = findViewById(R.id.btnFinishLevel4);
        txtAutoBleStatus = findViewById(R.id.txtAutoBleStatus);
        if (savedInstanceState != null) {
            forwardCameraVisible = savedInstanceState.getBoolean(
                    STATE_FORWARD_CAMERA_VISIBLE, true);
        }
        installForwardScreenshotLayout();

        viaStairs = getIntent().getBooleanExtra("viaStairs", false);
        String requestedDestination = getIntent().getStringExtra("destination");
        String normalizedDestination = Level4LocalRoutes.canonicalName(requestedDestination);
        if (Level4LocalRoutes.supports(normalizedDestination)) {
            destinationRoom = normalizedDestination;
        }
        // This first release covers Lift -> rooms. The original staircase ->
        // Android Lab demonstrator remains unchanged for compatibility.
        if (viaStairs && !Level4LocalRoutes.ANDROID_LAB.equals(destinationRoom)) {
            viaStairs = false;
        }
        autoBleCheckRequested = getIntent().getBooleanExtra("autoBleScanOnEntry", false);
        txtAutoBleStatus.setText(AppLanguage.t(this, autoBleCheckRequested
                ? "BLE scanning will start automatically on Level 4."
                : "BLE checkpoints along selected route • " + destinationRoom));
        // Long-press BLE status to enter B3 MAC. Retains a clean main UI.
        txtAutoBleStatus.setOnLongClickListener(v -> { showB3Configuration(); return true; });
        String requestedExit = getIntent().getStringExtra("stairExit");
        stairExit = "MIDDLE".equalsIgnoreCase(requestedExit) ? "MIDDLE" : "UPPER";
        startingPoint = viaStairs ? staircaseName() : "Lift";
        txtRoute.setText(NavigationI18n.level4Route(this, startingPoint, destinationRoom));
        txtPosition.setText(NavigationI18n.room(this, "Starting near") + " " + NavigationI18n.room(this, startingPoint)
                + " • " + AppLanguage.t(this, "waiting for BLE checkpoint"));
        txtInstruction.setText(AppLanguage.t(this, "Follow the red route. Each confirmed BLE checkpoint hides the part already passed."));
        txtArrow.setText(AppLanguage.t(this, "↑"));
        mapView.setFloorPlanResource(R.drawable.level4_map);
        mapView.setShowHeadingArrow(true);
        // The route renderer measures segments using THIS view's width and height.
        // Recompute the visible-route cut once Android has measured the view,
        // and whenever its size changes (e.g. after rotation). Otherwise B2's
        // blue arrow can be at the corner while the red line begins further right.
        mapView.addOnLayoutChangeListener((v, left, top, right, bottom,
                                           oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft ||
                    bottom - top != oldBottom - oldTop) {
                if (route.size() >= 2) {
                    progress = checkpointProgress(lastBleAnchorZone);
                    updateGuidance();
                }
            }
        });
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        beaconScanner = new DualBeaconScanner(this, this);
        guidanceBanner = new BleGuidanceBanner(this);
        guidanceBanner.setPreferredSlot(forwardGuidanceSlot);
        if (isToiletRoute()) {
            btnFinish.setText(AppLanguage.t(this, "SCAN TOILET QR TO CONFIRM"));
            btnFinish.setOnClickListener(v -> {
                if (editingToiletRoute) saveToiletDraft();
                else if (!Level4LocalRoutes.isToiletRouteConfigured(this)) promptToiletSetup();
                else startClassroomQrScan();
            });
            btnFinish.setOnLongClickListener(v -> {
                if (!editingToiletRoute) return false;
                if (toiletDraft.size() > 1) {
                    toiletDraft.remove(toiletDraft.size() - 1);
                    previewToiletDraft();
                }
                return true;
            });
            mapView.setOnLongClickListener(v -> {
                if (editingToiletRoute) return false;
                new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Recalibrate Toilet route"))
                        .setMessage(AppLanguage.t(this, "The app already has a fixed Lift ↔ Toilet route based on "
                                + "the red-marked map. Only recalibrate if a real-world "
                                + "walk confirms that its corridor turns or doorway are wrong. "
                                + "A custom route is saved on THIS phone only."))
                        .setNegativeButton(AppLanguage.t(this, "Cancel"), null)
                        .setPositiveButton(AppLanguage.t(this, "Draw route"), (d, w) -> beginToiletSetup())
                        .show();
                return true;
            });
        } else {
            btnFinish.setText(AppLanguage.t(this, "SCAN CLASSROOM QR TO CONFIRM"));
            btnFinish.setOnClickListener(v -> startClassroomQrScan());
        }
        // Load the fixed local Toilet door route from the red-marked Level 4 plan.
        // A user's optional custom calibration overrides it. NEVER use Firestore.
        setRoute(isToiletRoute() ? Level4LocalRoutes.loadToiletRoute(this)
                : isAndroidLabRoute() ? buildDemoRoute()
                  : Level4LocalRoutes.fromLift(destinationRoom), false);
        if (isToiletRoute() && route.isEmpty()) {
            btnFinish.setText(AppLanguage.t(this, "SCAN TOILET QR TO CONFIRM"));
            txtInstruction.setText(AppLanguage.t(this, "Toilet route unavailable. Check that the Level 4 map "
                    + "and local route data match."));
        } else if (isToiletRoute()) {
            txtInstruction.setText(AppLanguage.t(this, "Follow the original B1 Lift to B2 First Turn "
                    + "route. At B2, go RIGHT along the upper corridor, then UP at "
                    + "the Toilet doorway. Scan the Toilet QR at the door."));
        }
        loadRouteFromFirestore();
    }

    private boolean isAndroidLabRoute() {
        return Level4LocalRoutes.ANDROID_LAB.equals(destinationRoom);
    }

    private boolean isToiletRoute() {
        return Level4LocalRoutes.TOILET.equals(destinationRoom);
    }

    private void promptToiletSetup() {
        if (!isToiletRoute() || isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Toilet route — local setup"))
                .setMessage(AppLanguage.t(this, "The fixed Toilet route is ready. You only need this editor "
                        + "if the map doorway needs recalibration after a real-world check. "
                        + "Tap corridor turns in walking order and the door LAST. "
                        + "Custom points are saved only on this phone; never to Firebase."))
                .setNegativeButton(AppLanguage.t(this, "Not now"), null)
                .setPositiveButton(AppLanguage.t(this, "Mark route"), (d, w) -> beginToiletSetup())
                .show();
    }

    private void beginToiletSetup() {
        if (!isToiletRoute()) return;
        editingToiletRoute = true;
        arrived = false;
        toiletDraft.clear();
        toiletDraft.addAll(Level4LocalRoutes.newToiletDraft());
        btnFinish.setText(AppLanguage.t(this, "SAVE TOILET ROUTE"));
        txtInstruction.setText(AppLanguage.t(this, "Tap the corridor turns in order, then the actual Toilet "
                + "door last. Long-press SAVE to undo a point."));
        mapView.setOnTouchListener((view, event) -> {
            if (!editingToiletRoute) return false;
            if (event.getAction() != MotionEvent.ACTION_UP) return true;
            if (view.getWidth() == 0 || view.getHeight() == 0) return true;
            double x = event.getX() / view.getWidth();
            double y = event.getY() / view.getHeight();
            if (!Level4LocalRoutes.addToiletCorner(toiletDraft, x, y)) {
                android.widget.Toast.makeText(this,AppLanguage.t(this, "Tap the next horizontal/vertical corridor corner, not diagonally."),
                        android.widget.Toast.LENGTH_SHORT).show();
            } else {
                previewToiletDraft();
            }
            return true;
        });
        previewToiletDraft();
    }

    private void previewToiletDraft() {
        setRoute(new ArrayList<>(toiletDraft), false);
        txtInstruction.setText(AppLanguage.t(this, "Local Toilet route editor: " + (toiletDraft.size() - 1)
                + " points after Lift. Last point must be the Toilet doorway. "
                + "Tap SAVE or long-press SAVE to undo."));
    }

    private void saveToiletDraft() {
        if (toiletDraft.size() < 3) {
            android.widget.Toast.makeText(this,AppLanguage.t(this, "Mark at least one corridor turn and the Toilet doorway."),
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Save local Toilet route?"))
                .setMessage(AppLanguage.t(this, "Is the LAST marked point exactly at the Toilet door, and "
                        + "are all segments inside real corridors (no walls)?"))
                .setNegativeButton(AppLanguage.t(this, "Keep editing"), null)
                .setPositiveButton(AppLanguage.t(this, "Save on this phone"), (d, w) -> {
                    if (!Level4LocalRoutes.saveToiletRoute(this, toiletDraft)) {
                        android.widget.Toast.makeText(this,AppLanguage.t(this, "Could not save route. Check that each segment is straight."),
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    editingToiletRoute = false;
                    mapView.setOnTouchListener(null);
                    btnFinish.setText(AppLanguage.t(this, "SCAN TOILET QR TO CONFIRM"));
                    setRoute(Level4LocalRoutes.loadToiletRoute(this), false);
                    txtInstruction.setText(AppLanguage.t(this, "Custom Toilet route saved on this phone. "
                            + "Follow its red path to the Toilet doorway and check the sign."));
                    txtAutoBleStatus.setText(AppLanguage.t(this, "Custom Toilet route saved locally • no Firebase"));
                }).show();
    }

    /**
     * Firestore-first for each verified Lift → room route.
     * Keep the local route visible during network loads and on failure.
     * Legacy Android Lab (Lab → Lift) data is used ONLY when the new route
     * does not exist; never accidentally reverse a new forward route.
     */
    private void loadRouteFromFirestore() {
        if (isToiletRoute()) return; // Toilet route NEVER touches Firebase.
        final int request = ++routeRequestVersion;
        // Keep the corrected local doorway geometry visible when older
        // Firestore documents still contain the previous door coordinates.
        // Other classrooms continue to fetch their usual Firestore routes.
        if (!viaStairs && (Level4LocalRoutes.OFFICE.equals(destinationRoom)
                || Level4LocalRoutes.hasUpdatedDoorway(destinationRoom))) {
            return;
        }
        if (viaStairs) {
            String stairId = "MIDDLE".equals(stairExit)
                    ? "level4_stairs_middle_to_android_lab"
                    : "level4_stairs_upper_to_android_lab";
            fetchFirestoreRoute(stairId, false, request, false);
        } else {
            String id = FirestoreSync.routeId(4, destinationRoom);
            fetchFirestoreRoute(id, false, request, isAndroidLabRoute());
        }
    }

    private void fetchFirestoreRoute(String id, boolean reverse,
                                     int request, boolean fallbackToLegacyAndroid) {
        FirebaseFirestore.getInstance().collection("routes")
                .document(id).collection("routePoints").orderBy("order")
                .get().addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed() || arrived ||
                            request != routeRequestVersion) return;
                    List<RouteMapView.RoutePoint> fetched = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Number order = (Number) doc.get("order");
                        Number x = (Number) doc.get("x");
                        Number y = (Number) doc.get("y");
                        if (order == null || x == null || y == null) continue;
                        double px = x.doubleValue(), py = y.doubleValue();
                        if (!Double.isFinite(px) || !Double.isFinite(py) ||
                                px < 0 || px > 1 || py < 0 || py > 1) continue;
                        String name = doc.getString("name");
                        fetched.add(new RouteMapView.RoutePoint(
                                name == null ? "Waypoint" : name,
                                order.intValue(), px, py));
                    }
                    if (fetched.size() >= 2) {
                        if (reverse) Collections.reverse(fetched);
                        setRoute(fetched, true);
                    } else if (fallbackToLegacyAndroid) {
                        fetchFirestoreRoute("android_lab_to_lift", true, request, false);
                    } else {
                        // Local route stays visible (never replace it with an empty map).
                        updateTracking();
                    }
                }).addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed() || request != routeRequestVersion) return;
                    if (fallbackToLegacyAndroid) {
                        fetchFirestoreRoute("android_lab_to_lift", true, request, false);
                    } else {
                        updateTracking();
                    }
                });
    }

    private void setRoute(List<RouteMapView.RoutePoint> points, boolean fromFirebase) {
        route.clear();
        route.addAll(points);
        firestoreRoute = fromFirebase;
        // Firestore may load AFTER a BLE checkpoint; never lose the confirmed
        // stage or bring previously travelled segments back onto the map.
        progress = checkpointProgress(lastBleAnchorZone);
        mapView.setRoutePoints(route);
        updateGuidance();
    }

    private List<RouteMapView.RoutePoint> buildDemoRoute() {
        List<RouteMapView.RoutePoint> result = new ArrayList<>();
        if (viaStairs) {
            // TWO blue-marked stair locations in the screenshot. These are
            // approximate until surveyed at the real Level 4 stair doors.
            if ("MIDDLE".equals(stairExit)) {
                addPoint(result, "Middle Staircase Exit (verify)", 0.47, 0.50);
                addPoint(result, "Middle Corridor", 0.485, 0.50);
                addPoint(result, "North Corridor", 0.485, 0.28);
            } else {
                addPoint(result, "Upper Staircase Exit (verify)", 0.47, 0.225);
                addPoint(result, "Upper Stair Lobby", 0.485, 0.225);
                addPoint(result, "North Corridor", 0.485, 0.28);
            }
            addPoint(result, "Top Corridor East", 0.65, 0.28);
            addPoint(result, "Right Corridor", 0.82, 0.28);
        } else {
            // Reverse of the original Android Lab → Lift demo path.
            addPoint(result, "Lift", 0.53, 0.69);
            addPoint(result, "Lobby", 0.50, 0.69);
            addPoint(result, "Main Corridor Lower", 0.485, 0.66);
            addPoint(result, "Main Corridor Middle", 0.485, 0.52);
            addPoint(result, "Top Corridor", 0.485, 0.28);
            addPoint(result, "Top Corridor East", 0.65, 0.28);
            addPoint(result, "Right Corridor", 0.82, 0.28);
        }
        addPoint(result, "Right Corridor to Android Lab", 0.82, 0.50);
        addPoint(result, "Android Lab Door", 0.79, 0.50);
        addPoint(result, "Android Lab", 0.73, 0.50);
        return result;
    }

    private static void addPoint(List<RouteMapView.RoutePoint> list,
                                 String name, double x, double y) {
        list.add(new RouteMapView.RoutePoint(name, list.size() + 1, x, y));
    }


    // Find the surveyed turn as a waypoint on whichever route was loaded.
    private int findAnchor(int from, String name, double x, double y) {
        if (from < 0) return -1;
        int nearest = -1;
        double nearestDistance = 0.020;
        for (int i = from; i < route.size(); i++) {
            RouteMapView.RoutePoint p = route.get(i);
            double d = Math.hypot(p.x - x, p.y - y);
            if (p.name != null && name.equalsIgnoreCase(p.name.trim()) && d <= .08) return i;
            if (d <= nearestDistance) { nearestDistance = d; nearest = i; }
        }
        return nearest;
    }

    private double distanceTo(int index) {
        double distance = 0;
        for (int i = 0; i < index; i++) distance += segmentLength(i);
        return distance;
    }









    /** Route-specific BLE guidance; only checkpoints on this route produce prompts. */
    private void showLiftToLabCheckpointGuidance(String zone) {
        if (guidanceBanner == null) return;
        String next = NavigationI18n.level4Forward(this, destinationRoom, zone);
        if (next == null) return;
        String title = NavigationI18n.level4BeaconTitle(this, zone);
        guidanceBanner.show("l4_" + destinationRoom + "_" + zone, title, next);
    }

    private boolean checkpointBelongsToRoute(String zone) {
        switch (zone) {
            case "Lift": return true;
            case "First": return Level4LocalRoutes.passesFirstTurn(destinationRoom);
            case "Turn": return Level4LocalRoutes.passesSecondTurn(destinationRoom);
            case "Lab": return Level4LocalRoutes.passesLabBeacon(destinationRoom);
            default: return false;
        }
    }

    // Coordinates are approximate floorplan BLE anchors, not measured BLE XY.
    private double checkpointProgress(String zone) {
        if (!checkpointBelongsToRoute(zone)) return 0.0;
        if ("First".equals(zone)) return fractionAtCoordinate(.485, .28);
        if ("Turn".equals(zone)) return fractionAtCoordinate(.82, .28);
        // Only the Android Lab route has a B4; QR confirms actual arrival.
        if ("Lab".equals(zone)) return fractionAtCoordinate(.82, .50);
        return 0.0;
    }

    private void showB3Configuration() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(AppLanguage.t(this, "02:00:00:00:0A:09"));
        input.setText(DualBeaconScanner.getSecondTurnMac(this));
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "B3 · Second Turn MAC"))
                .setMessage(AppLanguage.t(this, "Enter the MAC shown by FeasyBeacon or nRF Connect for device #3. " +
                        "Make sure the new teardrop is the one broadcasting this address."))
                .setView(input)
                .setNegativeButton(AppLanguage.t(this, "Cancel"), null)
                .setPositiveButton(AppLanguage.t(this, "Save & rescan"), (dialog, which) -> {
                    boolean ok = DualBeaconScanner.configureSecondTurnMac(this,
                            input.getText().toString());
                    if (ok) {
                        secondTurnRssi = null;
                        secondTurnLastSeen = 0L;
                        turnCandidate.reset();
                        beaconScanner.stop();
                        if (active && hasBlePermissions()) beaconScanner.start();
                        txtAutoBleStatus.setText(AppLanguage.t(this, "B3 saved · BLE scanner restarted"));
                    } else {
                        txtAutoBleStatus.setText(AppLanguage.t(this, "Invalid or duplicate B3 MAC. Hold here to retry."));
                    }
                }).show();
    }

    /**
     * RouteMapView trims the red polyline using sqrt((dx * viewWidth)^2 +
     * (dy * viewHeight)^2). The Activity MUST use the same aspect ratio when
     * calculating the BLE checkpoint fraction, or the drawn route is clipped
     * too far after B2 (the missing red section in the screenshot).
     */
    private double routeRenderAspect() {
        int w = mapView == null ? 0 : mapView.getWidth();
        int h = mapView == null ? 0 : mapView.getHeight();
        return w > 0 && h > 0 ? (double) w / h : MAP_ASPECT;
    }

    private double fractionAtCoordinate(double x, double y) {
        if (route.size() < 2) return 0.0;
        final double aspect = routeRenderAspect();
        double total = distanceTo(route.size() - 1);
        if (total < 1e-8) return 0.0;
        double covered = 0, best = 0, nearestSq = Double.POSITIVE_INFINITY;
        for (int i = 1; i < route.size(); i++) {
            RouteMapView.RoutePoint a = route.get(i - 1), b = route.get(i);
            double vx = (b.x - a.x) * aspect, vy = b.y - a.y;
            double lenSq = vx * vx + vy * vy;
            double t = lenSq < 1e-10 ? 0 : Math.max(0, Math.min(1,
                    (((x - a.x) * aspect) * vx + (y - a.y) * vy) / lenSq));
            double dx = (a.x + (b.x-a.x)*t - x) * aspect;
            double dy = a.y + (b.y-a.y)*t - y;
            double sq = dx * dx + dy * dy;
            if (sq < nearestSq) {
                nearestSq = sq;
                best = covered + Math.sqrt(lenSq) * t;
            }
            covered += Math.sqrt(lenSq);
        }
        return Math.max(0, Math.min(1, best / total));
    }

    private void updateGuidance() {
        if (route.size() < 2) return;
        double length = distanceTo(route.size() - 1);
        if (length < 1e-8) return;
        progress = Math.max(0, Math.min(1, progress));
        double remaining = length * progress;
        int segment = 0;
        double fraction = 0.0;
        for (int i = 0; i < route.size() - 1; i++) {
            double size = segmentLength(i);
            if ((size > 1e-8 && remaining < size - 1e-9) || i == route.size() - 2) {
                segment = i;
                fraction = size > 1e-8 ? Math.max(0, Math.min(1, remaining / size)) : 1;
                break;
            }
            remaining -= size;
        }
        RouteMapView.RoutePoint a = route.get(segment), b = route.get(segment + 1);
        mapView.setVisibleRouteStartFraction(progress);
        mapView.setCurrentLocation(progressSource,
                a.x + (b.x - a.x) * fraction,
                a.y + (b.y - a.y) * fraction);
        mapView.setUserHeading(headingDegrees - MAP_NORTH_OFFSET_DEGREES);
        mapView.postInvalidateOnAnimation();
        float bearing = wrap360((float) Math.toDegrees(Math.atan2(
                (b.x - a.x) * routeRenderAspect(), -(b.y - a.y))));
        float targetHeading = wrap360(bearing + MAP_NORTH_OFFSET_DEGREES);
        txtArrow.setRotation(headingReady ? angleDifference(targetHeading, headingDegrees) : 0f);
        txtArrow.setText(AppLanguage.t(this, arrived ? "✓" : "↑"));
        if (arrived) txtArrow.setRotation(0f);
        if (arrived) {
            txtPosition.setText(AppLanguage.t(this, isToiletRoute()
                    ? "QR verified • Toilet, Level 4"
                    : "QR verified • " + destinationRoom + ", Level 4"));
            txtCameraHint.setText(AppLanguage.t(this, "Navigation complete"));
            txtInstruction.setText(AppLanguage.t(this, "Navigation complete"));
            btnFinish.setText(AppLanguage.t(this, "END NAVIGATION"));
        } else if ("Lab".equals(lastBleAnchorZone) && isAndroidLabRoute()) {
            txtPosition.setText(AppLanguage.t(this, "Android Lab BLE checkpoint confirmed (approximate)"));
            txtCameraHint.setText(AppLanguage.t(this, "Confirm the Android Lab door"));
            txtInstruction.setText(NavigationI18n.level4Forward(this, destinationRoom, "Lab"));
        } else if ("Turn".equals(lastBleAnchorZone)) {
            txtPosition.setText(AppLanguage.t(this, "B3 Second Turn BLE checkpoint confirmed"));
            txtCameraHint.setText(AppLanguage.t(this, "Next:") + " " + NavigationI18n.room(this, destinationRoom) + " " + AppLanguage.t(this, "doorway"));
            txtInstruction.setText(NavigationI18n.level4Forward(this, destinationRoom, "Turn"));
        } else if ("First".equals(lastBleAnchorZone)) {
            txtPosition.setText(AppLanguage.t(this, "B2 First Turn BLE checkpoint confirmed"));
            txtCameraHint.setText(AppLanguage.t(this, "Next: " + (Level4LocalRoutes.passesSecondTurn(destinationRoom)
                    ? "B3 Second Turn" : destinationRoom + " doorway")));
            txtInstruction.setText(NavigationI18n.level4Forward(this, destinationRoom, "First"));
        } else if ("Lift".equals(lastBleAnchorZone)) {
            txtPosition.setText(AppLanguage.t(this, "B1 Lift BLE checkpoint confirmed"));
            txtCameraHint.setText(AppLanguage.t(this, "Next: " + (Level4LocalRoutes.passesFirstTurn(destinationRoom)
                    ? "B2 First Turn" : destinationRoom + " doorway")));
            txtInstruction.setText(NavigationI18n.level4Forward(this, destinationRoom, "Lift"));
        } else {
            txtPosition.setText(AppLanguage.t(this, "BLE checkpoint not confirmed • starting from Lift"));
            txtCameraHint.setText(AppLanguage.t(this, "Follow the red route toward") + " " + NavigationI18n.room(this, destinationRoom));
            txtInstruction.setText(AppLanguage.t(this, isToiletRoute()
                    ? "Follow the original B1-to-B2 corridor, turn RIGHT at B2, "
                      + "then turn UP to the Toilet doorway. BLE confirms zones, "
                      + "not the exact doorway; scan the Toilet QR at the door."
                    : "Blue marker advances only at relevant BLE checkpoints; "
                      + "confirm arrival with classroom QR."));
        }
        updateTracking();
    }

    private double segmentLength(int index) {
        RouteMapView.RoutePoint a = route.get(index);
        RouteMapView.RoutePoint b = route.get(index + 1);
        return Math.hypot((b.x - a.x) * routeRenderAspect(), (b.y - a.y));
    }

    private static float wrap360(float v) {
        float wrapped = v % 360f;
        return wrapped < 0 ? wrapped + 360f : wrapped;
    }

    private static float angleDifference(float target, float current) {
        float delta = wrap360(target - current);
        return delta > 180f ? delta - 360f : delta;
    }

    private void updateTracking() {
        if (txtTracking == null) return;
        String source = firestoreRoute ? "FIRESTORE Level 4 route"
                : "LOCAL Level 4 fallback route";
        String signal = String.format(Locale.US,
                "B1 %s • B2 %s • B3 %s • B4 %s",
                fresh(liftLastSeen) && liftRssi != null ? String.format(Locale.US, "%.0f", liftRssi) : "--",
                fresh(firstTurnLastSeen) && firstTurnRssi != null ? String.format(Locale.US, "%.0f", firstTurnRssi) : "--",
                fresh(secondTurnLastSeen) && secondTurnRssi != null ? String.format(Locale.US, "%.0f", secondTurnRssi) : "--",
                fresh(labLastSeen) && labRssi != null ? String.format(Locale.US, "%.0f", labRssi) : "--");
        txtTracking.setText(AppLanguage.t(this, source + " • BLE CHECKPOINT ONLY" +
                "\n" + scanState + " • " + signal +
                "\nLast confirmed: " + (lastBleAnchorZone.isEmpty() ? "none" : lastBleAnchorZone) +
                "\n" + (beaconScanner == null ? "Waiting for scanner" : beaconScanner.getDiagnostics()) +
                "\nNo step tracking. Previously visited route is removed after a confirmed checkpoint."));
    }

    private boolean fresh(long time) {
        return time > 0 && SystemClock.elapsedRealtime() - time < SIGNAL_FRESH_MS;
    }

    private String staircaseName() {
        return "MIDDLE".equals(stairExit) ? "Middle Staircase" : "Upper Staircase";
    }

    private void maybeStartAutoBleCheck() {
        if (!active || !autoBleCheckRequested || autoBleCheckFinished || bleCheckPending) return;
        if (!hasBlePermissions()) {
            txtAutoBleStatus.setText(AppLanguage.t(this, "Automatic BLE check: allow Nearby Devices and precise Location."));
            return;
        }
        if (beaconScanner != null) beaconScanner.start();
        bleCheckPending = true;
        txtAutoBleStatus.setText(AppLanguage.t(this, "Automatic BLE scan in progress... (~3.5 seconds)"));
        bleCheckHandler.removeCallbacks(bleCheckResult);
        bleCheckHandler.postDelayed(bleCheckResult, 3500L);
    }

    private boolean hasBlePermissions() {
        return granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
                (Build.VERSION.SDK_INT < 31 ||
                        (granted(Manifest.permission.BLUETOOTH_SCAN) &&
                                granted(Manifest.permission.BLUETOOTH_CONNECT)));
    }

    /**
     * Never interrupt walking with the old automatic "BLE location check"
     * popup. Confirmed checkpoints update the existing route and status.
     * No detection is not a failure and does not require user dismissal.
     */
    private void showBleProximityResult() {
        String en, zh, ms;
        if (labCheckpoint) {
            en = "B4 Android Lab beacon confirmed.";
            zh = "已确认 B4 Android 实验室信标。";
            ms = "Beacon B4 Makmal Android disahkan.";
        } else if (secondTurnCheckpoint) {
            en = "B3 second turn beacon confirmed.";
            zh = "已确认 B3 第二个转角信标。";
            ms = "Beacon B3 selekoh kedua disahkan.";
        } else if (firstTurnCheckpoint) {
            en = "B2 first turn beacon confirmed.";
            zh = "已确认 B2 第一个转角信标。";
            ms = "Beacon B2 selekoh pertama disahkan.";
        } else if (liftCheckpoint) {
            en = "B1 lift beacon confirmed.";
            zh = "已确认 B1 电梯信标。";
            ms = "Beacon B1 lif disahkan.";
        } else {
            en = "Searching for BLE checkpoints. Keep following the red route.";
            zh = "正在寻找 BLE 检查点，请继续沿红色路线前进。";
            ms = "Sedang mencari titik semak BLE. Terus ikut laluan merah.";
        }
        txtAutoBleStatus.setText(NavigationI18n.tr(this, en, zh, ms));
    }

    private void switchToLiftRoute() {
        viaStairs = false;
        startingPoint = "Lift";
        progress = 0;
        progressSource = "Awaiting confirmed BLE checkpoint";
        liftCheckpoint = firstTurnCheckpoint = secondTurnCheckpoint = labCheckpoint = false;
        liftCandidate.reset(); firstCandidate.reset(); turnCandidate.reset(); labCandidate.reset();
        lastBleAnchorZone = "";
        lastBleCalibrationAt = 0L;
        latestBleCorrection = "";
        firestoreRoute = false;
        txtRoute.setText(NavigationI18n.level4Route(this, "Lift", destinationRoom));
        setRoute(isToiletRoute() ? Level4LocalRoutes.loadToiletRoute(this)
                : isAndroidLabRoute() ? buildDemoRoute()
                  : Level4LocalRoutes.fromLift(destinationRoom), false);
        loadRouteFromFirestore();
    }

    /** Verify printed destination QR at the correct Level 4 room / facility. */
    private void startClassroomQrScan() {
        if (arrived) { finish(); return; }
        if (qrScanning) return;
        qrScanning = true;
        btnFinish.setEnabled(false);
        btnFinish.setText(AppLanguage.t(this, "OPENING QR SCANNER..."));
        // CameraX Preview is already using the back camera. Release it first
        // so the Google Code Scanner can acquire the camera without conflict.
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                future.get().unbindAll();
            } catch (Exception ignored) { }
            cameraRequested = false; // Rebind after the scan when we return.
            if (isFinishing() || isDestroyed()) return;
            try {
                ClassroomQrVerifier.scan(this, "STAMPIN", "L4",
                        Level4LocalRoutes.qrRoomId(destinationRoom),
                        new ClassroomQrVerifier.Callback() {
                            @Override public void onVerified() {
                                runOnUiThread(() -> finishQrAttempt(true, null));
                            }
                            @Override public void onWrongRoom(String roomId) {
                                runOnUiThread(() -> finishQrAttempt(false,
                                        NavigationI18n.qrWrong(Level4NavigationActivity.this,
                                                roomId.replace('_', ' '), destinationRoom)));
                            }
                            @Override public void onInvalidCode() {
                                runOnUiThread(() -> finishQrAttempt(false,
                                        "This is not a Smart Campus classroom QR code."));
                            }
                            @Override public void onCancelled() {
                                runOnUiThread(() -> finishQrAttempt(false, null));
                            }
                            @Override public void onError(String message) {
                                runOnUiThread(() -> finishQrAttempt(false,
                                        "Unable to scan QR. Check Google Play services and try again."));
                            }
                        });
            } catch (RuntimeException e) {
                finishQrAttempt(false, "QR scanner unavailable on this phone.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void finishQrAttempt(boolean verified, String failure) {
        qrScanning = false;
        if (isFinishing() || isDestroyed()) return;
        btnFinish.setEnabled(true);
        if (verified) {
            qrVerified = true;
            arrived = true;
            progress = 1.0;
            progressSource = "QR verified at " + destinationRoom;
            latestBleCorrection = "QR verified • " + destinationRoom + " (Stampin L4)";
            updateGuidance(); // Updates route, marker and button immediately.
            if (txtAutoBleStatus != null)
                txtAutoBleStatus.setText(NavigationI18n.l4QrVerified(this, destinationRoom));
            if (guidanceBanner != null) guidanceBanner.show("qr_verified",
                    NavigationI18n.room(this, destinationRoom) + " " + AppLanguage.t(this, "QR verified"),
                    AppLanguage.t(this, "Correct classroom QR scanned. Navigation completed."));
        } else {
            btnFinish.setText(AppLanguage.t(this, isToiletRoute()
                    ? "SCAN TOILET QR TO CONFIRM" : "SCAN CLASSROOM QR TO CONFIRM"));
            if (failure != null && guidanceBanner != null)
                guidanceBanner.show("qr_error_" + SystemClock.elapsedRealtime(),
                        AppLanguage.t(this, "Room not verified"), AppLanguage.t(this, failure));
            else if (guidanceBanner != null && !lastBleAnchorZone.isEmpty())
                showLiftToLabCheckpointGuidance(lastBleAnchorZone);
        }
        // The scanner can pause this Activity; onResume rebinds CameraX.
        if (active && forwardCameraVisible && granted(Manifest.permission.CAMERA)) startCamera();
    }

    private int forwardDp(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /**
     * Build the SAME sequence used by the reverse Level 4 navigator:
     * header -> collapsible camera -> persistent purple guidance ->
     * zoomable floor map -> BLE status -> arrival button.
     *
     * Taking the actual XML views out of their old parents is essential.
     * Otherwise collapsing only CameraX leaves the old fixed-height, black
     * camera container visible (the earlier forward-only bug).
     */
    private void installForwardScreenshotLayout() {
        if (cameraPreview == null || mapView == null || txtRoute == null ||
                txtPosition == null || btnFinish == null || txtAutoBleStatus == null) return;
        forwardDetach(cameraPreview);
        forwardDetach(mapView);
        forwardDetach(txtRoute);
        forwardDetach(txtPosition);
        forwardDetach(btnFinish);
        forwardDetach(txtAutoBleStatus);
        forwardDetach(txtArrow);
        forwardDetach(txtCameraHint);
        forwardDetach(txtTracking);
        forwardDetach(txtInstruction);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Color.rgb(250, 248, 255));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(Color.rgb(250, 248, 255));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(forwardDp(16), forwardDp(20), forwardDp(16), forwardDp(12));
        column.addView(header);
        TextView step = new TextView(this);
        step.setText(AppLanguage.t(this, "STEP 2 OF 2 · LEVEL 4"));
        step.setGravity(Gravity.CENTER);
        step.setTextColor(Color.rgb(109, 73, 199));
        step.setTypeface(null, Typeface.BOLD);
        step.setTextSize(14f);
        header.addView(step);
        TextView pageTitle = new TextView(this);
        pageTitle.setText(AppLanguage.t(this, "Level 4 Navigation"));
        pageTitle.setGravity(Gravity.CENTER);
        pageTitle.setTextColor(Color.rgb(37, 33, 44));
        pageTitle.setTypeface(null, Typeface.BOLD);
        pageTitle.setTextSize(23f);
        header.addView(pageTitle);
        txtRoute.setTextSize(17f);
        txtRoute.setGravity(Gravity.CENTER);
        txtRoute.setTextColor(Color.rgb(37, 33, 44));
        header.addView(txtRoute);
        txtPosition.setGravity(Gravity.CENTER);
        txtPosition.setTextSize(12f);
        txtPosition.setTextColor(Color.rgb(26, 158, 211));
        header.addView(txtPosition);

        // The WHOLE camera host collapses, not merely the inner PreviewView.
        forwardCameraHost = new FrameLayout(this);
        forwardCameraHost.setBackgroundColor(Color.rgb(28, 27, 32));
        column.addView(forwardCameraHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, forwardDp(255)));
        forwardCameraPanel = new FrameLayout(this);
        forwardCameraHost.addView(forwardCameraPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        forwardCameraPanel.addView(cameraPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (txtArrow != null) {
            txtArrow.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams arrowLp = new FrameLayout.LayoutParams(
                    forwardDp(120), forwardDp(120), Gravity.CENTER);
            forwardCameraPanel.addView(txtArrow, arrowLp);
        }
        // Keep the existing CameraX direction hint updated for accessibility,
        // but show the full turn instructions in the card, not over the camera.
        if (txtCameraHint != null) {
            txtCameraHint.setVisibility(View.GONE);
        }
        forwardCameraState = new TextView(this);
        forwardCameraState.setTextSize(11f);
        forwardCameraState.setTextColor(Color.WHITE);
        forwardCameraState.setBackgroundColor(Color.rgb(92, 64, 181));
        forwardCameraState.setPadding(forwardDp(8), forwardDp(8),
                forwardDp(8), forwardDp(8));
        FrameLayout.LayoutParams stateLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        stateLp.setMargins(forwardDp(8), forwardDp(8), 0, 0);
        forwardCameraHost.addView(forwardCameraState, stateLp);

        forwardCameraToggle = new Button(this);
        forwardCameraToggle.setAllCaps(false);
        forwardCameraToggle.setTextSize(11f);
        forwardCameraToggle.setTextColor(Color.WHITE);
        forwardCameraToggle.setBackgroundTintList(ColorStateList.valueOf(
                Color.rgb(92, 64, 181)));
        forwardCameraToggle.setContentDescription(AppLanguage.t(this, "Toggle Level 4 live camera preview"));
        FrameLayout.LayoutParams buttonLp = new FrameLayout.LayoutParams(
                forwardDp(140), forwardDp(44), Gravity.BOTTOM | Gravity.END);
        buttonLp.setMargins(0, 0, forwardDp(5), forwardDp(3));
        forwardCameraHost.addView(forwardCameraToggle, buttonLp);
        forwardCameraToggle.setOnClickListener(v -> setForwardCameraVisible(!forwardCameraVisible));

        // Real persistent guidance slot, including BEFORE first BLE confirmation.
        forwardGuidanceSlot = new FrameLayout(this);
        forwardGuidanceSlot.setVisibility(View.GONE);
        column.addView(forwardGuidanceSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        forwardZoomMap = new ZoomableNavigationMap(this);
        forwardZoomMap.setBackgroundColor(Color.WHITE);
        forwardZoomMap.setMapContent(mapView);
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, forwardDp(365));
        mapLp.topMargin = forwardDp(8);
        column.addView(forwardZoomMap, mapLp);

        txtAutoBleStatus.setGravity(Gravity.CENTER);
        txtAutoBleStatus.setTextSize(12f);
        txtAutoBleStatus.setTextColor(Color.rgb(62, 48, 115));
        txtAutoBleStatus.setBackgroundColor(Color.rgb(235, 230, 251));
        txtAutoBleStatus.setPadding(forwardDp(12), forwardDp(12),
                forwardDp(12), forwardDp(12));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = forwardDp(10);
        column.addView(txtAutoBleStatus, statusLp);

        btnFinish.setTextColor(Color.WHITE);
        btnFinish.setAllCaps(false);
        btnFinish.setTypeface(null, Typeface.BOLD);
        GradientDrawable purple = new GradientDrawable();
        purple.setColor(Color.rgb(112, 74, 207));
        purple.setCornerRadius(forwardDp(30));
        btnFinish.setBackground(purple);
        LinearLayout.LayoutParams finishLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, forwardDp(54));
        finishLp.setMargins(forwardDp(12), forwardDp(14),
                forwardDp(12), forwardDp(22));
        column.addView(btnFinish, finishLp);

        setContentView(scroll);
        applyForwardCameraLayout();
    }

    private static void forwardDetach(View view) {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    private void applyForwardCameraLayout() {
        if (forwardCameraToggle == null || forwardCameraHost == null) return;
        forwardCameraToggle.setText(AppLanguage.t(this, forwardCameraVisible ? "Hide camera" : "Show camera"));
        forwardCameraPanel.setVisibility(forwardCameraVisible ? View.VISIBLE : View.GONE);
        cameraPreview.setVisibility(forwardCameraVisible ? View.VISIBLE : View.GONE);
        if (txtArrow != null) txtArrow.setVisibility(forwardCameraVisible
                ? forwardCameraArrowVisibility : View.GONE);
        forwardCameraState.setText(AppLanguage.t(this, forwardCameraVisible
                ? "CAMERA · LIVE VIEW (follow BLE + red map)"
                : "CAMERA HIDDEN · MAP-ONLY"));
        ViewGroup.LayoutParams params = forwardCameraHost.getLayoutParams();
        if (params != null) {
            params.height = forwardDp(forwardCameraVisible ? 255 : 46);
            forwardCameraHost.setLayoutParams(params);
        }
    }

    private void showForwardDepartureGuidance() {
        if (guidanceBanner == null || !lastBleAnchorZone.isEmpty() || arrived) return;
        String message = NavigationI18n.level4Initial(this, destinationRoom, viaStairs, stairExit);
        guidanceBanner.show("forward_depart_" + destinationRoom,
                NavigationI18n.level4InitialTitle(this, startingPoint), message);
    }

    private void setForwardCameraVisible(boolean visible) {
        if (forwardCameraVisible == visible) return;
        forwardCameraVisible = visible;
        applyForwardCameraLayout();
        if (visible) {
            if (active && forwardCameraVisible && granted(Manifest.permission.CAMERA)) startCamera();
            else if (active) checkPermissionsThenStart();
        } else {
            stopForwardCamera();
        }
    }

    private void stopForwardCamera() {
        if (forwardCameraProvider != null) forwardCameraProvider.unbindAll();
        forwardCameraProvider = null;
        cameraRequested = false;
    }

    @Override
    protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle outState) {
        outState.putBoolean(STATE_FORWARD_CAMERA_VISIBLE, forwardCameraVisible);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        labRssi = null; liftRssi = null; secondTurnRssi = null;
        labLastSeen = 0; liftLastSeen = 0; secondTurnLastSeen = 0;
        liftCandidate.reset(); turnCandidate.reset(); labCandidate.reset();
        statusHandler.removeCallbacks(statusTick);
        statusHandler.post(statusTick);
        if (!qrScanning && !arrived && !lastBleAnchorZone.isEmpty()) {
            showLiftToLabCheckpointGuidance(lastBleAnchorZone);
        } else if (!qrScanning && !arrived) {
            showForwardDepartureGuidance();
        }
        checkPermissionsThenStart();
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkPermissionsThenStart() {
        List<String> missing = new ArrayList<>();
        if (forwardCameraVisible && !granted(Manifest.permission.CAMERA))
            missing.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 31) {
            if (!granted(Manifest.permission.BLUETOOTH_SCAN)) missing.add(Manifest.permission.BLUETOOTH_SCAN);
            if (!granted(Manifest.permission.BLUETOOTH_CONNECT)) missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            if (Build.VERSION.SDK_INT >= 31 || !granted(Manifest.permission.ACCESS_COARSE_LOCATION))
                missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (!missing.isEmpty()) ActivityCompat.requestPermissions(this,
                missing.toArray(new String[0]), REQUEST_PERMISSIONS);
        startAvailableFeatures();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) startAvailableFeatures();
    }

    private void startAvailableFeatures() {
        if (!active) return;
        if (forwardCameraVisible && granted(Manifest.permission.CAMERA)) startCamera();
        // Keep the compass for the AR direction arrow; no walking or step sensor.
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
            if (rotationSensor != null) sensorManager.registerListener(
                    this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        }
        if (hasBlePermissions()) beaconScanner.start();
        else scanState = "Allow Nearby Devices and precise Location for BLE";
        maybeStartAutoBleCheck();
        updateTracking();
    }

    private void startCamera() {
        if (!active || !forwardCameraVisible || cameraRequested || cameraPreview == null) return;
        cameraRequested = true;
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (!active || !forwardCameraVisible || isFinishing() || isDestroyed()) {
                cameraRequested = false;
                return;
            }
            try {
                ProcessCameraProvider provider = future.get();
                forwardCameraProvider = provider;
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
            } catch (Exception e) {
                cameraRequested = false;
                txtCameraHint.setText(AppLanguage.t(this, "Camera unavailable: " + e.getMessage()));
            }
        }, ContextCompat.getMainExecutor(this));
    }


    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!active || event.values == null || event.values.length == 0) return;
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] matrix = new float[9], orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            SensorManager.getOrientation(matrix, orientation);
            float newHeading = wrap360((float) Math.toDegrees(orientation[0]));
            headingDegrees = headingReady
                    ? wrap360(headingDegrees + .18f * angleDifference(newHeading, headingDegrees))
                    : newHeading;
            headingReady = true;
            updateGuidance();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    @Override
    public void onScanState(String status) {
        runOnUiThread(() -> {
            if (!active) return;
            scanState = status;
            updateTracking();
            if (!bleCheckPending) updateBleFeedback();
        });
    }

    @Override
    public void onSignal(String mac, double rssi, long timestampMillis) {
        if (!active || arrived) return;
        if (DualBeaconScanner.LIFT_MAC.equalsIgnoreCase(mac)) {
            liftRssi = rssi;
            liftLastSeen = timestampMillis;
        } else if (DualBeaconScanner.FIRST_TURN_MAC.equalsIgnoreCase(mac)) {
            firstTurnRssi = rssi;
            firstTurnLastSeen = timestampMillis;
        } else if (beaconScanner.isSecondTurn(mac)) {
            secondTurnRssi = rssi;
            secondTurnLastSeen = timestampMillis;
        } else if (DualBeaconScanner.LAB_MAC.equalsIgnoreCase(mac)) {
            labRssi = rssi;
            labLastSeen = timestampMillis;
        } else return;
        // Provide stable observations to the opt-in safety History flow even
        // before the route-specific B1/B2/B3/B4 sequence is confirmed.
        BeaconTrackingService.observeNavigationSignal(this, mac,
                (int) Math.round(rssi), timestampMillis);
        considerBeacon(mac, timestampMillis); // checkpoint confirmation updates marker immediately
        if (timestampMillis - lastSignalStatusUiAt >= 500L) {
            lastSignalStatusUiAt = timestampMillis;
            updateTracking();
            if (!bleCheckPending) updateBleFeedback();
        }
    }

    private void considerBeacon(String mac, long time) {
        if (route.size() < 2) return;
        boolean fLift = fresh(liftLastSeen) && liftRssi != null;
        boolean fFirst = fresh(firstTurnLastSeen) && firstTurnRssi != null;
        boolean fSecond = fresh(secondTurnLastSeen) && secondTurnRssi != null;
        boolean fLab = fresh(labLastSeen) && labRssi != null;
        String zone = "";
        BeaconCandidate candidate = null;
        // Compare against other LIVE beacons. This reduces early zone changes
        // caused by overlapping broadcasts but must be field calibrated.
        if (!viaStairs && DualBeaconScanner.LIFT_MAC.equalsIgnoreCase(mac) && fLift &&
                liftRssi >= LIFT_NEAR_RSSI_DBM &&
                (!fFirst || liftRssi >= firstTurnRssi + DOMINANCE_DB) &&
                (!fSecond || liftRssi >= secondTurnRssi + DOMINANCE_DB) &&
                (!fLab || liftRssi >= labRssi + DOMINANCE_DB)) {
            zone = "Lift"; candidate = liftCandidate;
        } else if (DualBeaconScanner.FIRST_TURN_MAC.equalsIgnoreCase(mac) && fFirst &&
                firstTurnRssi >= FIRST_NEAR_RSSI_DBM &&
                (!fLift || firstTurnRssi >= liftRssi + DOMINANCE_DB) &&
                (!fSecond || firstTurnRssi >= secondTurnRssi + DOMINANCE_DB) &&
                (!fLab || firstTurnRssi >= labRssi + DOMINANCE_DB)) {
            zone = "First"; candidate = firstCandidate;
        } else if (beaconScanner.isSecondTurn(mac) && fSecond &&
                secondTurnRssi >= B3_MIN_VALID_RSSI_DBM &&
                // For Lift -> room routes, count B3 packets only AFTER B2 is confirmed.
                // Staircase demo may start at B3 without a previous checkpoint.
                ("First".equals(lastBleAnchorZone) ||
                        (viaStairs && lastBleAnchorZone.isEmpty()))) {
            zone = "Turn"; candidate = turnCandidate;
        } else if (DualBeaconScanner.LAB_MAC.equalsIgnoreCase(mac) && fLab &&
                labRssi >= LAB_NEAR_RSSI_DBM &&
                (!fLift || labRssi >= liftRssi + DOMINANCE_DB) &&
                (!fFirst || labRssi >= firstTurnRssi + DOMINANCE_DB) &&
                (!fSecond || labRssi >= secondTurnRssi + DOMINANCE_DB)) {
            zone = "Lab"; candidate = labCandidate;
        }
        if (candidate == null || !checkpointBelongsToRoute(zone)) {
            // Do not combine a previous valid B3 packet with an invalid/weak one.
            if (beaconScanner.isSecondTurn(mac)) turnCandidate.reset();
            return;
        }
        candidate.receive(time);
        if (candidate == turnCandidate) {
            // DualBeaconScanner already de-duplicates packets using their timestamps.
            // BeaconCandidate.receive resets when packets are > 3000ms apart.
            Log.d("CampusBLE", "B3 qualifying packet " + candidate.samples + "/2" +
                    " • RSSI=" + Math.round(secondTurnRssi) + " dBm");
            if (candidate.samples < 2) return;
        } else if (!candidate.isStable()) {
            // B1/B2/B4 still use their existing time + RSSI + dominance rules.
            return;
        }

        int next = "Lift".equals(zone) ? 0 : "First".equals(zone) ? 1 :
                                             "Turn".equals(zone) ? 2 : 3;
        int previous = "Lift".equals(lastBleAnchorZone) ? 0 :
                "First".equals(lastBleAnchorZone) ? 1 :
                "Turn".equals(lastBleAnchorZone) ? 2 :
                "Lab".equals(lastBleAnchorZone) ? 3 : -1;
        if (next <= previous) return; // never regress on a fading signal
        // User can enter navigation at First Turn if B1's start signal was missed.
        // If B3 is unconfigured, B4 can still confirm from B2 (not from B1).
        boolean b3Missing = DualBeaconScanner.getSecondTurnMac(this).isEmpty();
        if (next > previous + 1 && !(next == 1 && previous == -1) &&
                !(b3Missing && next == 3 && previous == 1) &&
                !(viaStairs && next == 2 && previous == -1)) return;
        // B3 confirms on its SECOND qualifying packet, even if B2 was confirmed
        // less than 1.5s ago. Other beacons keep their existing cooldown.
        if (!"Turn".equals(zone) && lastBleCalibrationAt > 0 &&
                time - lastBleCalibrationAt < ZONE_SWITCH_COOLDOWN_MS)
            return;

        lastBleAnchorZone = zone;
        lastBleCalibrationAt = time;
        // A checkpoint confirmed by navigation must also reach opt-in History,
        // even when Android deprioritizes the separate service scanner.
        BeaconTrackingService.recordConfirmedNavigationBeacon(this, mac,
                (int) Math.round("Lift".equals(zone) ? liftRssi
                        : "First".equals(zone) ? firstTurnRssi
                          : "Turn".equals(zone) ? secondTurnRssi : labRssi));
        Log.i("CampusBLE", "Level 4 B" + (next + 1) + " checkpoint " + zone +
                " confirmed in " + (candidate.lastAt - candidate.firstAt) + "ms");
        liftCheckpoint = "Lift".equals(zone);
        firstTurnCheckpoint = "First".equals(zone);
        secondTurnCheckpoint = "Turn".equals(zone);
        labCheckpoint = "Lab".equals(zone);
        progress = checkpointProgress(zone);
        progressSource = "BLE B" + (next + 1) + " " + zone + " zone confirmed";
        latestBleCorrection = progressSource;
        updateGuidance();  // immediately update blue marker and trim travelled route
        updateBleFeedback();
        showLiftToLabCheckpointGuidance(zone);
    }

    /** Single short status line. Debug details remain hidden in the XML. */
    private void updateBleFeedback() {
        if (txtAutoBleStatus == null || !active) return;
        if (qrVerified) {
            txtAutoBleStatus.setText(NavigationI18n.l4QrVerified(this, destinationRoom));
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (lastBleCalibrationAt > 0 && now - lastBleCalibrationAt < 5000L) {
            txtAutoBleStatus.setText(AppLanguage.t(this, latestBleCorrection));
            return;
        }
        if (scanState.contains("failed") || scanState.contains("retry") ||
                scanState.contains("unavailable") || scanState.contains("OFF") ||
                scanState.contains("permission") || scanState.contains("paused")) {
            txtAutoBleStatus.setText(AppLanguage.t(this, scanState));
        } else if (!fresh(liftLastSeen) && !fresh(firstTurnLastSeen) && !fresh(secondTurnLastSeen) && !fresh(labLastSeen)) {
            txtAutoBleStatus.setText(AppLanguage.t(this, DualBeaconScanner.getSecondTurnMac(this).isEmpty()
                    ? "BLE scanning · B3 MAC not set (hold here to configure)"
                    : "BLE scanning • no recent beacon packets • awaiting next checkpoint"));
        } else if (!lastBleAnchorZone.isEmpty()) {
            txtAutoBleStatus.setText(AppLanguage.t(this, "BLE checkpoint: " + lastBleAnchorZone +
                    " • marker stays here until next confirmed checkpoint"));
        } else {
            txtAutoBleStatus.setText(AppLanguage.t(this, "BLE packets received • waiting for stable proximity"));
        }
    }

    @Override
    protected void onPause() {
        active = false;
        bleCheckHandler.removeCallbacks(bleCheckResult);
        bleCheckPending = false;
        statusHandler.removeCallbacks(statusTick);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (beaconScanner != null) beaconScanner.stop();
        if (guidanceBanner != null) guidanceBanner.dismiss();
        stopForwardCamera();
        super.onPause();
    }
}
