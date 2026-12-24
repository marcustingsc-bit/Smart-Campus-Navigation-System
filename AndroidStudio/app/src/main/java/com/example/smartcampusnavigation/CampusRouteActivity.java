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
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Toast;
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
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tropic City Level 6: camera preview (2D arrow) + route map in equal panels.
 * Firestore is the route source; user-confirmed local route is a fallback.
 * Step sensor estimates progress along the drawn route; BLE fixes checkpoint
 * positions only when real Tropic City MAC addresses are configured.
 * This is NOT precise indoor GPS or world-anchored 3D AR.
 */
public class CampusRouteActivity extends LanguageActivity
        implements SensorEventListener {

    private static final int PERMISSION_REQUEST = 8606;
    private static final double MAP_ASPECT = 1448.0 / 1086.0;
    private static final double METERS_PER_STEP = 0.65; // Calibrate on site.
    private static final double APPROX_ROUTE_METERS = 38.0; // Measure on site.
    // The saved map alignment is calibrated by facing the actual route on site.
    private static final String BLE_PREFS = "tropic_ble_bindings";
    private static final String PREF_MAP_NORTH = "map_north_degrees";

    private PreviewView cameraPreview;
    private RouteMapView mapView;
    private TextView titleView, routeView, statusView;
    private TextView cameraArrow, cameraHint, mapOverlay, cameraCaption;
    private Button reverseButton, bindBeaconButton, calibrateButton;
    private SharedPreferences prefs;
    private float mapNorthOffset;
    private boolean activityVisible;
    private String positionMethod = "SELECTED START (not BLE fix)";

    private String campus = "", level = "", start = "", destination = "";
    private Button level2EditButton;
    private final List<RouteMapView.RoutePoint> routePoints = new ArrayList<>();
    private int requestVersion;
    private boolean routeFromFirestore;
    private boolean atDestination;
    private double routeProgress;
    private int stepsCount;
    private String routeState = "Checking Firestore";
    private String bleState = "BLE not configured";

    private SensorManager sensorManager;
    private Sensor rotationSensor, stepSensor, fallbackMotionSensor;
    private boolean rotationRegistered, stepRegistered;
    private long lastEstimatedStepTime;
    private boolean motionBelowThreshold = true;
    private boolean headingReady;
    private float phoneHeading;
    private boolean cameraBound;
    private boolean permissionsRequested;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable staleBeaconTicker = new Runnable() {
        @Override public void run() {
            if (scanning) {
                long now = SystemClock.elapsedRealtime();
                boolean fresh = false;
                for (Long last : signalLastSeen.values()) {
                    if (last != null && now - last <= TropicBeaconConfig.STALE_AFTER_MS) {
                        fresh = true;
                        break;
                    }
                }
                if (!fresh) {
                    bleState = "BLE scanning • waiting for beacon signals";
                    nearCandidate = "";
                    nearSamples = 0;
                    refreshStatus();
                }
                uiHandler.postDelayed(this, 1200L);
            }
        }
    };

    // Stampin floor-specific BLE monitor (does not reuse Tropic beacon bindings).
    private FloorBeaconScanner stampinFloorScanner;

    private BluetoothLeScanner bleScanner;
    private boolean scanning;
    private final Map<String, Double> signalRssi = new HashMap<>();
    private final Map<String, Long> signalLastSeen = new HashMap<>();
    private String nearCandidate = "";
    private int nearSamples;
    private String confirmedCheckpoint = "";
    private boolean arrivalPromptShown;

    // Beacon binding UI: choose a physical checkpoint, then tap a BLE device.
    private AlertDialog discoveryDialog;
    private ArrayAdapter<String> discoveryAdapter;
    private final List<String> displayedDeviceMacs = new ArrayList<>();
    private final Map<String, Integer> discoveryRssi = new LinkedHashMap<>();
    private final Map<String, String> discoveryNames = new HashMap<>();
    private String discoveryTarget = "";
    private boolean discovering;
    private long lastDiscoveryUiUpdate;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_campus_route);

        campus = extra("campus");
        level = extra("level");
        start = extra("start");
        destination = extra("destination");

        cameraPreview = findViewById(R.id.campusCameraPreview);
        cameraArrow = findViewById(R.id.campusRouteArrow);
        cameraHint = findViewById(R.id.campusCameraHint);
        cameraCaption = findViewById(R.id.campusCameraCaption);
        mapView = findViewById(R.id.campusRouteMap);
        mapOverlay = findViewById(R.id.campusMapOverlay);
        titleView = findViewById(R.id.campusRouteTitle);
        routeView = findViewById(R.id.campusRouteSubtitle);
        statusView = findViewById(R.id.campusRouteStatus);
        reverseButton = findViewById(R.id.campusRouteReverse);
        bindBeaconButton = findViewById(R.id.campusBindBeacon);
        calibrateButton = findViewById(R.id.campusCalibrateBearing);
        if ("Stampin".equals(campus)) stampinFloorScanner = new FloorBeaconScanner(this);
        prefs = getSharedPreferences(BLE_PREFS, MODE_PRIVATE);
        mapNorthOffset = prefs.getFloat(PREF_MAP_NORTH, 0f);
        bindBeaconButton.setOnClickListener(v -> chooseCheckpointToBind());
        calibrateButton.setOnClickListener(v -> showCalibrationDialog());

        findViewById(R.id.campusRouteBack).setOnClickListener(v -> finish());
        reverseButton.setOnClickListener(v -> {
            String oldStart = start;
            start = destination;
            destination = oldStart;
            showRoute();
        });

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
            // Only if the hardware step detector is unavailable: motion-based
            // fallback; can overcount if the phone is shaken, so label as estimate.
            if (stepSensor == null) {
                fallbackMotionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            }
        }

        if (isLevel2()) {
            mapView.setShowHeadingArrow(false);
            // No uncalibrated BLE or step-based position claims on Level 2.
            bindBeaconButton.setVisibility(View.GONE);
            calibrateButton.setVisibility(View.GONE);
            cameraPreview.setVisibility(View.GONE);
            cameraArrow.setVisibility(View.INVISIBLE);
            addLevel2EditorButton();
        } else {
            mapView.setShowHeadingArrow(true);
        }
        showRoute();
    }

    private String extra(String key) {
        String v = getIntent().getStringExtra(key);
        return v == null ? "" : v.trim();
    }

    private boolean isTropicLabRoute() {
        return "Tropic City".equals(campus) && "Level 6".equals(level)
                && ((isLift(start) && "Computer Lab 4".equals(destination))
                || ("Computer Lab 4".equals(start) && isLift(destination)));
    }

    private static boolean isLift(String name) {
        return "Lift 1".equals(name) || "Lift 2".equals(name);
    }

    private boolean isLevel2() {
        return "Stampin".equals(campus) && "Level 2".equals(level);
    }

    private String level2Room() {
        if (Level2LocalRoutes.LIFT.equals(start) && Level2LocalRoutes.supports(destination)) return destination;
        if (Level2LocalRoutes.LIFT.equals(destination) && Level2LocalRoutes.supports(start)) return start;
        return "";
    }

    private void addLevel2EditorButton() {
        level2EditButton = new Button(this);
        level2EditButton.setAllCaps(false);
        level2EditButton.setText(level2Text("Edit Level 2 route", "校准 2 楼路线", "Laras laluan Aras 2"));
        level2EditButton.setTextColor(0xffffffff);
        level2EditButton.setBackgroundTintList(ColorStateList.valueOf(0xff704ACF));
        level2EditButton.setOnClickListener(v -> showLevel2Editor());
        // Prefer a normal row ABOVE Reverse / Back so no button is covered.
        ViewGroup actionsRow = reverseButton.getParent() instanceof ViewGroup
                ? (ViewGroup) reverseButton.getParent() : null;
        ViewGroup outer = actionsRow != null && actionsRow.getParent() instanceof ViewGroup
                ? (ViewGroup) actionsRow.getParent() : null;
        if (outer instanceof LinearLayout
                && ((LinearLayout) outer).getOrientation() == LinearLayout.VERTICAL) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp2(48));
            lp.setMargins(dp2(12), dp2(6), dp2(12), dp2(4));
            outer.addView(level2EditButton, outer.indexOfChild(actionsRow), lp);
        } else {
            // Safe fallback when the Activity XML uses a non-linear container.
            // The old 16dp margin placed this button UNDER Reverse/Back.
            FrameLayout frame = findViewById(android.R.id.content);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, dp2(46),
                    Gravity.BOTTOM | Gravity.END);
            lp.setMargins(dp2(12), dp2(12), dp2(14), dp2(126));
            frame.addView(level2EditButton, lp);
        }
    }

    private int dp2(float px) { return Math.round(px * getResources().getDisplayMetrics().density); }

    private String level2Text(String en, String zh, String ms) {
        return NavigationI18n.tr(this, en, zh, ms);
    }

    /** Trace the actual corridor manually; never infer or fabricate door coordinates. */
    private void showLevel2Editor() {
        String room = level2Room();
        if (room.isEmpty()) {
            Toast.makeText(this, level2Text("Select Lift and a Level 2 room first.",
                    "请先选择电梯和一个 2 楼房间。", "Pilih Lif dan satu bilik Aras 2 dahulu."), Toast.LENGTH_LONG).show();
            return;
        }
        List<RouteMapView.RoutePoint> draft = new ArrayList<>(Level2LocalRoutes.read(this, room));
        LinearLayout editor = new LinearLayout(this);
        editor.setOrientation(LinearLayout.VERTICAL);
        editor.setPadding(dp2(8), dp2(8), dp2(8), dp2(4));
        TextView instructions = new TextView(this);
        instructions.setTextSize(13);
        instructions.setTextColor(0xff30254F);
        instructions.setText(level2Text(
                "DRAFT for " + room + ": drag an existing red point to correct it, or tap an empty place to add a point. Clear to redraw from Lift to the actual door. Confirm every doorway on site.",
                "这是" + room + "的待确认草图：拖动已有红点可校准，点击空白处可加点；也可清空并从电梯画到真实门口。必须现场核对门口。",
                "Draf untuk " + room + ": seret titik merah untuk melaras atau ketik kawasan kosong untuk tambah titik. Kosongkan untuk lukis semula dari lif ke pintu sebenar. Sahkan di lokasi."));
        editor.addView(instructions, new LinearLayout.LayoutParams(-1, -2));
        RouteMapView drawing = new RouteMapView(this);
        drawing.setFloorPlanResource(R.drawable.level2_map);
        drawing.setShowHeadingArrow(false);
        drawing.setRoutePoints(draft);
        LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(-1, dp2(340));
        mapLp.topMargin = dp2(8);
        editor.addView(drawing, mapLp);
        TextView count = new TextView(this);
        count.setTextSize(13);
        count.setTextColor(0xff30254F);
        Runnable update = () -> {
            drawing.setRoutePoints(draft);
            if (!draft.isEmpty()) drawing.setCurrentLocation("Lift", draft.get(0).x, draft.get(0).y);
            else drawing.setCurrentLocation("", -1, -1);
            count.setText(level2Text("Points: " + draft.size() + " (min. 2)",
                    "已标记 " + draft.size() + " 个点（至少 2 个）",
                    "Titik: " + draft.size() + " (minimum 2)"));
        };
        update.run();
        // The map-traced draft comes prefilled. Drag a waypoint to adjust it;
        // tapping away from any waypoint inserts at the nearest segment or
        // appends to an empty/new route. Route order is preserved on save.
        final int[] draggingPoint = {-1};
        drawing.setOnTouchListener((view, event) -> {
            if (drawing.getWidth() <= 0 || drawing.getHeight() <= 0) return true;
            int action = event.getActionMasked();
            double x = Math.max(0, Math.min(1, event.getX() / drawing.getWidth()));
            double y = Math.max(0, Math.min(1, event.getY() / drawing.getHeight()));
            if (action == MotionEvent.ACTION_DOWN) {
                draggingPoint[0] = nearestLevel2Waypoint(draft,
                        event.getX(), event.getY(), drawing.getWidth(), drawing.getHeight(), dp2(18));
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && draggingPoint[0] >= 0) {
                int i = draggingPoint[0];
                draft.set(i, new RouteMapView.RoutePoint("Adjusted", i + 1, x, y));
                update.run();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (draggingPoint[0] >= 0) {
                    int i = draggingPoint[0];
                    draft.set(i, new RouteMapView.RoutePoint("Adjusted", i + 1, x, y));
                    draggingPoint[0] = -1;
                } else if (draft.size() < 80) {
                    int index = nearestLevel2Segment(draft, event.getX(), event.getY(),
                            drawing.getWidth(), drawing.getHeight(), dp2(18));
                    if (index >= 0) draft.add(index + 1,
                            new RouteMapView.RoutePoint("Added waypoint", index + 2, x, y));
                    else draft.add(new RouteMapView.RoutePoint("Added waypoint", draft.size() + 1, x, y));
                }
                update.run();
                return true;
            }
            return true;
        });
        LinearLayout actions = new LinearLayout(this);
        Button undo = new Button(this);
        undo.setAllCaps(false);
        undo.setText(level2Text("Undo last point", "撤销上一个点", "Buat asal titik terakhir"));
        undo.setOnClickListener(v -> { if (!draft.isEmpty()) { draft.remove(draft.size() - 1); update.run(); } });
        actions.addView(undo);
        Button clear = new Button(this);
        clear.setAllCaps(false);
        clear.setText(level2Text("Clear", "清空", "Kosongkan"));
        clear.setOnClickListener(v -> { draft.clear(); update.run(); });
        actions.addView(clear);
        editor.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        // Restore the new corridor-based suggestions WITHOUT deleting a saved
        // calibration unless the user confirms Save route.
        if (Level2LocalRoutes.hasSuggestedRoute(room)) {
            Button resetDraft = new Button(this);
            resetDraft.setAllCaps(false);
            resetDraft.setText(level2Text("Use corrected map draft", "使用新版走廊草图", "Guna draf koridor baharu"));
            resetDraft.setOnClickListener(v -> {
                draft.clear();
                draft.addAll(Level2LocalRoutes.suggestedRoute(room));
                update.run();
            });
            editor.addView(resetDraft, new LinearLayout.LayoutParams(-1, -2));
        }
        editor.addView(count);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(level2Text("Level 2: Lift ↔ " + room + " (local calibration)",
                        "2 楼：电梯 ↔ " + room + "（本机校准）",
                        "Aras 2: Lif ↔ " + room + " (penentukuran setempat)"))
                .setView(editor)
                .setNegativeButton(level2Text("Cancel", "取消", "Batal"), null)
                .setPositiveButton(level2Text("Save route", "保存路线", "Simpan laluan"), null)
                .create();
        dialog.setOnShowListener(ignore -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (draft.size() < 2) {
                        Toast.makeText(this, level2Text("Mark at least the lift and the destination door.",
                                "至少标记电梯和目的地门口。", "Tandakan sekurang-kurangnya lif dan pintu destinasi."), Toast.LENGTH_LONG).show();
                        return;
                    }
                    // Warn before saving an unverified floorplan trace.
                    new AlertDialog.Builder(this)
                            .setTitle(level2Text("Confirm on-site route", "确认实地路线", "Sahkan laluan di lokasi"))
                            .setMessage(level2Text(
                                    "Have you checked that this red line follows walkable corridors and ends at the correct doorway? The route is saved ONLY on this phone and does not provide BLE positioning.",
                                    "你是否确认红线沿可通行走廊，到达正确的课室门口？路线只保存在这台手机，不提供 BLE 定位。",
                                    "Sudah semak laluan merah melalui koridor yang boleh dilalui dan berakhir di pintu betul? Laluan hanya disimpan pada telefon ini, tanpa kedudukan BLE."))
                            .setNegativeButton(level2Text("Cancel", "取消", "Batal"), null)
                            .setPositiveButton(level2Text("Save", "保存", "Simpan"), (a, b) -> {
                                if (Level2LocalRoutes.save(this, room, draft)) {
                                    dialog.dismiss();
                                    showRoute();
                                    Toast.makeText(this, level2Text("Level 2 route saved on this device.",
                                            "2 楼路线已保存在本机。", "Laluan Aras 2 disimpan pada peranti ini."), Toast.LENGTH_LONG).show();
                                } else Toast.makeText(this, level2Text("Could not save route.",
                                        "无法保存路线。", "Gagal menyimpan laluan."), Toast.LENGTH_LONG).show();
                            }).show();
                }));
        dialog.show();
    }

    /** Pixel-space hit testing, because the map is displayed at many sizes. */
    private int nearestLevel2Waypoint(List<RouteMapView.RoutePoint> points,
                                      float x, float y, int width, int height, int radius) {
        int bestIndex = -1;
        double best = (double) radius * radius;
        for (int i = 0; i < points.size(); i++) {
            RouteMapView.RoutePoint p = points.get(i);
            double dx = p.x * width - x, dy = p.y * height - y;
            double d2 = dx * dx + dy * dy;
            if (d2 < best) { best = d2; bestIndex = i; }
        }
        return bestIndex;
    }

    private int nearestLevel2Segment(List<RouteMapView.RoutePoint> points,
                                     float x, float y, int width, int height, int radius) {
        int bestIndex = -1;
        double best = (double) radius * radius;
        for (int i = 0; i + 1 < points.size(); i++) {
            RouteMapView.RoutePoint a = points.get(i), b = points.get(i + 1);
            double ax = a.x * width, ay = a.y * height;
            double bx = b.x * width, by = b.y * height;
            double dx = bx - ax, dy = by - ay;
            double len2 = dx * dx + dy * dy;
            double t = len2 < 0.000001 ? 0 : ((x - ax) * dx + (y - ay) * dy) / len2;
            t = Math.max(0, Math.min(1, t));
            double ex = ax + t * dx - x, ey = ay + t * dy - y;
            double distance2 = ex * ex + ey * ey;
            if (distance2 < best) { best = distance2; bestIndex = i; }
        }
        return bestIndex;
    }

    private void showRoute() {
        final int version = ++requestVersion;
        routeView.setText(AppLanguage.t(this, start + " → " + destination));
        titleView.setText(AppLanguage.t(this, campus + " • " + level));
        routeProgress = 0;
        stepsCount = 0;
        atDestination = false;
        routeFromFirestore = false;
        confirmedCheckpoint = "";
        nearCandidate = "";
        nearSamples = 0;
        arrivalPromptShown = false;
        positionMethod = "SELECTED START (not BLE fix)";

        int image = getFloorImage();
        routePoints.clear();
        mapView.setRoutePoints(Collections.emptyList());
        mapView.setCurrentLocation("", -1, -1);
        if (image == 0) {
            routeState = "Map not found";
            cameraHint.setText(AppLanguage.t(this, "Add the floor image to res/drawable"));
            refreshStatus();
            return;
        }
        mapView.setFloorPlanResource(image);

        if (isLevel2()) {
            String room = level2Room();
            if (room.isEmpty()) {
                routeState = level2Text("Level 2 routes require Lift ↔ one selected room.",
                        "2 楼只支持电梯与所选房间之间的路线。",
                        "Laluan Aras 2 hanya menyokong Lif ↔ satu bilik pilihan.");
                refreshStatus();
                return;
            }
            List<RouteMapView.RoutePoint> local = Level2LocalRoutes.read(this, room);
            if (local.size() >= 2) {
                if (room.equals(start)) Collections.reverse(local);
                applyRoute(local, false);
                if (Level2LocalRoutes.hasUserRoute(this, room)) {
                    routeState = level2Text("User-saved Level 2 route (not live BLE). Verify before use.",
                            "2 楼用户保存路线（非 BLE 实时定位）；使用前请核对。",
                            "Laluan Aras 2 disimpan pengguna (bukan BLE langsung). Sila semak dahulu.");
                } else {
                    routeState = level2Text("MAP-TRACED DRAFT · Doorways and passages NOT verified on site",
                            "地图推定草图 · 门口和通道尚未实地确认",
                            "DRAF berdasarkan peta · Pintu dan laluan belum disahkan di lokasi");
                }
                refreshStatus();
                return;
            }
            routeState = level2Text("No saved Level 2 route: tap Draw / edit Level 2 route to mark doorways.",
                    "尚无已保存的 2 楼路线，请点击“绘制／编辑 2 楼路线”标记门口。",
                    "Tiada laluan Aras 2 disimpan. Tekan Lukis / edit laluan Aras 2 untuk menanda pintu.");
            cameraHint.setText(routeState);
            refreshStatus();
            return; // Never draw unverified or unrelated Firebase geometry.
        }
        if (isTropicLabRoute()) {
            applyRoute(buildTropicFallback(), false);
            routeState = "DEMO path from your corrected drawing; checking Firestore";
        } else {
            routeState = "Checking Firestore route";
            cameraHint.setText(AppLanguage.t(this, "Waiting for route coordinates"));
            refreshStatus();
        }
        readFirestore(false, version);
    }

    private int getFloorImage() {
        if ("Tropic City".equals(campus) && "Level 6".equals(level)) {
            int selected = getResources().getIdentifier("l6_tropic_map", "drawable", getPackageName());
            if (selected != 0) return selected;
            return getResources().getIdentifier("tropic_city_level6", "drawable", getPackageName());
        }
        if (!"Stampin".equals(campus)) return 0;
        switch (level) {
            case "Level 1": return R.drawable.level1_map;
            case "Level 2": return R.drawable.level2_map;
            case "Level 3": return R.drawable.level3_map;
            case "Level 4": return R.drawable.level4_map;
            default: return 0;
        }
    }

    /**
     * Your LAST accepted blue/cyan path, measured on 1448 x 1086 image.
     * Shared Lift 1/2 junction, upper corridor, right-side descent,
     * then 90-degree turn along the cyan path to Computer Lab 4.
     */
    private List<RouteMapView.RoutePoint> buildTropicFallback() {
        List<RouteMapView.RoutePoint> points = new ArrayList<>();
        String lift = isLift(start) ? start : destination;
        int order = 1;
        if ("Lift 1".equals(lift)) {
            points.add(p("Lift 1", order++, 146, 297));
            points.add(p("Lift 1 exit", order++, 182, 297));
        } else {
            points.add(p("Lift 2", order++, 146, 375));
            points.add(p("Lift 2 exit", order++, 182, 375));
        }
        points.add(p("Stair 1 upper junction", order++, 182, 252));
        points.add(p("Upper corridor", order++, 382, 252));
        points.add(p("Upper corridor turn", order++, 403, 271));
        points.add(p("Passage beside Computer Lab 1", order++, 403, 357));
        points.add(p("Corridor down", order++, 403, 478));
        points.add(p("Corridor toward Lab 4", order++, 290, 478));
        points.add(p("Computer Lab 4 doorway", order++, 281, 541));
        points.add(p("Computer Lab 4", order, 281, 584));
        if ("Computer Lab 4".equals(start)) Collections.reverse(points);
        return points;
    }

    private RouteMapView.RoutePoint p(String name, int order, int x, int y) {
        return new RouteMapView.RoutePoint(name, order, x / 1448.0, y / 1086.0);
    }

    private void applyRoute(List<RouteMapView.RoutePoint> points, boolean fromFirestore) {
        if (points.size() < 2) return;
        routePoints.clear();
        routePoints.addAll(points);
        routeFromFirestore = fromFirestore;
        mapView.setRoutePoints(routePoints);
        if (fromFirestore) routeState = "FIREBASE route loaded";
        if (isLevel2()) {
            RouteMapView.RoutePoint first = routePoints.get(0);
            mapView.setCurrentLocation("Selected start (not BLE)", first.x, first.y);
            cameraArrow.setVisibility(View.INVISIBLE);
            cameraHint.setText(level2Text("Follow the red map line. Blue dot is a fixed start, not live tracking.",
                    "沿地图红线前进。蓝点是固定起点，不是实时追踪位置。",
                    "Ikut laluan merah. Titik biru ialah tempat mula tetap, bukan lokasi langsung."));
            refreshStatus();
        } else updatePositionAndArrow();
    }

    private String slug(String name) {
        return name.toLowerCase(Locale.US).trim().replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    private String firestoreId(boolean reversed) {
        String prefix = "Tropic City".equals(campus) ? "tropic_city" : "stampin";
        String floorNo = level.replaceAll("[^0-9]", "");
        String a = slug(reversed ? destination : start);
        String b = slug(reversed ? start : destination);
        return prefix + "_l" + floorNo + "_" + a + "_to_" + b;
    }

    /** Two forward docs are sufficient; reverse paths use reverse() on read. */
    private void readFirestore(boolean reversed, int version) {
        final String routeId = firestoreId(reversed);
        FirebaseFirestore.getInstance().collection("routes").document(routeId)
                .collection("routePoints").orderBy("order").get()
                .addOnSuccessListener(snapshot -> {
                    if (version != requestVersion || isFinishing() || isDestroyed()) return;
                    List<RouteMapView.RoutePoint> parsed = parse(snapshot);
                    if (parsed.size() < 2) {
                        if (!reversed) {
                            readFirestore(true, version);
                        } else {
                            routeState = routePoints.isEmpty()
                                    ? "No Firebase coordinates; map only"
                                    : "DEMO route; Firebase route not found";
                            refreshStatus();
                        }
                        return;
                    }
                    if (reversed) Collections.reverse(parsed);
                    applyRoute(parsed, true);
                })
                .addOnFailureListener(e -> {
                    if (version != requestVersion || isFinishing() || isDestroyed()) return;
                    routeState = routePoints.isEmpty()
                            ? "Firestore unavailable; map only"
                            : "DEMO route; Firestore unavailable";
                    refreshStatus();
                });
    }

    private List<RouteMapView.RoutePoint> parse(QuerySnapshot snapshot) {
        List<RouteMapView.RoutePoint> result = new ArrayList<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            Object order = doc.get("order"), x = doc.get("x"), y = doc.get("y");
            if (!(order instanceof Number) || !(x instanceof Number) || !(y instanceof Number)) continue;
            double px = ((Number) x).doubleValue(), py = ((Number) y).doubleValue();
            if (!Double.isFinite(px) || !Double.isFinite(py)
                    || px < 0 || px > 1 || py < 0 || py > 1) continue;
            String name = doc.getString("name");
            result.add(new RouteMapView.RoutePoint(name == null ? "Point" : name,
                    ((Number) order).intValue(), px, py));
        }
        return result;
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityVisible = true;
        if (isLevel2()) { refreshStatus(); return; }
        checkPermissionsOnce();
        startAllowedFeatures();
    }

    @Override
    protected void onPause() {
        activityVisible = false;
        stopDiscovery();
        if (discoveryDialog != null) {
            discoveryDialog.dismiss();
            discoveryDialog = null;
        }
        uiHandler.removeCallbacks(staleBeaconTicker);
        stopBle();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        rotationRegistered = false;
        stepRegistered = false;
        super.onPause();
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkPermissionsOnce() {
        if (permissionsRequested) return;
        List<String> missing = new ArrayList<>();
        if (!granted(Manifest.permission.CAMERA)) missing.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stepSensor != null
                && !granted(Manifest.permission.ACTIVITY_RECOGNITION)) {
            missing.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        // Allow discovery/binding of a brand new beacon even when every MAC is blank.
        {   // Request COARSE + FINE together on Android 12+.
            if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)
                    || !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
                missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!granted(Manifest.permission.BLUETOOTH_SCAN)) missing.add(Manifest.permission.BLUETOOTH_SCAN);
                if (!granted(Manifest.permission.BLUETOOTH_CONNECT)) missing.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }
        permissionsRequested = true;
        if (!missing.isEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toArray(new String[0]), PERMISSION_REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST) startAllowedFeatures();
    }

    private void startAllowedFeatures() {
        if (granted(Manifest.permission.CAMERA)) bindCamera();
        if (sensorManager != null) {
            if (!rotationRegistered && rotationSensor != null) {
                rotationRegistered = sensorManager.registerListener(
                        this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
            }
            // IMPORTANT: if Physical Activity was granted after onResume,
            // this branch must register the detector later, not skip it.
            if (!stepRegistered && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                    || granted(Manifest.permission.ACTIVITY_RECOGNITION))) {
                Sensor selected = stepSensor != null ? stepSensor : fallbackMotionSensor;
                if (selected != null) {
                    stepRegistered = sensorManager.registerListener(
                            this, selected, SensorManager.SENSOR_DELAY_NORMAL);
                }
            }
        }
        if (!discovering) startBle();
        refreshStatus();
    }

    private void bindCamera() {
        if (cameraBound) return;
        cameraBound = true;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
            } catch (Exception e) {
                cameraBound = false;
                cameraHint.setText(AppLanguage.t(this, "Camera unavailable: " + e.getClass().getSimpleName()));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] rotation = new float[9];
            float[] cameraAxes = new float[9];
            float[] orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            // Portrait, rear-camera navigation: forward is roughly device -Z
            // when the phone is upright, NOT the top edge of the device.
            boolean remapped = SensorManager.remapCoordinateSystem(rotation,
                    SensorManager.AXIS_X, SensorManager.AXIS_MINUS_Z, cameraAxes);
            SensorManager.getOrientation(remapped ? cameraAxes : rotation, orientation);
            float heading = wrap360((float) Math.toDegrees(orientation[0]));
            if (!headingReady) {
                phoneHeading = heading;
                headingReady = true;
            } else {
                phoneHeading = wrap360(phoneHeading + 0.20f * angleDelta(heading, phoneHeading));
            }
            mapView.setUserHeading(wrap360(phoneHeading - mapNorthOffset));
            updateDirectionArrow();
        } else if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR
                && event.values.length > 0 && event.values[0] > 0) {
            countStep();
        } else if (fallbackMotionSensor != null && event.sensor == fallbackMotionSensor
                && event.values.length >= 3) {
            // Coarse motion estimate for devices lacking TYPE_STEP_DETECTOR.
            double magnitude = Math.sqrt(event.values[0] * event.values[0]
                    + event.values[1] * event.values[1]
                    + event.values[2] * event.values[2]);
            long now = SystemClock.elapsedRealtime();
            if (magnitude < 1.1) motionBelowThreshold = true;
            if (motionBelowThreshold && magnitude > 2.7
                    && now - lastEstimatedStepTime > 430L) {
                motionBelowThreshold = false;
                lastEstimatedStepTime = now;
                countStep();
            }
        }
    }

    private void countStep() {
        if (!activityVisible || routePoints.size() < 2 || atDestination) return;
        stepsCount++;
        routeProgress = Math.min(0.97, routeProgress + METERS_PER_STEP / APPROX_ROUTE_METERS);
        positionMethod = "STEP ESTIMATE (not precise BLE position)";
        updatePositionAndArrow();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { /* Not required. */ }

    private void updatePositionAndArrow() {
        if (routePoints.size() < 2) {
            cameraArrow.setVisibility(View.INVISIBLE);
            cameraHint.setText(AppLanguage.t(this, "No route coordinates yet"));
            refreshStatus();
            return;
        }
        cameraArrow.setVisibility(View.VISIBLE);
        double total = 0;
        for (int i = 0; i < routePoints.size() - 1; i++) total += length(i, i + 1);
        if (total < 1e-9) return;
        double d = Math.max(0, Math.min(1, routeProgress)) * total;
        int segment = routePoints.size() - 2;
        double t = 1;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            double leg = length(i, i + 1);
            if (d <= leg || i == routePoints.size() - 2) {
                segment = i;
                t = leg == 0 ? 0 : Math.min(1, d / leg);
                break;
            }
            d -= leg;
        }
        RouteMapView.RoutePoint a = routePoints.get(segment), b = routePoints.get(segment + 1);
        double x = a.x + t * (b.x - a.x), y = a.y + t * (b.y - a.y);
        mapView.setCurrentLocation("Estimated position", x, y);
        if (atDestination) {
            cameraArrow.setText(AppLanguage.t(this, "✓"));
            cameraArrow.setRotation(0);
            cameraHint.setText(AppLanguage.t(this, "At " + destination + " • BLE checkpoint confirmed"));
        } else {
            cameraArrow.setText(AppLanguage.t(this, "↑"));
            float currentLegBearing = bearing(a, b);
            float followingLegBearing = segment + 2 < routePoints.size()
                    ? bearing(b, routePoints.get(segment + 2)) : currentLegBearing;
            float turn = angleDelta(followingLegBearing, currentLegBearing);
            String maneuver = Math.abs(turn) < 30 ? "then continue straight"
                    : Math.abs(turn) > 150 ? "then turn around"
                      : turn > 0 ? "then turn right" : "then turn left";
            cameraHint.setText(AppLanguage.t(this, "Toward " + b.name + " • " + maneuver));
            updateDirectionArrow();
        }
        refreshStatus();
    }

    private double length(int a, int b) {
        RouteMapView.RoutePoint p = routePoints.get(a), q = routePoints.get(b);
        return Math.hypot((q.x - p.x) * MAP_ASPECT, q.y - p.y);
    }

    private float bearing(RouteMapView.RoutePoint a, RouteMapView.RoutePoint b) {
        return wrap360((float) Math.toDegrees(
                Math.atan2((b.x - a.x) * MAP_ASPECT, -(b.y - a.y))));
    }

    private void updateDirectionArrow() {
        if (routePoints.size() < 2 || atDestination) return;
        double total = 0;
        for (int i = 0; i < routePoints.size() - 1; i++) total += length(i, i + 1);
        double remaining = total * routeProgress;
        int segment = routePoints.size() - 2;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            double leg = length(i, i + 1);
            if (remaining <= leg || i == routePoints.size() - 2) {
                segment = i;
                break;
            }
            remaining -= leg;
        }
        float routeBearing = bearing(routePoints.get(segment), routePoints.get(segment + 1));
        cameraArrow.setRotation(headingReady
                ? angleDelta(wrap360(routeBearing + mapNorthOffset), phoneHeading)
                : 0);
    }

    private static float wrap360(float degrees) {
        float result = degrees % 360;
        return result < 0 ? result + 360 : result;
    }

    private static float angleDelta(float target, float current) {
        float d = wrap360(target - current);
        return d > 180 ? d - 360 : d;
    }

    private String macForCheckpoint(String checkpoint) {
        if (prefs == null) return "";
        String saved = prefs.getString("mac_" + slug(checkpoint), "");
        if (saved != null && !saved.isEmpty()) return saved;
        switch (checkpoint) {
            case "Lift 1": return TropicBeaconConfig.LIFT_1_MAC;
            case "Lift 2": return TropicBeaconConfig.LIFT_2_MAC;
            case "Computer Lab 4": return TropicBeaconConfig.COMPUTER_LAB_4_MAC;
            default: return "";
        }
    }

    private boolean hasAnyBeaconConfigured() {
        return !macForCheckpoint("Lift 1").isEmpty()
                || !macForCheckpoint("Lift 2").isEmpty()
                || !macForCheckpoint("Computer Lab 4").isEmpty();
    }

    private boolean permittedForBle() {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return granted(Manifest.permission.BLUETOOTH_SCAN)
                    && granted(Manifest.permission.BLUETOOTH_CONNECT);
        }
        return true;
    }

    private void startBle() {
        // New floor navigation screen = fresh BLE scan scoped to the selected floor.
        // The Stampin Level 2/3 beacons are not installed/configured yet.
        if ("Stampin".equals(campus)) {
            if (stampinFloorScanner != null) {
                int f;
                try { f = Integer.parseInt(level.replaceAll("[^0-9]", "")); }
                catch (NumberFormatException e) { f = 0; }
                final int chosenFloor = f;
                stampinFloorScanner.start(campus, chosenFloor, value -> {
                    if (!activityVisible) return;
                    bleState = value;
                    refreshStatus();
                });
            }
            return;
        }
        if (scanning) return;
        if (!hasAnyBeaconConfigured()) {
            bleState = "BLE not configured for Tropic City";
            refreshStatus();
            return;
        }
        if (!permittedForBle()) {
            bleState = "BLE permissions required";
            refreshStatus();
            return;
        }
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                bleState = "Enable Bluetooth on your phone";
                refreshStatus();
                return;
            }
            bleScanner = adapter.getBluetoothLeScanner();
            if (bleScanner == null) {
                bleState = "BLE scanner unavailable";
                return;
            }
            List<ScanFilter> filters = new ArrayList<>();
            addFilter(filters, macForCheckpoint("Lift 1"));
            addFilter(filters, macForCheckpoint("Lift 2"));
            addFilter(filters, macForCheckpoint("Computer Lab 4"));
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L).build();
            bleScanner.startScan(filters, settings, scanCallback);
            scanning = true;
            uiHandler.removeCallbacks(staleBeaconTicker);
            uiHandler.postDelayed(staleBeaconTicker, 1200L);
            bleState = "Scanning configured Tropic City beacons";
        } catch (SecurityException e) {
            bleState = "BLE permission denied";
        } catch (IllegalArgumentException e) {
            bleState = "Check Tropic Beacon MAC format";
        } catch (RuntimeException e) {
            bleState = "BLE scan failed: " + e.getClass().getSimpleName();
        }
        refreshStatus();
    }

    private void addFilter(List<ScanFilter> filters, String mac) {
        if (mac != null && !mac.trim().isEmpty()) {
            filters.add(new ScanFilter.Builder().setDeviceAddress(mac.trim()).build());
        }
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            try {
                String mac = result.getDevice().getAddress();
                int rssi = result.getRssi();
                runOnUiThread(() -> handleRssi(mac, rssi));
            } catch (SecurityException ignored) { }
        }

        @Override
        public void onScanFailed(int errorCode) {
            runOnUiThread(() -> {
                scanning = false;
                bleState = "BLE scan error " + errorCode;
                refreshStatus();
            });
        }
    };

    private void stopBle() {
        if (stampinFloorScanner != null) stampinFloorScanner.stop();
        if (scanning && bleScanner != null) {
            try { bleScanner.stopScan(scanCallback); }
            catch (RuntimeException ignored) { }
        }
        scanning = false;
        bleScanner = null;
        uiHandler.removeCallbacks(staleBeaconTicker);
    }

    private void handleRssi(String mac, int raw) {
        if (mac == null || !hasAnyBeaconConfigured()) return;
        String checkpoint = checkpointForMac(mac);
        if (checkpoint.isEmpty()) return;
        Double last = signalRssi.get(checkpoint);
        double smooth = last == null ? raw : 0.55 * raw + 0.45 * last;
        signalRssi.put(checkpoint, smooth);
        signalLastSeen.put(checkpoint, SystemClock.elapsedRealtime());

        String strongest = "";
        double bestRssi = -200;
        long now = SystemClock.elapsedRealtime();
        for (Map.Entry<String, Double> e : signalRssi.entrySet()) {
            Long lastSeen = signalLastSeen.get(e.getKey());
            if (lastSeen != null && now - lastSeen <= TropicBeaconConfig.STALE_AFTER_MS
                    && e.getValue() > bestRssi) {
                strongest = e.getKey();
                bestRssi = e.getValue();
            }
        }
        if (!strongest.isEmpty() && bestRssi >= TropicBeaconConfig.NEAR_RSSI_DBM) {
            if (!checkpoint.equals(strongest)) {
                // Only advertisements from the winning beacon count toward
                // the consecutive-packet confirmation threshold.
                nearCandidate = "";
                nearSamples = 0;
            } else if (strongest.equals(nearCandidate)) {
                nearSamples++;
            } else {
                nearCandidate = strongest;
                nearSamples = 1;
            }
            // Require multiple beacon advertisements and route progress before arrival.
            if (nearSamples >= TropicBeaconConfig.CONFIRM_SAMPLES
                    && routePoints.size() >= 2 && !strongest.equals(confirmedCheckpoint)) {
                if (strongest.equals(start) && routeProgress < 0.2) {
                    routeProgress = 0;
                    confirmedCheckpoint = strongest;
                    positionMethod = "BLE CHECKPOINT: " + strongest;
                    updatePositionAndArrow();
                } else if (strongest.equals(destination) && routeProgress >= 0.65) {
                    confirmArrivalAt(strongest);
                } else if (strongest.equals(destination) && !arrivalPromptShown) {
                    // A phone carried to the endpoint without reliable step samples
                    // cannot be auto-teleported: require explicit human confirmation.
                    arrivalPromptShown = true;
                    // Capture the winning BLE checkpoint in an immutable local
                    // variable; Java lambdas cannot reference a reassigned local.
                    final String checkpointForConfirmation = strongest;
                    new AlertDialog.Builder(this)
                            .setTitle(AppLanguage.t(this, "检测到目的地的 BLE Beacon"))
                            .setMessage(AppLanguage.t(this, "信号显示你可能靠近 " + destination
                                    + "，但步数不足，无法自动确认位置。你是否实际站在该地点？"))
                            .setPositiveButton(AppLanguage.t(this, "我确实到了"), (d, w) -> confirmArrivalAt(checkpointForConfirmation))
                            .setNegativeButton(AppLanguage.t(this, "继续导航"), null)
                            .show();
                }
            }
            bleState = String.format(Locale.US, "BLE detected: %s (%.0f dBm)", strongest, bestRssi);
        } else {
            nearCandidate = "";
            nearSamples = 0;
            bleState = "BLE scanning; no nearby confirmed checkpoint";
        }
        refreshStatus();
    }

    private void confirmArrivalAt(String checkpoint) {
        routeProgress = 1.0;
        atDestination = true;
        confirmedCheckpoint = checkpoint;
        positionMethod = "BLE CHECKPOINT: " + checkpoint;
        updatePositionAndArrow();
    }

    private String checkpointForMac(String mac) {
        if (mac.equalsIgnoreCase(macForCheckpoint("Lift 1"))
                && !macForCheckpoint("Lift 1").isEmpty()) return "Lift 1";
        if (mac.equalsIgnoreCase(macForCheckpoint("Lift 2"))
                && !macForCheckpoint("Lift 2").isEmpty()) return "Lift 2";
        if (mac.equalsIgnoreCase(macForCheckpoint("Computer Lab 4"))
                && !macForCheckpoint("Computer Lab 4").isEmpty()) return "Computer Lab 4";
        return "";
    }

    // ==============================================================
    // SET UP A REAL, FIXED BEACON CHECKPOINT (ONE-TIME BINDING)
    // ==============================================================

    private void chooseCheckpointToBind() {
        final String[] checkpoints = {"Lift 1", "Lift 2", "Computer Lab 4"};
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "将 Beacon 安装在哪个固定地点？"))
                .setItems(AppLanguage.options(this, checkpoints), (dialog, which) -> discoverBeacons(checkpoints[which]))
                .setNegativeButton(AppLanguage.t(this, "取消"), null)
                .show();
    }

    private void discoverBeacons(String checkpoint) {
        if (!permittedForBle()) {
            Toast.makeText(this,AppLanguage.t(this, "请先允许蓝牙和定位权限，再按一次绑定按钮"), Toast.LENGTH_LONG).show();
            askBlePermissions();
            return;
        }
        BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        try {
            if (adapter == null || !adapter.isEnabled()) {
                Toast.makeText(this,AppLanguage.t(this, "请先打开手机蓝牙"), Toast.LENGTH_LONG).show();
                return;
            }
            stopBle();
            stopDiscovery();
            bleScanner = adapter.getBluetoothLeScanner();
            if (bleScanner == null) return;
            discoveryTarget = checkpoint;
            discoveryRssi.clear();
            discoveryNames.clear();
            displayedDeviceMacs.clear();
            ListView list = new ListView(this);
            discoveryAdapter = new ArrayAdapter<>(this,
                    android.R.layout.simple_list_item_1, new ArrayList<>());
            list.setAdapter(discoveryAdapter);
            discoveryDialog = new AlertDialog.Builder(this)
                    .setTitle(AppLanguage.t(this, "扫描附近 BLE：选择安装在 " + checkpoint + " 的那颗"))
                    .setView(list)
                    .setNegativeButton(AppLanguage.t(this, "取消"), (d, w) -> { })
                    .create();
            list.setOnItemClickListener((parent, view, position, id) -> {
                if (position < 0 || position >= displayedDeviceMacs.size()) return;
                String mac = displayedDeviceMacs.get(position);
                bindMacToCheckpoint(discoveryTarget, mac);
                discoveryDialog.dismiss();
            });
            discoveryDialog.setOnDismissListener(d -> {
                stopDiscovery();
                discoveryDialog = null;
                if (activityVisible) startBle();
            });
            discoveryDialog.show();
            discovering = true;
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L)
                    .build();
            bleScanner.startScan(null, settings, discoveryCallback);
        } catch (SecurityException e) {
            bleState = "Need Bluetooth permissions";
            refreshStatus();
            if (discoveryDialog != null) discoveryDialog.dismiss();
        } catch (RuntimeException e) {
            bleState = "Discovery error: " + e.getClass().getSimpleName();
            refreshStatus();
            if (discoveryDialog != null) discoveryDialog.dismiss();
        }
    }

    private void askBlePermissions() {
        List<String> request = new ArrayList<>();
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION))
            request.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION))
            request.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!granted(Manifest.permission.BLUETOOTH_SCAN))
                request.add(Manifest.permission.BLUETOOTH_SCAN);
            if (!granted(Manifest.permission.BLUETOOTH_CONNECT))
                request.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (!request.isEmpty()) ActivityCompat.requestPermissions(
                this, request.toArray(new String[0]), PERMISSION_REQUEST);
    }

    private final ScanCallback discoveryCallback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, ScanResult result) {
            if (!discovering || result == null || result.getDevice() == null) return;
            try {
                String mac = result.getDevice().getAddress();
                String name = result.getScanRecord() == null ? null
                        : result.getScanRecord().getDeviceName();
                if (mac != null) runOnUiThread(() -> recordFoundDevice(mac,
                        name == null ? "BLE device" : name, result.getRssi()));
            } catch (SecurityException ignored) { }
        }
        @Override public void onScanFailed(int errorCode) {
            runOnUiThread(() -> {
                Toast.makeText(CampusRouteActivity.this,AppLanguage.t(CampusRouteActivity.this, "BLE discovery failed: " + errorCode), Toast.LENGTH_LONG).show();
                stopDiscovery();
            });
        }
    };

    private void recordFoundDevice(String mac, String name, int rssi) {
        if (!discovering || discoveryAdapter == null) return;
        discoveryRssi.put(mac, rssi);
        discoveryNames.put(mac, name);
        long now = SystemClock.elapsedRealtime();
        if (now - lastDiscoveryUiUpdate < 350L) return;
        lastDiscoveryUiUpdate = now;
        List<String> macs = new ArrayList<>(discoveryRssi.keySet());
        Collections.sort(macs, (a, b) -> Integer.compare(discoveryRssi.get(b), discoveryRssi.get(a)));
        displayedDeviceMacs.clear();
        discoveryAdapter.clear();
        for (int i = 0; i < Math.min(30, macs.size()); i++) {
            String id = macs.get(i);
            displayedDeviceMacs.add(id);
            discoveryAdapter.add(String.format(Locale.US, "%s   %d dBm\n%s",
                    discoveryNames.get(id), discoveryRssi.get(id), id));
        }
        discoveryAdapter.notifyDataSetChanged();
    }

    private void bindMacToCheckpoint(String checkpoint, String mac) {
        SharedPreferences.Editor edit = prefs.edit();
        // Do not silently map the same BLE device to multiple physical rooms.
        for (String location : new String[]{"Lift 1", "Lift 2", "Computer Lab 4"}) {
            if (mac.equalsIgnoreCase(macForCheckpoint(location)))
                edit.remove("mac_" + slug(location));
        }
        edit.putString("mac_" + slug(checkpoint), mac);
        edit.apply();
        signalRssi.clear();
        signalLastSeen.clear();
        nearCandidate = "";
        nearSamples = 0;
        confirmedCheckpoint = "";
        Toast.makeText(this,AppLanguage.t(this, "已将 " + mac + " 绑定到 " + checkpoint
                + "；Beacon 必须实际固定在这里"), Toast.LENGTH_LONG).show();
        bleState = "Bound " + checkpoint + " (" + mac + ")";
        refreshStatus();
    }

    private void stopDiscovery() {
        if (discovering && bleScanner != null) {
            try { bleScanner.stopScan(discoveryCallback); }
            catch (RuntimeException ignored) { }
        }
        discovering = false;
    }

    private void showCalibrationDialog() {
        if (!headingReady || routePoints.size() < 2) {
            Toast.makeText(this,AppLanguage.t(this, "请先等待路线和手机方向感应器"), Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "校准相机箭头"))
                .setMessage(AppLanguage.t(this, "站在校园走廊，拿稳手机，把相机对准红色路线的前进方向，然后点击校准；这不是寻找 Beacon 的方向。"))
                .setNegativeButton(AppLanguage.t(this, "取消"), null)
                .setPositiveButton(AppLanguage.t(this, "校准"), (d, w) -> {
                    int i = activeSegmentIndex();
                    float routeBearing = bearing(routePoints.get(i), routePoints.get(i + 1));
                    mapNorthOffset = wrap360(phoneHeading - routeBearing);
                    prefs.edit().putFloat(PREF_MAP_NORTH, mapNorthOffset).apply();
                    mapView.setUserHeading(wrap360(phoneHeading - mapNorthOffset));
                    updateDirectionArrow();
                    Toast.makeText(this,AppLanguage.t(this, "方向已校准；箭头指向路线下一段"), Toast.LENGTH_LONG).show();
                }).show();
    }

    private int activeSegmentIndex() {
        if (routePoints.size() < 2) return 0;
        double total = 0;
        for (int i = 0; i < routePoints.size() - 1; i++) total += length(i, i + 1);
        double left = total * routeProgress;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            double len = length(i, i + 1);
            if (left <= len || i == routePoints.size() - 2) return i;
            left -= len;
        }
        return routePoints.size() - 2;
    }

    private void refreshStatus() {
        if (statusView == null) return;
        if (isLevel2()) {
            statusView.setText(routeState);
            boolean confirmed = Level2LocalRoutes.hasUserRoute(this, level2Room());
            mapOverlay.setText(confirmed
                    ? level2Text("Level 2 • user-saved route • no live BLE tracking",
                            "2 楼 · 用户保存的路线 · 无实时 BLE 追踪",
                            "Aras 2 · laluan disimpan pengguna · tiada penjejakan BLE langsung")
                    : level2Text("Level 2 • floorplan route DRAFT • check on site • no live BLE",
                            "2 楼 · 地图路线草图 · 请现场核对 · 无实时 BLE",
                            "Aras 2 · laluan DRAF peta · semak di lokasi · tiada BLE langsung"));
            cameraCaption.setText(level2Text("Level 2 floor map", "2 楼平面图", "Peta Aras 2"));
            return;
        }
        String stepStatus = stepSensor == null && fallbackMotionSensor == null
                ? "no motion sensor"
                : Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && !granted(Manifest.permission.ACTIVITY_RECOGNITION)
                  ? "allow Physical Activity"
                  : stepsCount + (stepSensor == null ? " estimated steps" : " steps");
        statusView.setText(AppLanguage.t(this, routeState + "\n" + bleState + " • " + stepStatus));
        mapOverlay.setText(AppLanguage.t(this, String.format(Locale.US,
                "Blue arrow: %s • progress ~%.0f%%",
                positionMethod,
                routeProgress * 100)));
        cameraCaption.setText(AppLanguage.t(this, "CAMERA • 2D direction overlay"));
    }
}
