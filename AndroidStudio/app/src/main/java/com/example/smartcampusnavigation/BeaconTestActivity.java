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
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class BeaconTestActivity extends LanguageActivity {

    // =====================================================
    // ANDROID LAB BEACON
    // =====================================================

    // Stampin: B1 Lift, B2 First Turn, B3 Second Turn, B4 Android Lab.
    // Tropic City uses its separate legacy test assignments when devices are relocated.
    // B4 Android Lab, not the former B2 teardrop. Keep test labels consistent with navigation.
    private static final String STAMPIN_ANDROID_LAB_MAC = DualBeaconScanner.LAB_MAC;
    private static final String STAMPIN_FIRST_TURN_MAC = DualBeaconScanner.FIRST_TURN_MAC;
    private static final String STAMPIN_LIFT_MAC = DualBeaconScanner.LIFT_MAC;
    private String stampinB3Mac() { return DualBeaconScanner.getSecondTurnMac(this); }
    private static final String TROPIC_LAB4_MAC = "02:00:00:00:04:02"; // Same portable lab beacon; move to Tropic for Tropic tests
    private static final String TROPIC_LIFT_MAC = "02:00:00:00:04:01";

    // Default to Stampin; use the campus toggle when the beacons are moved.
    private boolean tropicMode = false;
    private String labMac = STAMPIN_ANDROID_LAB_MAC;
    private String liftMac = STAMPIN_LIFT_MAC;


    // =====================================================
    // LIFT BEACON
    // FSC-BP108B at Level 4 Lift
    // =====================================================

    // Lift MAC is selected by campus mode above.


    // =====================================================
    // RSSI AT 1 METRE
    // =====================================================

    private static final int TX_POWER_AT_1M =
            -75;


    private static final double PATH_LOSS_EXPONENT =
            2.0;


    private static final int REQUEST_BLUETOOTH =
            2001;


    // Beacon must disappear for 8 seconds
    // before showing Out of Range
    private static final long BEACON_LOST_TIMEOUT =
            8000;


    // UI refresh speed
    private static final long UI_UPDATE_INTERVAL =
            120;


    // =====================================================
    // UI
    // =====================================================

    private android.widget.RadioGroup rgCampus;
    private TextView txtBeaconAName;
    private TextView txtBeaconBName;
    private TextView txtBeaconAMac;
    private TextView txtBeaconBMac;
    private TextView txtGuide;

    private TextView txtScanStatus;

    private TextView txtAndroidLabRssi;
    private TextView txtAndroidLabDistance;

    private TextView txtLiftRssi;
    private TextView txtLiftDistance;

    private TextView txtCurrentArea;
    private TextView txtPositionStatus;

    private BeaconTrackView beaconTrackView;


    // =====================================================
    // BLUETOOTH
    // =====================================================

    private BluetoothAdapter bluetoothAdapter;

    private BluetoothLeScanner bluetoothLeScanner;


    private boolean scanning = false;

    private boolean pageActive = false;


    // =====================================================
    // RSSI DATA
    // =====================================================

    private Double androidLabSmoothedRssi = null;

    private Double liftSmoothedRssi = null;
    private Double firstTurnSmoothedRssi = null;
    private long firstTurnLastSeen = 0;
    private Double secondTurnSmoothedRssi = null;
    private long secondTurnLastSeen = 0;
    private String beaconTestGuideBase = "";


    private long androidLabLastSeen = 0;

    private long liftLastSeen = 0;


    private long lastUiUpdate = 0;


    // 0 = Android Lab
    // 1 = Lift
    private float currentProgress =
            0.5f;


    private final Handler handler =
            new Handler(
                    Looper.getMainLooper()
            );


    // =====================================================
    // ON CREATE
    // =====================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);


        setContentView(
                R.layout.activity_beacon_test
        );


        rgCampus = findViewById(R.id.rgCampus);
        txtBeaconAName = findViewById(R.id.txtBeaconAName);
        txtBeaconBName = findViewById(R.id.txtBeaconBName);
        txtBeaconAMac = findViewById(R.id.txtBeaconAMac);
        txtBeaconBMac = findViewById(R.id.txtBeaconBMac);
        txtGuide = findViewById(R.id.txtGuide);
        rgCampus.setOnCheckedChangeListener((group, checkedId) -> {
            boolean nextTropic = checkedId == R.id.rbTropic;
            if (tropicMode != nextTropic) {
                switchCampus(nextTropic);
            }
        });

        // =================================================
        // CONNECT XML
        // =================================================

        txtScanStatus =
                findViewById(
                        R.id.txtScanStatus
                );


        txtAndroidLabRssi =
                findViewById(
                        R.id.txtAndroidLabRssi
                );


        txtAndroidLabDistance =
                findViewById(
                        R.id.txtAndroidLabDistance
                );


        txtLiftRssi =
                findViewById(
                        R.id.txtLiftRssi
                );


        txtLiftDistance =
                findViewById(
                        R.id.txtLiftDistance
                );


        txtCurrentArea =
                findViewById(
                        R.id.txtCurrentArea
                );


        txtPositionStatus =
                findViewById(
                        R.id.txtPositionStatus
                );


        beaconTrackView =
                findViewById(
                        R.id.beaconTrackView
                );

        updateCampusLabels();


        // =================================================
        // BLUETOOTH MANAGER
        // =================================================

        BluetoothManager bluetoothManager =
                (BluetoothManager)
                        getSystemService(
                                BLUETOOTH_SERVICE
                        );


        if (bluetoothManager == null) {

            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: Bluetooth unavailable"
            ));

            return;
        }


        bluetoothAdapter =
                bluetoothManager.getAdapter();


        if (bluetoothAdapter == null) {

            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: Bluetooth not supported"
            ));


            Toast.makeText(
                    this,AppLanguage.t(this, "This phone does not support Bluetooth."),
                    Toast.LENGTH_LONG
            ).show();
        }
    }


    private String nameA() {
        return tropicMode ? "Computer Lab 4" : "Android Lab";
    }

    private String nameB() {
        return tropicMode ? "Lift 1 / Lift 2" : "Lift";
    }

    private void updateCampusLabels() {
        txtBeaconAName.setText(AppLanguage.t(this, nameA() + " Beacon"));
        txtBeaconBName.setText(AppLanguage.t(this, nameB() + " Beacon"));
        txtBeaconAMac.setText(AppLanguage.t(this, labMac));
        txtBeaconBMac.setText(AppLanguage.t(this, liftMac));
        beaconTestGuideBase = tropicMode
                ? "Tropic City L6: place the rectangular beacon at Lift 1/2 and "
                  + "the teardrop beacon at Computer Lab 4. Move both devices here to test."
                : "Stampin L4: B1 Lift, B2 First Turn, B3 Second Turn, B4 Android Lab. "
                  + "BLE checkpoint proximity is approximate, not exact XY location.";
        updateSecondTurnGuide();
        beaconTrackView.setEndpointLabels(tropicMode ? "LAB 4" : "ANDROID LAB",
                tropicMode ? "LIFT 1/2" : "LIFT");
    }

    // Preserve the existing BLE Test UI while naming Stampin B2 and B3 correctly.
    private void updateSecondTurnGuide() {
        if (txtGuide == null) return;
        if (tropicMode) {
            txtGuide.setText(AppLanguage.t(this, beaconTestGuideBase));
            return;
        }
        boolean recent = secondTurnSmoothedRssi != null &&
                System.currentTimeMillis() - secondTurnLastSeen < BEACON_LOST_TIMEOUT;
        String state = recent
                ? String.format(Locale.US, "%.1f dBm (seen recently)", secondTurnSmoothedRssi)
                : "waiting for signal";
        boolean firstRecent = firstTurnSmoothedRssi != null &&
                System.currentTimeMillis() - firstTurnLastSeen < BEACON_LOST_TIMEOUT;
        String firstState = firstRecent
                ? String.format(Locale.US, "%.1f dBm (seen recently)", firstTurnSmoothedRssi)
                : "waiting for signal";
        txtGuide.setText(AppLanguage.t(this, beaconTestGuideBase + "\nB2 First Turn: " + firstState +
                "\nB3 Second Turn (" + stampinB3Mac() + "): " + state));
    }

    private void switchCampus(boolean newTropic) {
        stopBleScan();
        handler.removeCallbacks(beaconStatusChecker);
        tropicMode = newTropic;
        labMac = tropicMode ? TROPIC_LAB4_MAC : STAMPIN_ANDROID_LAB_MAC;
        liftMac = tropicMode ? TROPIC_LIFT_MAC : STAMPIN_LIFT_MAC;
        androidLabSmoothedRssi = null;
        liftSmoothedRssi = null;
        firstTurnSmoothedRssi = null;
        firstTurnLastSeen = 0;
        secondTurnSmoothedRssi = null;
        secondTurnLastSeen = 0;
        androidLabLastSeen = 0;
        liftLastSeen = 0;
        lastUiUpdate = 0;
        currentProgress = 0.5f;
        beaconTrackView.setProgress(currentProgress);
        txtAndroidLabRssi.setText(AppLanguage.t(this, "RSSI: --"));
        txtLiftRssi.setText(AppLanguage.t(this, "RSSI: --"));
        txtAndroidLabDistance.setText(AppLanguage.t(this, "Distance: --"));
        txtLiftDistance.setText(AppLanguage.t(this, "Distance: --"));
        txtCurrentArea.setText(AppLanguage.t(this, "Current Area: Detecting..."));
        txtPositionStatus.setText(AppLanguage.t(this, "Waiting for BLE signals..."));
        txtScanStatus.setText(AppLanguage.t(this, "Status: Switching campus..."));
        updateCampusLabels();
        if (pageActive) checkPermissionsAndStart();
    }

    // =====================================================
    // AUTO START WHEN PAGE OPENS
    // =====================================================

    @Override
    protected void onResume() {

        super.onResume();


        pageActive = true;


        checkPermissionsAndStart();
    }


    // =====================================================
    // AUTO STOP WHEN PAGE CLOSES
    // =====================================================

    @Override
    protected void onPause() {

        pageActive = false;


        stopBleScan();


        handler.removeCallbacks(
                beaconStatusChecker
        );


        super.onPause();
    }


    // =====================================================
    // PERMISSIONS
    // =====================================================

    private void checkPermissionsAndStart() {

        if (bluetoothAdapter == null) {

            return;
        }


        // Android 12+
        if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.S) {


            boolean scanPermission =
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.BLUETOOTH_SCAN
                    )
                            ==
                            PackageManager.PERMISSION_GRANTED;


            boolean connectPermission =
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.BLUETOOTH_CONNECT
                    )
                            ==
                            PackageManager.PERMISSION_GRANTED;


            boolean locationPermission =
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED;
            boolean coarsePermission =
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED;


            if (
                    !scanPermission
                            ||
                            !connectPermission
                            ||
                            !locationPermission
                            || !coarsePermission
            ) {


                ActivityCompat.requestPermissions(
                        this,

                        new String[]{

                                Manifest.permission.BLUETOOTH_SCAN,

                                Manifest.permission.BLUETOOTH_CONNECT,

                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION

                        },

                        REQUEST_BLUETOOTH
                );


                return;
            }
        }


        // Android 11 and below
        else {

            if (
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.ACCESS_FINE_LOCATION
                    )
                            !=
                            PackageManager.PERMISSION_GRANTED
            ) {


                ActivityCompat.requestPermissions(
                        this,

                        new String[]{
                                Manifest.permission.ACCESS_FINE_LOCATION
                        },

                        REQUEST_BLUETOOTH
                );


                return;
            }
        }


        startBleScan();
    }


    // =====================================================
    // PERMISSION RESULT
    // =====================================================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {


        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );


        if (requestCode !=
                REQUEST_BLUETOOTH) {

            return;
        }


        boolean granted =
                grantResults.length > 0;


        for (int result : grantResults) {

            if (
                    result !=
                            PackageManager.PERMISSION_GRANTED
            ) {

                granted = false;

                break;
            }
        }


        if (granted) {

            startBleScan();

        } else {

            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: Permission denied"
            ));


            Toast.makeText(
                    this,AppLanguage.t(this, "Bluetooth and Location permissions are required."),
                    Toast.LENGTH_LONG
            ).show();
        }
    }


    // =====================================================
    // START SCANNING BOTH BEACONS
    // =====================================================

    private void startBleScan() {

        if (!pageActive) {

            return;
        }


        if (scanning) {

            return;
        }


        try {

            // Android 12+
            if (
                    Build.VERSION.SDK_INT >=
                            Build.VERSION_CODES.S
                            &&
                            ActivityCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.BLUETOOTH_CONNECT
                            )
                                    !=
                                    PackageManager.PERMISSION_GRANTED
            ) {

                return;
            }


            if (!bluetoothAdapter.isEnabled()) {

                txtScanStatus.setText(AppLanguage.t(this, 
                        "Status: Please turn on Bluetooth"
                ));

                return;
            }


            bluetoothLeScanner =
                    bluetoothAdapter.getBluetoothLeScanner();


            if (bluetoothLeScanner == null) {

                txtScanStatus.setText(AppLanguage.t(this, 
                        "Status: BLE scanner unavailable"
                ));

                return;
            }


            if (
                    Build.VERSION.SDK_INT >=
                            Build.VERSION_CODES.S
                            &&
                            ActivityCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.BLUETOOTH_SCAN
                            )
                                    !=
                                    PackageManager.PERMISSION_GRANTED
            ) {

                return;
            }


            // =================================================
            // FILTER TWO BEACONS
            // =================================================

            List<ScanFilter> filters =
                    new ArrayList<>();


            // Only add a valid MAC: Tropic Lab4 has no configured device.
            if (labMac != null && !labMac.trim().isEmpty()) {
                filters.add(new ScanFilter.Builder()
                        .setDeviceAddress(labMac).build());
            }


            // Lift Beacon
            filters.add(
                    new ScanFilter.Builder()

                            .setDeviceAddress(
                                    liftMac
                            )

                            .build()
            );


            // Stampin: include both B2 First Turn and B3 Second Turn.
            if (!tropicMode) {
                filters.add(new ScanFilter.Builder()
                        .setDeviceAddress(STAMPIN_FIRST_TURN_MAC).build());
                filters.add(new ScanFilter.Builder()
                        .setDeviceAddress(stampinB3Mac()).build());
            }

            // =================================================
            // FAST BLE SCAN
            // =================================================

            ScanSettings.Builder settingsBuilder =
                    new ScanSettings.Builder()

                            .setScanMode(
                                    ScanSettings
                                            .SCAN_MODE_LOW_LATENCY
                            )

                            .setReportDelay(0);


            if (
                    Build.VERSION.SDK_INT >=
                            Build.VERSION_CODES.M
            ) {

                settingsBuilder
                        .setCallbackType(
                                ScanSettings
                                        .CALLBACK_TYPE_ALL_MATCHES
                        )

                        .setMatchMode(
                                ScanSettings
                                        .MATCH_MODE_AGGRESSIVE
                        );
            }


            ScanSettings settings =
                    settingsBuilder.build();


            scanning = true;


            txtScanStatus.setText(AppLanguage.t(this, 
                    labMac.isEmpty() ? "Status: Scanning " + nameB() + " only..."
                            : "Status: Scanning " + nameA() + " + " + nameB() + "..."
            ));


            bluetoothLeScanner.startScan(

                    filters,

                    settings,

                    scanCallback

            );


            // =================================================
            // CHECK CONNECTION EVERY SECOND
            // =================================================

            handler.removeCallbacks(
                    beaconStatusChecker
            );


            handler.post(
                    beaconStatusChecker
            );


        } catch (SecurityException e) {

            scanning = false;


            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: Bluetooth permission error"
            ));


        } catch (Exception e) {

            scanning = false;


            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: BLE error"
            ));


            Toast.makeText(
                    this,AppLanguage.t(this, "BLE Error: "
                            + e.getMessage()),
                    Toast.LENGTH_LONG
            ).show();
        }
    }


    // =====================================================
    // BLE CALLBACK
    // =====================================================

    private final ScanCallback scanCallback =
            new ScanCallback() {


                @Override
                public void onScanResult(
                        int callbackType,
                        ScanResult result) {


                    super.onScanResult(
                            callbackType,
                            result
                    );


                    if (
                            result == null
                                    ||
                                    result.getDevice() == null
                    ) {

                        return;
                    }


                    try {

                        if (
                                Build.VERSION.SDK_INT >=
                                        Build.VERSION_CODES.S
                                        &&
                                        ActivityCompat.checkSelfPermission(
                                                BeaconTestActivity.this,
                                                Manifest.permission.BLUETOOTH_CONNECT
                                        )
                                                !=
                                                PackageManager.PERMISSION_GRANTED
                        ) {

                            return;
                        }


                        String address =
                                result
                                        .getDevice()
                                        .getAddress();


                        if (address == null) {

                            return;
                        }


                        int rssi =
                                result.getRssi();


                        long now =
                                System.currentTimeMillis();


                        // =================================================
                        // ANDROID LAB
                        // =================================================

                        if (
                                address.equalsIgnoreCase(
                                        labMac
                                )
                        ) {


                            androidLabLastSeen =
                                    now;


                            androidLabSmoothedRssi =
                                    smoothRssi(

                                            androidLabSmoothedRssi,

                                            rssi
                                    );
                        }


                        // =================================================
                        // LIFT
                        // =================================================

                        else if (
                                address.equalsIgnoreCase(
                                        liftMac
                                )
                        ) {


                            liftLastSeen =
                                    now;


                            liftSmoothedRssi =
                                    smoothRssi(

                                            liftSmoothedRssi,

                                            rssi
                                    );
                        }


                        else if (!tropicMode && address.equalsIgnoreCase(STAMPIN_FIRST_TURN_MAC)) {
                            firstTurnLastSeen = now;
                            firstTurnSmoothedRssi = smoothRssi(firstTurnSmoothedRssi, rssi);
                        }
                        else if (!tropicMode && address.equalsIgnoreCase(stampinB3Mac())) {
                            secondTurnLastSeen = now;
                            secondTurnSmoothedRssi = smoothRssi(secondTurnSmoothedRssi, rssi);
                        }

                        // =================================================
                        // FAST UI UPDATE
                        // =================================================

                        if (
                                now
                                        -
                                        lastUiUpdate
                                        >=
                                        UI_UPDATE_INTERVAL
                        ) {


                            lastUiUpdate =
                                    now;


                            runOnUiThread(() -> {

                                updatePosition();

                            });
                        }


                    } catch (
                            SecurityException ignored
                    ) {

                    }
                }


                @Override
                public void onScanFailed(
                        int errorCode) {


                    super.onScanFailed(
                            errorCode
                    );


                    scanning =
                            false;


                    runOnUiThread(() -> {

                        txtScanStatus.setText(AppLanguage.t(BeaconTestActivity.this, 
                                "Status: Scan failed "
                                        + errorCode
                        ));

                    });
                }
            };


    // =====================================================
    // RSSI SMOOTHING
    // =====================================================

    private double smoothRssi(
            Double oldValue,
            int newValue) {


        if (oldValue == null) {

            return newValue;
        }


        // 60% new signal
        // 40% previous signal
        //
        // Faster response while walking

        return

                (0.60 * newValue)

                        +

                        (0.40 * oldValue);
    }


    // =====================================================
    // DISTANCE ESTIMATION
    // =====================================================

    private double calculateDistance(
            double rssi) {


        double distance =
                Math.pow(

                        10.0,

                        (
                                TX_POWER_AT_1M
                                        -
                                        rssi
                        )

                                /

                                (
                                        10.0
                                                *
                                                PATH_LOSS_EXPONENT
                                )
                );


        if (distance > 30) {

            distance =
                    30;
        }


        return distance;
    }


    // =====================================================
    // CALCULATE CURRENT POSITION
    // =====================================================

    private void updatePosition() {

        long now =
                System.currentTimeMillis();


        // =================================================
        // CHECK ANDROID LAB
        // =================================================

        boolean androidLabAvailable =

                androidLabSmoothedRssi != null

                        &&

                        now - androidLabLastSeen
                                <
                                BEACON_LOST_TIMEOUT;


        // =================================================
        // CHECK LIFT
        // =================================================

        boolean liftAvailable =

                liftSmoothedRssi != null

                        &&

                        now - liftLastSeen
                                <
                                BEACON_LOST_TIMEOUT;


        // =================================================
        // ANDROID LAB DISPLAY
        // =================================================

        double androidDistance =
                -1;


        if (androidLabAvailable) {


            androidDistance =
                    calculateDistance(
                            androidLabSmoothedRssi
                    );


            txtAndroidLabRssi.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "RSSI: %.1f dBm",

                            androidLabSmoothedRssi
                    )
            ));


            txtAndroidLabDistance.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "Distance: %.2f m",

                            androidDistance
                    )
            ));


        } else {


            txtAndroidLabRssi.setText(AppLanguage.t(this, 
                    "RSSI: --"
            ));


            txtAndroidLabDistance.setText(AppLanguage.t(this, 
                    "Distance: Out of range"
            ));
        }


        // =================================================
        // LIFT DISPLAY
        // =================================================

        double liftDistance =
                -1;


        if (liftAvailable) {


            liftDistance =
                    calculateDistance(
                            liftSmoothedRssi
                    );


            txtLiftRssi.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "RSSI: %.1f dBm",

                            liftSmoothedRssi
                    )
            ));


            txtLiftDistance.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "Distance: %.2f m",

                            liftDistance
                    )
            ));


        } else {


            txtLiftRssi.setText(AppLanguage.t(this, 
                    "RSSI: --"
            ));


            txtLiftDistance.setText(AppLanguage.t(this, 
                    "Distance: Out of range"
            ));
        }


        // =================================================
        // BOTH BEACONS AVAILABLE
        // =================================================

        if (
                androidLabAvailable
                        &&
                        liftAvailable
        ) {


            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: Both Beacons detected ✓"
            ));


            // =============================================
            // CALCULATE POSITION BETWEEN THEM
            // =============================================

            double totalDistance =
                    androidDistance
                            +
                            liftDistance;


            float targetProgress =
                    0.5f;


            if (totalDistance > 0) {


                targetProgress =
                        (float) (

                                androidDistance
                                        /
                                        totalDistance
                        );
            }


            targetProgress =
                    Math.max(

                            0.05f,

                            Math.min(
                                    0.95f,
                                    targetProgress
                            )
                    );


            // =============================================
            // SMOOTH BLUE DOT MOVEMENT
            // =============================================

            currentProgress =
                    currentProgress

                            +

                            (
                                    targetProgress
                                            -
                                            currentProgress
                            )

                                    *

                                    0.30f;


            beaconTrackView.setProgress(
                    currentProgress
            );


            // =============================================
            // CURRENT AREA
            // =============================================

            if (
                    currentProgress <=
                            0.25f
            ) {


                txtCurrentArea.setText(AppLanguage.t(this, 
                        "Current Area: " + nameA()
                ));


            } else if (
                    currentProgress >=
                            0.75f
            ) {


                txtCurrentArea.setText(AppLanguage.t(this, 
                        "Current Area: " + nameB()
                ));


            } else {


                txtCurrentArea.setText(AppLanguage.t(this, 
                        "Current Area: Corridor"
                ));
            }


            txtPositionStatus.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "Route Progress: %.0f%%",

                            currentProgress * 100
                    )
            ));


            return;
        }


        // =================================================
        // ONLY ANDROID LAB DETECTED
        // =================================================

        if (androidLabAvailable) {


            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: " + nameA() + " Beacon detected"
            ));


            // Slowly move to Android Lab
            currentProgress =
                    currentProgress

                            +

                            (
                                    0.08f
                                            -
                                            currentProgress
                            )

                                    *

                                    0.25f;


            beaconTrackView.setProgress(
                    currentProgress
            );


            txtCurrentArea.setText(AppLanguage.t(this, 
                    "Current Area: Near " + nameA()
            ));


            txtPositionStatus.setText(AppLanguage.t(this, 
                    "Searching for " + nameB() + " Beacon..."
            ));


            return;
        }


        // =================================================
        // ONLY LIFT DETECTED
        // =================================================

        if (liftAvailable) {


            txtScanStatus.setText(AppLanguage.t(this, 
                    "Status: " + nameB() + " Beacon detected"
            ));


            // Slowly move toward Lift
            currentProgress =
                    currentProgress

                            +

                            (
                                    0.92f
                                            -
                                            currentProgress
                            )

                                    *

                                    0.25f;


            beaconTrackView.setProgress(
                    currentProgress
            );


            txtCurrentArea.setText(AppLanguage.t(this, 
                    "Current Area: Near " + nameB()
            ));


            txtPositionStatus.setText(AppLanguage.t(this, 
                    "Searching for " + nameA() + " Beacon..."
            ));


            return;
        }


        // =================================================
        // NONE DETECTED
        // =================================================

        txtScanStatus.setText(AppLanguage.t(this, 
                "Status: Searching for Beacons..."
        ));


        txtCurrentArea.setText(AppLanguage.t(this, 
                "Current Area: Unknown"
        ));


        txtPositionStatus.setText(AppLanguage.t(this, 
                "Keeping last known position..."
        ));
    }


    // =====================================================
    // BEACON STATUS CHECKER
    // =====================================================

    private final Runnable beaconStatusChecker =
            new Runnable() {


                @Override
                public void run() {


                    if (!pageActive) {

                        return;
                    }


                    updatePosition();
                    updateSecondTurnGuide();

                    handler.postDelayed(
                            this,
                            1000
                    );
                }
            };


    // =====================================================
    // STOP BLE
    // =====================================================

    private void stopBleScan() {

        if (!scanning) {

            return;
        }


        scanning =
                false;


        try {

            if (
                    bluetoothLeScanner != null
            ) {


                if (
                        Build.VERSION.SDK_INT >=
                                Build.VERSION_CODES.S
                                &&
                                ActivityCompat.checkSelfPermission(
                                        this,
                                        Manifest.permission.BLUETOOTH_SCAN
                                )
                                        !=
                                        PackageManager.PERMISSION_GRANTED
                ) {

                    return;
                }


                bluetoothLeScanner.stopScan(
                        scanCallback
                );
            }


        } catch (
                Exception ignored
        ) {

        }
    }


    // =====================================================
    // DESTROY
    // =====================================================

    @Override
    protected void onDestroy() {

        pageActive =
                false;


        stopBleScan();


        handler.removeCallbacksAndMessages(
                null
        );


        super.onDestroy();
    }
}