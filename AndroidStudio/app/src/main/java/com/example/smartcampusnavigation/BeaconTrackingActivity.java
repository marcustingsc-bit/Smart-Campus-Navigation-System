package com.example.smartcampusnavigation;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.text.DateFormat;

/**
 * History-only screen for the existing automatic BLE tracking system.
 * No tracking ON/OFF buttons appear. When history is empty, show a basic reason.
 * AutomaticBeaconTracking (Home) and BeaconTrackingService continue unchanged.
 */
public class BeaconTrackingActivity extends LanguageActivity {

    private static final int PURPLE = 0xff6848c9;
    private static final int INK = 0xff241b39;
    private static final int MUTED = 0xff716a82;
    private static final int BACKGROUND = 0xfff8f6ff;
    private static final int PALE_PURPLE = 0xffeee8ff;
    private static final int DANGER = 0xffb6234a;

    private BeaconHistoryRepository repository;
    private LinearLayout historyBox;
    private Button refreshButton;
    private Button deleteButton;
    private int historyRequestVersion = 0;
    private boolean deleting = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        repository = BeaconHistoryRepository.forSignedInUser();
        buildUi();
        refreshHistory();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        // Keep only the back control and BLE Location History title at the top.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = button("‹ Back", PALE_PURPLE, PURPLE);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(dp(105), dp(48));
        header.addView(back, backParams);

        TextView title = text("BLE Location History", 22, true, INK);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1f);
        titleParams.leftMargin = dp(12);
        header.addView(title, titleParams);
        root.addView(header, margin(26));

        // My Detection History is the first content section.
        LinearLayout sectionHeading = new LinearLayout(this);
        sectionHeading.setGravity(Gravity.CENTER_VERTICAL);
        sectionHeading.setOrientation(LinearLayout.HORIZONTAL);

        TextView heading = text("My Detection History", 19, true, INK);
        sectionHeading.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));

        refreshButton = button("↻ Refresh", PALE_PURPLE, PURPLE);
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(dp(108), dp(44));
        sectionHeading.addView(refreshButton, refreshParams);
        refreshButton.setOnClickListener(v -> refreshHistory());
        root.addView(sectionHeading, margin(12));

        historyBox = new LinearLayout(this);
        historyBox.setOrientation(LinearLayout.VERTICAL);
        historyBox.setPadding(dp(14), dp(14), dp(14), dp(2));
        historyBox.setBackground(roundBackground(Color.WHITE, 18, 0xffe5dff3));
        root.addView(historyBox, margin(18));

        deleteButton = button("DELETE MY SAVED HISTORY", 0xffffeaf0, DANGER);
        deleteButton.setOnClickListener(v -> confirmDeleteHistory());
        root.addView(deleteButton, margin(8));

        if (repository == null) {
            refreshButton.setEnabled(false);
            deleteButton.setEnabled(false);
        }
    }

    private void refreshHistory() {
        if (historyBox == null) return;
        int requestVersion = ++historyRequestVersion;
        historyBox.removeAllViews();

        if (repository == null || FirebaseAuth.getInstance().getCurrentUser() == null) {
            addEmptyMessage("Please sign in to view your detection history.");
            return;
        }
        if (!isCurrentUser()) {
            addEmptyMessage("Account changed. Reopen Location History for the current account.");
            return;
        }

        addEmptyMessage("Loading your detection history…");
        FirebaseFirestore.getInstance()
                .collection("beaconTracking")
                .document(repository.userId())
                .collection("events")
                .orderBy("detectedAtClient", Query.Direction.DESCENDING)
                .limit(20)
                .get(Source.DEFAULT)
                .addOnSuccessListener(this, snapshots -> {
                    if (requestVersion != historyRequestVersion) return;
                    if (!isCurrentUser()) return;
                    showHistory(snapshots);
                })
                .addOnFailureListener(this, error -> {
                    if (requestVersion != historyRequestVersion) return;
                    historyBox.removeAllViews();
                    addEmptyMessage("Unable to load history: " + safeMessage(error));
                });
    }

    private void showHistory(QuerySnapshot snapshots) {
        historyBox.removeAllViews();
        // Keep diagnostics out of the user-facing history list.
        // BLE scanning, Firestore writes and history fetching continue unchanged.
        if (snapshots.isEmpty()) {
            addEmptyMessage("No BLE detection records yet.\n\n" + explainMissingHistory());
            return;
        }

        for (QueryDocumentSnapshot doc : snapshots) {
            String beaconId = safeValue(doc.getString("beaconId"), "Unknown beacon");
            String place = safeValue(doc.getString("place"), "Unknown checkpoint");
            Timestamp detected = doc.getTimestamp("detectedAtClient");
            String time = detected == null
                    ? "Detection time not available"
                    : DateFormat.getDateTimeInstance().format(detected.toDate());

            LinearLayout record = new LinearLayout(this);
            record.setOrientation(LinearLayout.VERTICAL);
            record.setPadding(dp(12), dp(12), dp(12), dp(12));
            record.setBackground(roundBackground(0xfff4f0ff, 14, 0xffece6fb));

            record.addView(text(beaconId + " · " + place, 16, true, INK));
            record.addView(text("Detected: " + time, 13, false, MUTED));

            LinearLayout.LayoutParams recordParams = margin(10);
            historyBox.addView(record, recordParams);
        }
    }

    /** Human-readable check without adding an ON/OFF control to the history screen. */
    private String explainMissingHistory() {
        if (!AutomaticBeaconTracking.enabledForCurrentUser(this)) {
            return "Automatic tracking is OFF for this account. "
                    + "Open Home > Profile > Location Tracking and choose ENABLE TRACKING. "
                    + "Existing history remains viewable without turning tracking on.";
        }
        if (!BlePrerequisites.ready(this)) {
            return "BLE scan cannot start: " + BlePrerequisites.status(this)
                    + ". Enable Bluetooth, device Location and precise Location / Nearby devices permissions.";
        }
        if (!BeaconTrackingService.isRunning()) {
            return "Automatic tracking is allowed but the background scanning service is not running. "
                    + "Return to Home while the app is visible to restart it. "
                    + "Then revisit Location History and tap Refresh.";
        }
        return "Tracking service is running. Move close to a registered Level 3 or Level 4 beacon "
                + "and keep it nearby for several advertisements. "
                + "History requires 3 sufficiently strong packets (-72 dBm or stronger) "
                + "within 15 seconds, followed by a successful Firestore write.";
    }

    private void confirmDeleteHistory() {
        if (repository == null || deleting) return;
        if (!isCurrentUser()) {
            Toast.makeText(this,AppLanguage.t(this, "Account changed. Please reopen this page."), Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Delete saved BLE history?"))
                .setMessage(AppLanguage.t(this, "This permanently removes your existing detection history and last-known location from Firebase. "
                        + "Automatic tracking stays enabled, so new detections may be saved afterward. "
                        + "This action cannot be undone."))
                .setNegativeButton(AppLanguage.t(this, "Cancel"), null)
                .setPositiveButton(AppLanguage.t(this, "DELETE"), (dialog, which) -> deleteHistory())
                .show();
    }

    private void deleteHistory() {
        if (repository == null || deleting) return;
        deleting = true;
        deleteButton.setEnabled(false);
        refreshButton.setEnabled(false);
        ++historyRequestVersion; // Ignore outdated history requests while deleting.
        historyBox.removeAllViews();
        addEmptyMessage("Deleting saved history…");

        // Important: do NOT stop BeaconTrackingService or disable auto tracking here.
        repository.deleteMyHistory((success, message) -> runOnUiThread(() -> {
            deleting = false;
            deleteButton.setEnabled(true);
            refreshButton.setEnabled(true);
            if (success) {
                BeaconTrackingService.clearCachedLast(this);
                Toast.makeText(this,AppLanguage.t(this, "Saved history deleted"), Toast.LENGTH_SHORT).show();
                refreshHistory();
            } else {
                historyBox.removeAllViews();
                addEmptyMessage("Delete failed: " + safeValue(message, "Unknown error"));
            }
        }));
    }

    private boolean isCurrentUser() {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        return repository != null && current != null
                && repository.userId().equals(current.getUid());
    }

    private void addEmptyMessage(String message) {
        TextView empty = text(message, 14, false, MUTED);
        empty.setPadding(dp(10), dp(18), dp(10), dp(22));
        historyBox.addView(empty);
    }

    private static String safeValue(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private static String safeMessage(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private int dp(int n) {
        return (int) (getResources().getDisplayMetrics().density * n + 0.5f);
    }

    private LinearLayout.LayoutParams margin(int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(bottom);
        return p;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(AppLanguage.t(this, value));
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private GradientDrawable roundBackground(int color, int radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        bg.setStroke(dp(1), strokeColor);
        return bg;
    }

    private Button button(String label, int background, int foreground) {
        Button b = new Button(this);
        b.setText(AppLanguage.t(this, label));
        b.setTextColor(foreground);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setBackground(roundBackground(background, 15, background));
        b.setMinHeight(dp(48));
        return b;
    }
}
