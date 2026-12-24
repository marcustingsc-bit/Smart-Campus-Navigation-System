package com.example.smartcampusnavigation;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Intent;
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

public class FloorTransitionActivity extends LanguageActivity {

    // =====================================================
    // LEVEL 1 LIFT BEACON
    // downstairs
    // =====================================================

    private static final String LEVEL1_BEACON_MAC =
            "02:00:00:00:04:02";


    // =====================================================
    // LEVEL 4 LIFT BEACON
    // upstairs
    // =====================================================

    private static final String LEVEL4_BEACON_MAC =
            "02:00:00:00:04:01";


    private static final int REQUEST_BLUETOOTH = 3001;


    // =====================================================
    // FLOOR SWITCH SETTINGS
    // =====================================================

    // Level 4 Beacon needs to be stronger by this amount
    private static final double SWITCH_MARGIN_DB = 8.0;


    // Need several confirmations before changing floor
    private static final int REQUIRED_CONFIRMATIONS = 5;


    // Ignore old signal after 4 seconds
    private static final long BEACON_TIMEOUT = 4000;


    // Level 4 signal should at least be reasonably detectable
    private static final double LEVEL4_MIN_RSSI = -82;


    // =====================================================
    // UI
    // =====================================================

    private TextView txtCurrentFloor;
    private TextView txtTransitionStatus;

    private TextView txtLevel1Signal;
    private TextView txtLevel4Signal;

    private RouteMapView floorMapView;


    // =====================================================
    // BLUETOOTH
    // =====================================================

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothLeScanner bluetoothLeScanner;

    private boolean scanning = false;


    // =====================================================
    // RSSI
    // =====================================================

    private Double level1Rssi = null;
    private Double level4Rssi = null;

    private long level1LastSeen = 0;
    private long level4LastSeen = 0;


    // =====================================================
    // FLOOR
    // =====================================================

    private int currentFloor = 1;

    private int level4ConfirmationCount = 0;

    private boolean transitionCompleted = false;


    // =====================================================
    // FINAL DESTINATION
    // =====================================================

    private String finalDestination;


    private final Handler handler =
            new Handler(
                    Looper.getMainLooper()
            );


    // =====================================================
    // CREATE
    // =====================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_floor_transition
        );


        // =================================================
        // XML
        // =================================================

        txtCurrentFloor =
                findViewById(
                        R.id.txtCurrentFloor
                );


        txtTransitionStatus =
                findViewById(
                        R.id.txtTransitionStatus
                );


        txtLevel1Signal =
                findViewById(
                        R.id.txtLevel1Signal
                );


        txtLevel4Signal =
                findViewById(
                        R.id.txtLevel4Signal
                );


        floorMapView =
                findViewById(
                        R.id.floorMapView
                );


        // =================================================
        // FINAL DESTINATION
        // =================================================

        finalDestination =
                getIntent()
                        .getStringExtra(
                                "finalDestination"
                        );


        if (finalDestination == null) {

            finalDestination = "Lift";
        }


        // =================================================
        // START AT LEVEL 1 LIFT
        // =================================================

        showLevel1();


        // =================================================
        // BLUETOOTH
        // =================================================

        BluetoothManager bluetoothManager =
                (BluetoothManager)
                        getSystemService(
                                BLUETOOTH_SERVICE
                        );


        if (bluetoothManager != null) {

            bluetoothAdapter =
                    bluetoothManager.getAdapter();
        }


        if (bluetoothAdapter == null) {

            Toast.makeText(
                    this,AppLanguage.t(this, "Bluetooth is not available."),
                    Toast.LENGTH_LONG
            ).show();
        }
    }


    // =====================================================
    // AUTO START
    // =====================================================

    @Override
    protected void onResume() {

        super.onResume();

        checkPermissionAndStart();
    }


    // =====================================================
    // AUTO STOP
    // =====================================================

    @Override
    protected void onPause() {

        stopBleScan();

        super.onPause();
    }


    // =====================================================
    // SHOW LEVEL 1
    // =====================================================

    private void showLevel1() {

        currentFloor = 1;


        txtCurrentFloor.setText(AppLanguage.t(this, 
                "LEVEL 1"
        ));


        txtTransitionStatus.setText(AppLanguage.t(this, 
                "📍 Current Location: Level 1 Lift\n"
                        +
                        "Waiting to move to Level 4..."
        ));


        // YOUR LEVEL 1 SCHOOL MAP
        floorMapView.setFloorPlanResource(
                R.drawable.level1_map
        );


        // Level 1 Lift coordinate
        floorMapView.setCurrentLocation(
                "Level 1 Lift",
                0.30,
                0.545
        );
    }


    // =====================================================
    // SHOW LEVEL 4
    // =====================================================

    private void showLevel4() {

        if (transitionCompleted) {
            return;
        }


        transitionCompleted = true;

        currentFloor = 4;


        txtCurrentFloor.setText(AppLanguage.t(this, 
                "LEVEL 4"
        ));


        txtTransitionStatus.setText(AppLanguage.t(this, 
                "✓ Level 4 detected\n"
                        +
                        "📍 Current Location: Level 4 Lift"
        ));


        // YOUR LEVEL 4 SCHOOL MAP
        floorMapView.setFloorPlanResource(
                R.drawable.level4_map
        );


        // Your existing Level 4 Lift coordinate
        floorMapView.setCurrentLocation(
                "Level 4 Lift",
                0.53,
                0.69
        );


        Toast.makeText(
                this,AppLanguage.t(this, "Level 4 reached!"),
                Toast.LENGTH_SHORT
        ).show();


        // =================================================
        // CONTINUE NAVIGATION AUTOMATICALLY
        // =================================================

        if (!finalDestination.equals("Lift")) {

            handler.postDelayed(() -> {

                Intent intent =
                        new Intent(
                                FloorTransitionActivity.this,
                                IndoorNavigationActivity.class
                        );


                intent.putExtra(
                        "start",
                        "Lift"
                );


                intent.putExtra(
                        "destination",
                        finalDestination
                );


                startActivity(intent);

                finish();

            }, 1800);
        }
    }


    // =====================================================
    // PERMISSION
    // =====================================================

    private void checkPermissionAndStart() {

        if (bluetoothAdapter == null) {
            return;
        }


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
                    )
                            ==
                            PackageManager.PERMISSION_GRANTED;


            if (
                    !scanPermission
                            ||
                            !connectPermission
                            ||
                            !locationPermission
            ) {


                ActivityCompat.requestPermissions(
                        this,

                        new String[]{

                                Manifest.permission.BLUETOOTH_SCAN,

                                Manifest.permission.BLUETOOTH_CONNECT,

                                Manifest.permission.ACCESS_FINE_LOCATION

                        },

                        REQUEST_BLUETOOTH
                );


                return;
            }

        } else {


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


        if (requestCode == REQUEST_BLUETOOTH) {

            boolean allowed =
                    grantResults.length > 0;


            for (int result : grantResults) {

                if (
                        result !=
                                PackageManager.PERMISSION_GRANTED
                ) {

                    allowed = false;

                    break;
                }
            }


            if (allowed) {

                startBleScan();

            } else {

                txtTransitionStatus.setText(AppLanguage.t(this, 
                        "Bluetooth permission required."
                ));
            }
        }
    }


    // =====================================================
    // START BLE
    // =====================================================

    private void startBleScan() {

        if (scanning) {
            return;
        }


        try {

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

                txtTransitionStatus.setText(AppLanguage.t(this, 
                        "Please turn on Bluetooth."
                ));

                return;
            }


            bluetoothLeScanner =
                    bluetoothAdapter
                            .getBluetoothLeScanner();


            if (bluetoothLeScanner == null) {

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


            List<ScanFilter> filters =
                    new ArrayList<>();


            // Level 1 Beacon
            filters.add(
                    new ScanFilter.Builder()
                            .setDeviceAddress(
                                    LEVEL1_BEACON_MAC
                            )
                            .build()
            );


            // Level 4 Beacon
            filters.add(
                    new ScanFilter.Builder()
                            .setDeviceAddress(
                                    LEVEL4_BEACON_MAC
                            )
                            .build()
            );


            ScanSettings settings =
                    new ScanSettings.Builder()

                            .setScanMode(
                                    ScanSettings
                                            .SCAN_MODE_LOW_LATENCY
                            )

                            .setReportDelay(0)

                            .build();


            scanning = true;


            bluetoothLeScanner.startScan(
                    filters,
                    settings,
                    scanCallback
            );


        } catch (Exception e) {

            txtTransitionStatus.setText(AppLanguage.t(this, 
                    "BLE error: "
                            + e.getMessage()
            ));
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
                                                FloorTransitionActivity.this,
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


                        int rawRssi =
                                result.getRssi();


                        long now =
                                System.currentTimeMillis();


                        // =====================================
                        // LEVEL 1 BEACON
                        // =====================================

                        if (
                                address.equalsIgnoreCase(
                                        LEVEL1_BEACON_MAC
                                )
                        ) {


                            level1LastSeen = now;


                            level1Rssi =
                                    smoothRssi(
                                            level1Rssi,
                                            rawRssi
                                    );
                        }


                        // =====================================
                        // LEVEL 4 BEACON
                        // =====================================

                        else if (
                                address.equalsIgnoreCase(
                                        LEVEL4_BEACON_MAC
                                )
                        ) {


                            level4LastSeen = now;


                            level4Rssi =
                                    smoothRssi(
                                            level4Rssi,
                                            rawRssi
                                    );
                        }


                        runOnUiThread(() -> {

                            updateSignalUI();

                            checkFloorTransition();

                        });


                    } catch (Exception ignored) {

                    }
                }
            };


    // =====================================================
    // SMOOTH RSSI
    // =====================================================

    private double smoothRssi(
            Double oldValue,
            int newValue) {


        if (oldValue == null) {

            return newValue;
        }


        return

                (0.55 * newValue)

                        +

                        (0.45 * oldValue);
    }


    // =====================================================
    // UPDATE SIGNAL UI
    // =====================================================

    private void updateSignalUI() {

        long now =
                System.currentTimeMillis();


        boolean level1Available =

                level1Rssi != null

                        &&

                        now - level1LastSeen
                                <
                                BEACON_TIMEOUT;


        boolean level4Available =

                level4Rssi != null

                        &&

                        now - level4LastSeen
                                <
                                BEACON_TIMEOUT;


        if (level1Available) {

            txtLevel1Signal.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "Level 1 Lift Beacon: %.1f dBm",

                            level1Rssi
                    )
            ));

        } else {

            txtLevel1Signal.setText(AppLanguage.t(this, 
                    "Level 1 Lift Beacon: --"
            ));
        }


        if (level4Available) {

            txtLevel4Signal.setText(AppLanguage.t(this, 

                    String.format(

                            Locale.getDefault(),

                            "Level 4 Lift Beacon: %.1f dBm",

                            level4Rssi
                    )
            ));

        } else {

            txtLevel4Signal.setText(AppLanguage.t(this, 
                    "Level 4 Lift Beacon: --"
            ));
        }
    }


    // =====================================================
    // FLOOR DETECTION
    // =====================================================

    private void checkFloorTransition() {

        if (transitionCompleted) {
            return;
        }


        if (currentFloor != 1) {
            return;
        }


        long now =
                System.currentTimeMillis();


        boolean level1Available =

                level1Rssi != null

                        &&

                        now - level1LastSeen
                                <
                                BEACON_TIMEOUT;


        boolean level4Available =

                level4Rssi != null

                        &&

                        now - level4LastSeen
                                <
                                BEACON_TIMEOUT;


        // Level 4 not detected
        if (!level4Available) {

            level4ConfirmationCount = 0;

            return;
        }


        boolean level4Wins;


        // Level 1 disappeared
        if (!level1Available) {

            level4Wins =
                    level4Rssi >= LEVEL4_MIN_RSSI;

        }

        // Both available
        else {

            level4Wins =

                    level4Rssi >= LEVEL4_MIN_RSSI

                            &&

                            level4Rssi
                                    >
                                    level1Rssi
                                            +
                                            SWITCH_MARGIN_DB;
        }


        // =================================================
        // CONFIRM SEVERAL TIMES
        // =================================================

        if (level4Wins) {

            level4ConfirmationCount++;


            txtTransitionStatus.setText(AppLanguage.t(this, 

                    "Moving between floors...\n"
                            +
                            "Level 4 confirmation: "
                            +
                            level4ConfirmationCount
                            +
                            "/"
                            +
                            REQUIRED_CONFIRMATIONS
            ));


            if (
                    level4ConfirmationCount
                            >=
                            REQUIRED_CONFIRMATIONS
            ) {

                showLevel4();
            }

        } else {

            level4ConfirmationCount = 0;


            txtTransitionStatus.setText(AppLanguage.t(this, 

                    "📍 Current Location: Level 1 Lift\n"
                            +
                            "Waiting for Level 4..."
            ));
        }
    }


    // =====================================================
    // STOP BLE
    // =====================================================

    private void stopBleScan() {

        if (!scanning) {
            return;
        }


        scanning = false;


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


        } catch (Exception ignored) {

        }
    }
}