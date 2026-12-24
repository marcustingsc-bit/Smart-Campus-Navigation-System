package com.example.smartcampusnavigation;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Visible, opt-in, best-effort foreground tracking; NOT guaranteed uninterrupted or rescue-grade. */
public final class BeaconTrackingService extends Service {
    public static final String ACTION_START = "com.example.smartcampusnavigation.START_TRACKING";
    public static final String ACTION_STOP = "com.example.smartcampusnavigation.STOP_TRACKING";
    private static final String EXTRA_KEEP_AUTO_ON_LOGOUT = "keep_auto_consent_on_logout";
    private static final String TAG = "CampusTracking";
    private static final String CHANNEL = "campus_beacon_tracking_nobadge_v2";
    private static final int NOTIFICATION_ID = 4301;
    private static final String PREFS = "scns_tracking_consent";
    private static final String KEY_ALLOWED = "user_enabled_tracking";
    private static final String KEY_USER = "consenting_uid";
    private static final String KEY_LAST = "last_confirmed";
    private static final String KEY_AT = "last_confirmed_time";
    private static final String KEY_UPLOAD = "last_upload_status";
    private static final String KEY_SCAN = "last_scan_progress";
    private static final String KEY_SCAN_AT = "last_scan_progress_time";
    private static final long HEALTH_INTERVAL = 15000L;
    private static final long RETRY_COOLDOWN = 90000L;
    private static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    // History is allowed a longer scan window than turn-by-turn navigation:
    // 3 strong packets within 15 seconds, never a single-packet location fix.
    private final BeaconVisitGate gate = new BeaconVisitGate(-72.0, 3, 15_000L);
    private DualBeaconScanner scanner;
    private BeaconHistoryRepository repository;
    private String scannerStatus = "Starting BLE scan";
    private long lastScannerReset = 0L;
    private long lastWeakSignalNoteAt = 0L;

    public static boolean isRunning() { return running; }
    public static boolean userAllowed(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_ALLOWED, false);
    }
    public static String lastConfirmed(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LAST, "None yet");
    }
    public static long lastConfirmedAt(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getLong(KEY_AT, 0L);
    }
    public static String uploadStatus(Context c) {
        String status = c.getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_UPLOAD, "No Firestore checkpoint write attempted yet.");
        // Older builds saved their raw scan samples in the upload-status key.
        if (status.startsWith("Received ") && status.contains("RSSI"))
            return "Old version stored scan progress here; no successful new upload is confirmed.";
        return status;
    }
    public static String scanStatus(Context c) {
        SharedPreferences prefs = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        String status = prefs.getString(KEY_SCAN, "No BLE sample received in this version yet.");
        long time = prefs.getLong(KEY_SCAN_AT, 0L);
        if (time > 0L) {
            long ageSeconds = Math.max(0L, (System.currentTimeMillis() - time) / 1000L);
            if (ageSeconds >= 30L) status += " (last update " + ageSeconds + " s ago)";
        }
        return status;
    }
    private void saveScanStatus(String message) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_SCAN, message)
                .putLong(KEY_SCAN_AT, System.currentTimeMillis()).apply();
    }
    private void saveUploadStatus(String message) {
        Log.i(TAG, message);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_UPLOAD, message).apply();
    }
    /**
     * A navigation screen can already have a confirmed BLE checkpoint even when
     * Android restricts a second (background) BLE scan. Save that SAME confirmed
     * detection to History, but only with the signed-in user's tracking consent.
     * No extra location permission, no implicit opt-in, no fabricated position.
     * Repository deduplicates simultaneous service/navigation writes.
     */
    // Level 3/4 navigation can receive raw BLE packets when a separate service
    // scanner is throttled by Android. Never save a single packet as a location:
    // require three qualified samples within 5 seconds, with a provisional
    // -80 dBm proximity gate. The result is approximate, never a precise position.
    private static final BeaconVisitGate NAV_HISTORY_GATE = new BeaconVisitGate(-80.0, 3, 15_000L);
    private static String navHistoryUid = "";

    public static void observeNavigationSignal(Context c, String mac,
                                               int rssi, long receivedElapsedMs) {
        if (c == null || mac == null) return;
        if (!AutomaticBeaconTracking.enabledForCurrentUser(c)) return;
        if (!BlePrerequisites.ready(c)) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        BeaconCheckpointRegistry.Checkpoint cp = BeaconCheckpointRegistry.fromMac(c, mac);
        if (cp == null) return;
        boolean qualifies;
        synchronized (NAV_HISTORY_GATE) {
            if (!user.getUid().equals(navHistoryUid)) {
                navHistoryUid = user.getUid();
                NAV_HISTORY_GATE.reset();
            }
            qualifies = NAV_HISTORY_GATE.accept(cp.id, rssi, receivedElapsedMs);
        }
        if (qualifies) recordConfirmedNavigationBeacon(c, mac, rssi);
    }

    public static void recordConfirmedNavigationBeacon(Context c, String mac, int rssi) {
        if (c == null || mac == null) return;
        // Never retain a navigation Activity while an offline Firestore write waits.
        final Context appContext = c.getApplicationContext();
        if (!AutomaticBeaconTracking.enabledForCurrentUser(appContext)) return;
        if (!BlePrerequisites.ready(appContext)) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        BeaconCheckpointRegistry.Checkpoint cp = BeaconCheckpointRegistry.fromMac(appContext, mac);
        if (cp == null) return;
        BeaconHistoryRepository repo = BeaconHistoryRepository.forSignedInUser();
        if (repo == null) return;
        final String uid = user.getUid();
        appContext.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_SCAN, cp.id + " navigation checkpoint confirmed ("
                        + rssi + " dBm)")
                .putLong(KEY_SCAN_AT, System.currentTimeMillis())
                .putString(KEY_UPLOAD, "Navigation confirmed " + cp.id
                        + "; saving to Firestore...").apply();
        repo.record(cp, rssi, (ok, message) -> {
            FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
            if (current == null || !uid.equals(current.getUid())) return;
            String details = message == null ? "Unknown error" : message;
            String text = ok ? (details.contains("already queued")
                                ? cp.id + " recent detection already queued"
                                : cp.id + " navigation detection saved to Firestore")
                    : cp.id + " navigation HISTORY WRITE FAILED: " + details;
            Log.i(TAG, text);
            SharedPreferences.Editor statusEdit = appContext.getSharedPreferences(PREFS, MODE_PRIVATE)
                    .edit().putString(KEY_UPLOAD, text);
            if (ok && !details.contains("already queued")) {
                statusEdit.putString(KEY_LAST, cp.id + " — " + cp.place)
                        .putLong(KEY_AT, System.currentTimeMillis());
            }
            statusEdit.apply();
        });
    }

    public static void clearCachedLast(Context c) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .remove(KEY_LAST).remove(KEY_AT).apply();
    }

    /** Call only from a visible Activity after explicit user consent and prerequisites check. */
    public static void startFromUserAction(Context c) {
        if (!BlePrerequisites.ready(c)) throw new IllegalStateException(BlePrerequisites.status(c));
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) throw new IllegalStateException("Sign in before enabling safety tracking.");
        SharedPreferences prefs = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        SharedPreferences.Editor edit = prefs.edit();
        if (!user.getUid().equals(prefs.getString(KEY_USER, ""))) {
            edit.remove(KEY_LAST).remove(KEY_AT);
        }
        edit.putBoolean(KEY_ALLOWED, true).putString(KEY_USER, user.getUid())
                .putString(KEY_UPLOAD, "Tracking requested. Waiting for Firebase session write.").apply();
        Log.i(TAG, "START requested for signed-in account");
        Intent intent = new Intent(c, BeaconTrackingService.class).setAction(ACTION_START);
        try { ContextCompat.startForegroundService(c, intent); }
        catch (RuntimeException failure) {
            c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ALLOWED, false).apply();
            throw failure;
        }
    }

    public static void stopFromUserAction(Context c) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ALLOWED, false).apply();
        try { c.startService(new Intent(c, BeaconTrackingService.class).setAction(ACTION_STOP)); }
        catch (RuntimeException ignored) {
            c.stopService(new Intent(c, BeaconTrackingService.class));
        }
    }

    /** Stops the current account session on logout without revoking their previous opt-in. */
    public static void stopForLogout(Context c) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_ALLOWED, false).apply();
        Intent stop = new Intent(c, BeaconTrackingService.class)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_KEEP_AUTO_ON_LOGOUT, true);
        try { c.startService(stop); }
        catch (RuntimeException error) { c.stopService(new Intent(c, BeaconTrackingService.class)); }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            // Notification STOP revokes auto tracking. Logging out only ends this session.
            if (!intent.getBooleanExtra(EXTRA_KEEP_AUTO_ON_LOGOUT, false)) {
                AutomaticBeaconTracking.disableForCurrentUser(this);
            }
            stopTracking(true);
            return START_NOT_STICKY;
        }
        if (!validSession() || !BlePrerequisites.ready(this)) {
            saveUploadStatus("Tracking did not start: sign-in or Bluetooth/Location permission invalid");
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            createNotificationChannel();
            // Must enter foreground promptly; start this service only from visible app action.
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIFICATION_ID, notification("Scanning for campus beacons"),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(NOTIFICATION_ID, notification("Scanning for campus beacons"));
        } catch (RuntimeException e) {
            saveUploadStatus("Cannot start foreground tracking: " + e.getMessage());
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            running = true;
            repository = BeaconHistoryRepository.forSignedInUser();
            if (repository == null) { stopTracking(false); return START_NOT_STICKY; }
            repository.updateSession(true, (ok, msg) -> {
                if (!ok) saveUploadStatus("Firestore SESSION write FAILED: " + msg);
                else if (lastConfirmedAt(this) == 0L)
                    saveUploadStatus("Firebase session saved. Waiting to detect nearby Level 3 or Level 4 beacons.");
            });
            startScanner();
            handler.removeCallbacks(health);
            handler.postDelayed(health, HEALTH_INTERVAL);
        }
        // START_STICKY is only a best effort: system may never restart, and force-stop blocks it.
        return START_STICKY;
    }

    private boolean validSession() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return false;
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        return p.getBoolean(KEY_ALLOWED, false) && user.getUid().equals(p.getString(KEY_USER, ""));
    }

    private void startScanner() {
        if (!running || !BlePrerequisites.ready(this)) return;
        if (scanner != null) scanner.stop();
        gate.reset();
        scanner = new DualBeaconScanner(getApplicationContext(), new DualBeaconScanner.Listener() {
            @Override public void onSignal(String mac, double rssi, long receivedElapsedMs) {
                if (!running || !validSession() || repository == null) return;
                BeaconCheckpointRegistry.Checkpoint cp = BeaconCheckpointRegistry.fromMac(
                        BeaconTrackingService.this, mac);
                if (cp == null) return;
                BeaconVisitGate.Observation observation =
                        gate.observe(cp.id, rssi, receivedElapsedMs);
                if (!observation.confirmed) {
                    // Do NOT overwrite the Firestore result with new raw packets.
                    // Expose the real count / cooldown instead of the old generic
                    // "awaiting 3" message that hid which condition was blocking.
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastWeakSignalNoteAt >= 1000L) {
                        lastWeakSignalNoteAt = now;
                        saveScanStatus(cp.id + " RSSI " + Math.round(rssi)
                                + " dBm — " + observation.detail);
                    }
                    return;
                }
                String label = cp.id + " — " + cp.place;
                saveScanStatus(cp.id + " RSSI " + Math.round(rssi)
                        + " dBm — " + observation.detail);
                saveUploadStatus(cp.id + " confirmed; writing to Firestore...");
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString(KEY_LAST, label)
                        .putLong(KEY_AT, System.currentTimeMillis()).apply();
                notifyText("Last detected: " + label + " (approximate)");
                repository.record(cp, (int)Math.round(rssi), (ok, message) -> {
                    if (ok) {
                        if (message != null && message.contains("already queued")) {
                            saveUploadStatus(cp.id + " duplicate detection suppressed (earlier write pending/saved)");
                        } else {
                            saveUploadStatus(cp.id + " uploaded to Firestore successfully");
                            notifyText("Firestore saved: " + label);
                        }
                    } else {
                        saveUploadStatus(cp.id + " Firestore WRITE FAILED: " + message);
                        scannerStatus = "Firestore event error: " + message;
                        notifyText("Tracking active; Firestore upload failed");
                    }
                });
            }
            @Override public void onScanState(String state) {
                scannerStatus = state == null ? "" : state;
                if (!running) return;
                if (scannerStatus.contains("retries paused")) {
                    saveUploadStatus("BLE scanner paused: " + scannerStatus);
                    notifyText("BLE error; retrying later");
                }
                else if (scannerStatus.contains("permission") || scannerStatus.contains("Bluetooth OFF"))
                    notifyText("Tracking paused: check permissions and Bluetooth");
            }
        }, true); // Both Stampin L3 + L4; Firestore records keep floor-specific beacon IDs.
        lastScannerReset = SystemClock.elapsedRealtime();
        scanner.start();
    }

    private final Runnable health = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (!validSession()) { stopTracking(false); return; }
            if (!BlePrerequisites.ready(BeaconTrackingService.this)) {
                if (scanner != null) { scanner.stop(); scanner = null; }
                scannerStatus = "Paused: " + BlePrerequisites.status(BeaconTrackingService.this);
                notifyText(scannerStatus);
            } else if (scanner == null || (scannerStatus.contains("retries paused")
                    && SystemClock.elapsedRealtime() - lastScannerReset >= RETRY_COOLDOWN)) {
                scannerStatus = "Restarting failed scan";
                startScanner();
            }
            handler.postDelayed(this, HEALTH_INTERVAL);
        }
    };

    private void stopTracking(boolean initiatedByUser) {
        saveUploadStatus(initiatedByUser ? "Tracking stopped by user" : "Tracking stopped by system/session");
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ALLOWED, false).apply();
        if (initiatedByUser && repository != null)
            repository.updateSession(false, (ok, msg) -> { });
        running = false;
        handler.removeCallbacks(health);
        if (scanner != null) { scanner.stop(); scanner = null; }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacks(health);
        if (scanner != null) { scanner.stop(); scanner = null; }
        super.onDestroy();
    }

    @Override @Nullable public IBinder onBind(Intent intent) { return null; }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL, AppLanguage.t(this, "Campus BLE safety tracking"),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(AppLanguage.t(this, "Shows when opt-in BLE proximity history is being recorded"));
        // Keep the required foreground-service notification visible, but do not count it as unread.
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private Notification notification(String message) {
        Intent open = new Intent(this, BeaconTrackingActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openIntent = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, BeaconTrackingService.class).setAction(ACTION_STOP);
        PendingIntent stopIntent = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ?
                new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(AppLanguage.t(this, "Smart Campus · Tracking ON"))
                .setContentText(AppLanguage.t(this, message))
                .setContentIntent(openIntent)
                .addAction(android.R.drawable.ic_media_pause, AppLanguage.t(this, "STOP TRACKING"), stopIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
    private void notifyText(String message) {
        if (!running) return;
        NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification(message));
    }
}
