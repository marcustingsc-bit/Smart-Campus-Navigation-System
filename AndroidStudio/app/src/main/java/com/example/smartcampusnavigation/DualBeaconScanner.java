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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;

/** Foreground scanner. All state and listener callbacks run on the main thread. */
public final class DualBeaconScanner {
    public static final String LIFT_MAC = "02:00:00:00:04:01";
    // Physical devices numbered by the user in the Nov 30 photo.
    // B1 (rectangle): Lift.
    public static final String FIRST_TURN_MAC = "02:00:00:00:04:02"; // B2: old teardrop, now First Turn
    // B3: packaged teardrop, Second Turn. MAC read from the device's label.
    public static final String SECOND_TURN_MAC = "02:00:00:00:04:03";
    // B4 (rectangle formerly used at Second Turn): now Android Lab door.
    public static final String LAB_MAC = "02:00:00:00:04:04";
    private static final String PREFS = "scns_beacon_assignment";
    private static final String SECOND_KEY = "b3_second_turn_mac";
    // Migrate any older saved B3 address/blank value to the verified label MAC once.
    // A later manual correction remains possible through the existing dialog.
    private static final String B3_PRESET_APPLIED_KEY = "b3_d31d_preset_applied_v1";

    public static boolean validMac(String address) {
        return address != null && address.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}");
    }
    public static String getSecondTurnMac(Context context) {
        android.content.SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(B3_PRESET_APPLIED_KEY, false)) {
            // The previous app release stored B3 as blank or allowed manual entry.
            // Preset the newly confirmed physical Beacon #3 on first run of this update.
            prefs.edit().putString(SECOND_KEY, SECOND_TURN_MAC)
                    .putBoolean(B3_PRESET_APPLIED_KEY, true).apply();
            return SECOND_TURN_MAC;
        }
        String value = prefs.getString(SECOND_KEY, SECOND_TURN_MAC);
        return validMac(value) ? value.toUpperCase(Locale.US) : SECOND_TURN_MAC;
    }
    public static boolean configureSecondTurnMac(Context context, String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.US);
        if (!validMac(value) || value.equals(LIFT_MAC) || value.equals(FIRST_TURN_MAC)
                || value.equals(LAB_MAC)) return false;
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(SECOND_KEY, value)
                .putBoolean(B3_PRESET_APPLIED_KEY, true).commit();
    }
    public boolean isSecondTurn(String mac) {
        String saved = getSecondTurnMac(context);
        return !saved.isEmpty() && saved.equalsIgnoreCase(mac);
    }
    private static final long SIGNAL_FRESH_MS = 7000L;
    private static final long MIN_RETRY_MS = 5000L;
    private static final long MAX_RETRY_MS = 40000L;
    private static final int MAX_FAILED_RETRIES = 4;
    // A missing beacon isn't proof of a broken scan. Do at most two conservative
    // silent restarts per foreground session, with a long cooldown to avoid
    // Android BLE scan-start throttling.
    private static final long SILENT_RESTART_AFTER_MS = 25000L;
    private static final long SILENT_RESTART_COOLDOWN_MS = 45000L;
    private static final int MAX_SILENT_RESTARTS = 2;
    private static final double NEW_SAMPLE_WEIGHT = 0.60;

    public interface Listener {
        void onSignal(String mac, double smoothedRssi, long timeElapsedMillis);
        void onScanState(String status);
    }

    private static final class Signal {
        long lastSeen;
        long lastPacketNanos;
        long packets;
        int raw;
        double smooth;
        void reset() { lastSeen = 0; lastPacketNanos = 0; packets = 0; raw = 0; smooth = 0; }
    }

    private final Context context;
    private final Listener listener;
    // Tracking scanner can watch the newly installed Level 3 devices together
    // with Level 4, while Level 4 navigation continues scanning only its own floor.
    private final boolean includeLevel3;
    private final Map<String,Signal> level3Signals = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Signal lab = new Signal();
    private final Signal lift = new Signal();
    private final Signal secondTurn = new Signal();
    private final Signal firstTurn = new Signal();
    private BluetoothLeScanner scanner;
    private ScanCallback callback;
    private boolean requested;
    private boolean scanning;
    private long retryDelay = MIN_RETRY_MS;
    private long scanStartedNanos;
    private long scanStartedElapsedMs;
    private long lastMatchedPacketAt;
    private long lastSilentRestartAt;
    private int silentRestarts;
    private int failedRetries;
    private boolean noNearbyStateNotified;
    private final Runnable retry = this::beginScan;

    public DualBeaconScanner(Context context, Listener listener) {
        this(context, listener, false);
    }

    public DualBeaconScanner(Context context, Listener listener, boolean includeLevel3) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.includeLevel3 = includeLevel3;
        if (includeLevel3) {
            level3Signals.put(Level3LocalRoutes.L3B1_MAC, new Signal());
            level3Signals.put(Level3LocalRoutes.L3B2_MAC, new Signal());
            level3Signals.put(Level3LocalRoutes.L3B3_MAC, new Signal());
            level3Signals.put(Level3LocalRoutes.L3B4_MAC, new Signal());
        }
    }

    public void start() { onMain(() -> {
        if (requested) return;
        requested = true;
        lab.reset(); lift.reset(); secondTurn.reset(); firstTurn.reset();
        for (Signal level3 : level3Signals.values()) level3.reset();
        retryDelay = MIN_RETRY_MS;
        failedRetries = 0;
        silentRestarts = 0;
        lastSilentRestartAt = 0L;
        lastMatchedPacketAt = 0L;
        noNearbyStateNotified = false;
        beginScan();
        main.postDelayed(monitor, 1000L);
    }); }

    public void stop() { onMain(() -> {
        requested = false;
        main.removeCallbacks(retry);
        main.removeCallbacks(monitor);
        stopHardware();
        lab.reset(); lift.reset(); secondTurn.reset(); firstTurn.reset();
        for (Signal level3 : level3Signals.values()) level3.reset();
    }); }

    private void onMain(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else main.post(r);
    }

    private boolean has(String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean allowed() {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) return false;
        return Build.VERSION.SDK_INT < 31 || (has(Manifest.permission.BLUETOOTH_SCAN)
                && has(Manifest.permission.BLUETOOTH_CONNECT));
    }

    private BluetoothAdapter adapter() {
        BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        return manager == null ? null : manager.getAdapter();
    }

    private void beginScan() {
        main.removeCallbacks(retry);
        if (!requested || scanning) return;
        if (!allowed()) { scheduleRetry("Allow Nearby Devices / precise Location"); return; }
        try {
            BluetoothAdapter adapter = adapter();
            if (adapter == null) { scheduleRetry("BLE unavailable"); return; }
            if (!adapter.isEnabled()) { scheduleRetry("Bluetooth OFF"); return; }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) { scheduleRetry("BLE scanner unavailable"); return; }
            List<ScanFilter> filters = new ArrayList<>();
            filters.add(new ScanFilter.Builder().setDeviceAddress(LIFT_MAC).build());
            filters.add(new ScanFilter.Builder().setDeviceAddress(FIRST_TURN_MAC).build());
            filters.add(new ScanFilter.Builder().setDeviceAddress(LAB_MAC).build());
            String b3 = getSecondTurnMac(context);
            if (!b3.isEmpty()) filters.add(new ScanFilter.Builder().setDeviceAddress(b3).build());
            if (includeLevel3) {
                for (String mac : level3Signals.keySet())
                    filters.add(new ScanFilter.Builder().setDeviceAddress(mac).build());
            }
            ScanSettings.Builder settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L);
            if (Build.VERSION.SDK_INT >= 23)
                settings.setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES);
            callback = new ScanCallback() {
                @Override public void onScanResult(int type, ScanResult result) {
                    onMain(() -> receive(this, result));
                }
                @Override public void onBatchScanResults(List<ScanResult> results) {
                    if (results == null) return;
                    onMain(() -> { for (ScanResult result : results) receive(this, result); });
                }
                @Override public void onScanFailed(int code) {
                    onMain(() -> {
                        if (!requested || callback != this) return;
                        scheduleRetry("Scan failed (" + code + ")");
                    });
                }
            };
            scanStartedNanos = SystemClock.elapsedRealtimeNanos();
            scanStartedElapsedMs = SystemClock.elapsedRealtime();
            scanning = true;
            scanner.startScan(filters, settings.build(), callback);
            if (scanning) listener.onScanState("BLE live scanning");
        } catch (RuntimeException e) {
            scheduleRetry("BLE error: " + e.getClass().getSimpleName());
        }
    }

    private void receive(ScanCallback owner, ScanResult result) {
        if (!requested || !scanning || owner != callback || result == null || result.getDevice() == null) return;
        try {
            String mac = result.getDevice().getAddress();
            Signal s;
            if (LAB_MAC.equalsIgnoreCase(mac)) s = lab;
            else if (LIFT_MAC.equalsIgnoreCase(mac)) s = lift;
            else if (FIRST_TURN_MAC.equalsIgnoreCase(mac)) s = firstTurn;
            else if (isSecondTurn(mac)) s = secondTurn;
            else if (includeLevel3) s = level3Signals.get(mac.toUpperCase(Locale.US));
            else return;
            if (s == null) return;
            int raw = result.getRssi();
            if (raw == 127 || raw > 20 || raw < -127) return;
            long now = SystemClock.elapsedRealtime();
            long stamp = result.getTimestampNanos();
            if (stamp <= 0) stamp = SystemClock.elapsedRealtimeNanos();
            if (stamp < scanStartedNanos || stamp <= s.lastPacketNanos) return;
            long seen = stamp / 1000000L;
            if (seen > now || now - seen >= SIGNAL_FRESH_MS) return;
            s.smooth = s.lastSeen == 0 || seen - s.lastSeen >= SIGNAL_FRESH_MS
                    ? raw : NEW_SAMPLE_WEIGHT * raw + (1.0 - NEW_SAMPLE_WEIGHT) * s.smooth;
            s.raw = raw;
            s.lastSeen = seen;
            s.lastPacketNanos = stamp;
            s.packets++;
            lastMatchedPacketAt = now;
            noNearbyStateNotified = false;
            silentRestarts = 0;
            failedRetries = 0;
            retryDelay = MIN_RETRY_MS;
            listener.onSignal(mac, s.smooth, seen);
        } catch (SecurityException e) { scheduleRetry("BLE permission revoked"); }
    }

    // Absence of a beacon is NOT a scanner failure. Keep scanning continuously.
    private final Runnable monitor = new Runnable() {
        @Override public void run() {
            if (!requested) return;
            if (scanning) {
                try {
                    BluetoothAdapter a = allowed() ? adapter() : null;
                    if (a == null || !a.isEnabled()) {
                        scheduleRetry("Bluetooth or permission unavailable");
                    } else {
                        long now = SystemClock.elapsedRealtime();
                        long mostRecent = Math.max(scanStartedElapsedMs, lastMatchedPacketAt);
                        boolean stale = now - mostRecent >= SILENT_RESTART_AFTER_MS;
                        boolean cooldown = lastSilentRestartAt == 0L ||
                                now - lastSilentRestartAt >= SILENT_RESTART_COOLDOWN_MS;
                        if (stale && cooldown && silentRestarts < MAX_SILENT_RESTARTS) {
                            ++silentRestarts;
                            lastSilentRestartAt = now;
                            stopHardware();
                            noNearbyStateNotified = false;
                            listener.onScanState("No recent BLE packets; refreshing scan " +
                                    silentRestarts + "/" + MAX_SILENT_RESTARTS);
                            beginScan();
                        } else if (stale && silentRestarts >= MAX_SILENT_RESTARTS &&
                                !noNearbyStateNotified) {
                            // Keep the live scan running. No packets may mean the
                            // user is simply outside beacon coverage.
                            noNearbyStateNotified = true;
                            listener.onScanState("BLE scanning • no matched beacon packets • marker stays at last confirmed checkpoint");
                        }
                    }
                } catch (RuntimeException e) { scheduleRetry("Bluetooth unavailable"); }
            }
            if (requested) main.postDelayed(this, 1000L);
        }
    };

    private void scheduleRetry(String reason) {
        stopHardware();
        main.removeCallbacks(retry);
        if (!requested) return;
        if (++failedRetries > MAX_FAILED_RETRIES) {
            listener.onScanState(reason + "; BLE retries paused, reopen navigation to retry");
            return;
        }
        long wait = retryDelay;
        retryDelay = Math.min(MAX_RETRY_MS, wait * 2);
        main.postDelayed(retry, wait);
        listener.onScanState(reason + "; retry " + failedRetries + "/" +
                MAX_FAILED_RETRIES + " in " + (wait / 1000L) + "s");
    }

    private void stopHardware() {
        ScanCallback old = callback;
        BluetoothLeScanner oldScanner = scanner;
        callback = null; scanner = null; scanning = false;
        if (old != null && oldScanner != null) {
            try { oldScanner.stopScan(old); } catch (RuntimeException ignored) { }
        }
    }

    // Call from the Activity main thread. Never present an old RSSI as live.
    public String getDiagnostics() {
        String level4 = describe("B1 Lift", lift) + " | " + describe("B2 First", firstTurn)
                + " | " + (getSecondTurnMac(context).isEmpty() ? "B3 not configured" : describe("B3 Second", secondTurn))
                + " | " + describe("B4 Lab", lab);
        return includeLevel3 ? level4 + " | L3B1–L3B4 active" : level4;
    }

    private String describe(String name, Signal s) {
        if (s.lastSeen == 0) return name + " waiting • 0 packets";
        double age = Math.max(0L, SystemClock.elapsedRealtime() - s.lastSeen) / 1000.0;
        return String.format(Locale.US, "%s %s%d dBm • %.1fs ago • %d packets",
                name, age >= SIGNAL_FRESH_MS / 1000.0 ? "last " : "", s.raw, age, s.packets);
    }
}
