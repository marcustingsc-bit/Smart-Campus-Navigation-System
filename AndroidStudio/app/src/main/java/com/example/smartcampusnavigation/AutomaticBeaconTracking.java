package com.example.smartcampusnavigation;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * One-time, account-specific consent for automatic BLE history tracking.
 * A location permission alone is not consent to upload movement history.
 * Starts the existing foreground service only while HomeActivity is visible.
 */
public final class AutomaticBeaconTracking {
    private static final String TAG = "CampusAutoTracking";
    private static final String PREFS = "campus_auto_tracking_choice_v1";
    private static final String NEVER_ASKED = "unasked";
    private static final String ENABLED = "enabled";
    private static final String DISABLED = "disabled";
    private static final long START_RETRY_GAP_MS = 12000L;
    private static long lastStartAttempt = 0L;
    private static String lastAttemptUid = null;
    private static boolean dialogVisible = false;

    private AutomaticBeaconTracking() { }

    private static String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    private static String choice(Context context, String uid) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("choice_" + uid, NEVER_ASKED);
    }

    private static void saveChoice(Context context, String uid, String choice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("choice_" + uid, choice).apply();
    }

    public static boolean enabledForCurrentUser(Context context) {
        String uid = currentUid();
        return uid != null && ENABLED.equals(choice(context, uid));
    }

    /** Only call true after the user has accepted the visible disclosure. */
    public static void setEnabledForCurrentUser(Context context, boolean enabled) {
        String uid = currentUid();
        if (uid != null) saveChoice(context, uid, enabled ? ENABLED : DISABLED);
    }

    public static void disableForCurrentUser(Context context) {
        setEnabledForCurrentUser(context, false);
    }

    public static void offerOrResume(AppCompatActivity activity) {
        offerOrResume(activity, false);
    }

    /** Reopen the existing consent dialog only after the user explicitly chooses Enable in Profile. */
    public static void requestEnableFromProfile(AppCompatActivity activity) {
        offerOrResume(activity, true);
    }

    private static void offerOrResume(AppCompatActivity activity, boolean userInitiated) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        String uid = currentUid();
        if (uid == null) return;
        String selected = choice(activity, uid);
        if (ENABLED.equals(selected)) {
            startIfPossible(activity);
            return;
        }
        // Never prompt again automatically after NOT NOW. Only Profile can re-open consent.
        if ((!NEVER_ASKED.equals(selected) && !userInitiated) || dialogVisible) return;

        dialogVisible = true;
        new AlertDialog.Builder(activity)
                .setTitle(AppLanguage.t(activity, "Enable automatic BLE safety tracking?"))
.setMessage(AppLanguage.consentMessage(activity))
                .setCancelable(false)
                .setNegativeButton(AppLanguage.t(activity, "NOT NOW"), (dialog, which) -> {
                    saveChoice(activity, uid, DISABLED);
                })
                .setPositiveButton(AppLanguage.t(activity, "I AGREE — AUTO TRACK"), (dialog, which) -> {
                    // UID is checked again: do not apply consent to another signed-in user.
                    if (!uid.equals(currentUid())) return;
                    saveChoice(activity, uid, ENABLED);
                    if (!BlePrerequisites.ready(activity)) {
                        Toast.makeText(activity,
                                AppLanguage.t(activity, "Tracking will start after Bluetooth and Location are enabled."),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    startIfPossible(activity);
                })
                .setOnDismissListener(dialog -> dialogVisible = false)
                .show();
    }

    private static void startIfPossible(AppCompatActivity activity) {
        if (!enabledForCurrentUser(activity)) return;
        if (BeaconTrackingService.isRunning()) return;
        if (!BlePrerequisites.ready(activity)) return;
        long now = SystemClock.elapsedRealtime();
        String uid = currentUid();
        if (uid == null) return;
        if (uid.equals(lastAttemptUid) && lastStartAttempt != 0L
                && now - lastStartAttempt < START_RETRY_GAP_MS) return;
        lastAttemptUid = uid;
        lastStartAttempt = now;
        try {
            BeaconTrackingService.startFromUserAction(activity);
            Log.i(TAG, "Auto tracking requested from visible HomeActivity");
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not start tracking: " + e.getMessage());
        }
    }
}
