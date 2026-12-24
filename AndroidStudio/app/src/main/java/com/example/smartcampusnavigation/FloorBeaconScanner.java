package com.example.smartcampusnavigation;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Per-floor BLE watcher; only identifies nearby beacons assigned to THIS floor.
 * It does not assert the user's coordinates or change floor automatically.
 * The caller must call stop() in onPause().
 */
final class FloorBeaconScanner {
    interface Listener {
        void status(String message);
        /** Raw per-packet reading; Activity independently requires stable proximity. */
        default void checkpoint(String mac, int rssi, long elapsedRealtimeMs) { }
    }
    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String,String> labels = new HashMap<>();
    private BluetoothLeScanner scanner;
    private Listener listener;
    private int session;
    private boolean scanning;
    private int floor;
    private long lastPacketMs;
    private String lastLabel;
    private int packetCount;

    FloorBeaconScanner(Context context) {
        this.context = context.getApplicationContext();
    }

    void start(String campus, int floorNumber, Listener callback) {
        stop();
        final int currentSession = session;
        listener = callback;
        floor = floorNumber;
        report("Level " + floor + " • refreshing BLE configuration...");
        // L3 has four user-labelled physical devices. Scan immediately from the
        // local assignment, even when offline; no Firestore mutation required.
        // The label-to-location mapping can be changed in Level3LocalRoutes.
        if ("Stampin".equals(campus) && floor == 3) {
            labels.clear();
            labels.put(Level3LocalRoutes.L3B1_MAC, "L3B1 Lift");
            labels.put(Level3LocalRoutes.L3B2_MAC, "L3B2 First Turn");
            labels.put(Level3LocalRoutes.L3B3_MAC, "L3B3 Second Turn");
            labels.put(Level3LocalRoutes.L3B4_MAC, "L3B4 A304/A305 Wall");
            beginScan(currentSession);
            return;
        }
        // The admin-managed records use: campus:String, floor:Number,
        // mac:String, enabled:Boolean, name:String.
        FirebaseFirestore.getInstance().collection("beacons")
                .whereEqualTo("campus", campus).get()
                .addOnCompleteListener(task -> {
                    if (currentSession != session || listener == null) return;
                    labels.clear();
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (DocumentSnapshot d : task.getResult().getDocuments()) {
                            Number assignedFloor = (Number) d.get("floor");
                            String mac = d.getString("mac");
                            if (assignedFloor == null || assignedFloor.intValue() != floor ||
                                    mac == null || Boolean.FALSE.equals(d.get("enabled"))) continue;
                            String normalized = mac.trim().toUpperCase(Locale.US);
                            if (!normalized.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}")) continue;
                            String name = d.getString("name");
                            labels.put(normalized, name == null || name.trim().isEmpty()
                                    ? "Level " + floor + " checkpoint" : name);
                        }
                    }
                    // These physical devices are assigned to Stampin Level 4 only.
                    // They must NOT be treated as Level 2/3 devices.
                    if ("Stampin".equals(campus) && floor == 4 && labels.isEmpty()) {
                        labels.put("02:00:00:00:04:01", "Level 4 Lift");
                        labels.put("02:00:00:00:04:02", "Android Lab");
                    }
                    if (labels.isEmpty()) {
                        report("Level " + floor + " • no BLE beacon configured; map/steps still available");
                        return;
                    }
                    beginScan(currentSession);
                });
    }

    private boolean allowed(String permission) {
        return ContextCompat.checkSelfPermission(context, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void beginScan(int currentSession) {
        if (currentSession != session) return;
        if (Build.VERSION.SDK_INT >= 31 &&
                (!allowed(Manifest.permission.BLUETOOTH_SCAN)
                        || !allowed(Manifest.permission.BLUETOOTH_CONNECT))) {
            report("Level " + floor + " • grant Nearby Devices permission for BLE");
            return;
        }
        if (!allowed(Manifest.permission.ACCESS_FINE_LOCATION)) {
            report("Level " + floor + " • grant Location permission for BLE");
            return;
        }
        try {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                report("Level " + floor + " • please enable Bluetooth");
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                report("Level " + floor + " • BLE scanner unavailable");
                return;
            }
            List<ScanFilter> filters = new ArrayList<>();
            for (String mac : labels.keySet()) {
                filters.add(new ScanFilter.Builder().setDeviceAddress(mac).build());
            }
            scanner.startScan(filters, new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L)
                    .build(), scanCallback);
            scanning = true;
            lastPacketMs = 0;
            lastLabel = null;
            packetCount = 0;
            report("Level " + floor + " • BLE scanning (waiting for assigned beacon)");
            handler.postDelayed(staleTick, 2000L);
        } catch (SecurityException | IllegalArgumentException e) {
            report("Level " + floor + " • BLE setup error: " + e.getClass().getSimpleName());
        }
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult result) {
            if (!scanning || result == null || result.getDevice() == null) return;
            try {
                String mac = result.getDevice().getAddress().toUpperCase(Locale.US);
                int rssi = result.getRssi();
                handler.post(() -> {
                    if (!scanning || !labels.containsKey(mac)) return;
                    lastPacketMs = SystemClock.elapsedRealtime();
                    lastLabel = labels.get(mac);
                    packetCount++;
                    if (listener != null)
                        listener.checkpoint(mac, rssi, lastPacketMs);
                    report(String.format(Locale.US,
                            "Level %d • BLE received: %s • %d dBm • %d packets",
                            floor, lastLabel, rssi, packetCount));
                });
            } catch (SecurityException ignored) { }
        }
        @Override public void onScanFailed(int errorCode) {
            handler.post(() -> {
                scanning = false;
                handler.removeCallbacks(staleTick);
                report("Level " + floor + " • BLE scan failed: " + errorCode);
            });
        }
    };

    private final Runnable staleTick = new Runnable() {
        @Override public void run() {
            if (!scanning) return;
            long age = lastPacketMs == 0 ? -1 : SystemClock.elapsedRealtime() - lastPacketMs;
            if (age < 0 || age > 5000) {
                report("Level " + floor + " • BLE scanning; no fresh checkpoint signal");
            }
            handler.postDelayed(this, 2000L);
        }
    };

    private void report(String message) {
        if (listener != null) listener.status(message);
    }

    void stop() {
        session++;
        handler.removeCallbacks(staleTick);
        if (scanning && scanner != null) {
            try { scanner.stopScan(scanCallback); }
            catch (SecurityException | IllegalStateException ignored) { }
        }
        scanner = null;
        scanning = false;
        labels.clear();
        listener = null;
    }
}
