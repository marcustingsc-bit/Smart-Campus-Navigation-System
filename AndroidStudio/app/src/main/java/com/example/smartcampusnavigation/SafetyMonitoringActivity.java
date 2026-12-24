package com.example.smartcampusnavigation;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.google.firebase.Timestamp;

import java.text.DateFormat;
import java.util.Date;

/** Read-only admin monitoring. Firebase Security Rules are the real authorization boundary. */
public class SafetyMonitoringActivity extends LanguageActivity {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private LinearLayout content;
    private static final int INK = 0xff21193a;
    private static final int PURPLE = 0xff6643c6;
    private boolean verifiedAdmin = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        renderShell();
        checkAdmin();
    }

    private void renderShell() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xfff8f6ff);
        content = new LinearLayout(this);
        content.setPadding(dp(18),dp(24),dp(18),dp(20));
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        setContentView(scroll);
        Button back = new Button(this); back.setText(AppLanguage.t(this, "‹ Admin Dashboard"));
        back.setOnClickListener(v -> finish());
        content.addView(back);
        add("Safety Monitoring", 24, true);
        add("Last detected BLE checkpoint, not an exact or guaranteed live position. Only devices that explicitly enable tracking may upload records.", 13, false);
        add("Verifying administrator access…", 14, false);
    }

    private void checkAdmin() {
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        if (me == null) { add("Sign in as administrator.", 14, true); return; }
        String uid = me.getUid();
        db.collection("admins").document(uid).get(Source.SERVER)
                .addOnSuccessListener(this, doc -> {
                    FirebaseUser now = FirebaseAuth.getInstance().getCurrentUser();
                    if (now == null || !uid.equals(now.getUid()) || !doc.exists()
                            || !"admin".equals(doc.getString("role"))) {
                        add("Access denied: administrator role required.", 14, true); return;
                    }
                    verifiedAdmin = true;
                    showUsers();
                })
                .addOnFailureListener(this, error -> add("Admin verification failed (network required): " + error.getMessage(), 13, true));
    }

    private void showUsers() {
        if (!verifiedAdmin) return;
        content.removeViews(3, Math.max(0, content.getChildCount()-3));
        Button refresh = new Button(this); refresh.setText(AppLanguage.t(this, "Refresh latest detections"));
        refresh.setOnClickListener(v -> showUsers()); content.addView(refresh);
        add("Tracking history records (up to 50 users)", 16, true);
        db.collection("beaconTracking")
                .orderBy("lastClientDetectedAt", Query.Direction.DESCENDING)
                .limit(50).get(Source.SERVER)
                .addOnSuccessListener(this, users -> {
                    if (users.isEmpty()) add("No uploaded detection history found.", 14, false);
                    for (DocumentSnapshot user : users.getDocuments()) {
                        String lastId = str(user,"lastBeaconId");
                        String lastPlace = str(user,"lastPlace");
                        Timestamp detected = user.getTimestamp("lastClientDetectedAt");
                        Timestamp uploaded = user.getTimestamp("lastUploadedAt");
                        String ago = detected == null ? "No detection time"
                                : (Math.max(0, new Date().getTime() - detected.toDate().getTime())/60000L) + " min since device detection";
                        Boolean opted = user.getBoolean("trackingEnabled");
                        Button person = new Button(this);
                        String id = user.getId();
                        String label = id.length() > 12 ? id.substring(0,12) + "…" : id;
                        person.setAllCaps(false);
                        person.setText(AppLanguage.t(this, "User " + label + "\n" + lastId + " — " + lastPlace
                                + "\n" + ago + "\nSession setting: " + (Boolean.TRUE.equals(opted) ? "enabled*" : "off")
                                + "\nLast uploaded: " + format(uploaded) + "\nTap for event history"));
                        person.setOnClickListener(v -> showEvents(id));
                        content.addView(person, margin(12));
                    }
                    add("*Session setting may be stale after an abrupt phone shutdown. Device clock timestamps are not verified.", 12, false);
                })
                .addOnFailureListener(this, e -> add("Unable to read tracking records: " + e.getMessage(), 13, true));
    }

    private void showEvents(String uid) {
        if (!verifiedAdmin) return;
        content.removeViews(3, Math.max(0, content.getChildCount()-3));
        Button back = new Button(this); back.setText(AppLanguage.t(this, "‹ Back to all users"));
        back.setOnClickListener(v -> showUsers()); content.addView(back);
        add("User UID: " + uid, 14, true);
        add("Beacon detection history (up to 100 latest events)", 14, false);
        db.collection("beaconTracking").document(uid).collection("events")
                .orderBy("detectedAtClient", Query.Direction.DESCENDING)
                .limit(100).get(Source.SERVER)
                .addOnSuccessListener(this, results -> {
                    if (results.isEmpty()) add("No events uploaded.", 13, false);
                    for (DocumentSnapshot event : results.getDocuments()) {
                        Number floor = (Number) event.get("floor");
                        add(str(event,"beaconId") + " · " + str(event,"place")
                                + "\nFloor: " + (floor == null ? "?" : floor.intValue())
                                + " | RSSI: " + event.get("rssiDbm")
                                + "\nDevice detected: " + format(event.getTimestamp("detectedAtClient"))
                                + "\nServer uploaded: " + format(event.getTimestamp("uploadedAt")), 13, false);
                    }
                })
                .addOnFailureListener(this, e -> add("Unable to read events: " + e.getMessage(), 13, true));
    }

    private String str(DocumentSnapshot d, String key) {
        String v = d.getString(key); return v == null ? "?" : v;
    }
    private String format(Timestamp ts) {
        return ts == null ? "pending/unknown" : DateFormat.getDateTimeInstance().format(ts.toDate());
    }
    private LinearLayout.LayoutParams margin(int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin = dp(bottom); return lp;
    }
    private void add(String contentText, int size, boolean bold) {
        TextView text = new TextView(this);
        text.setText(AppLanguage.t(this, contentText)); text.setTextSize(size); text.setTextColor(bold?PURPLE:INK);
        text.setPadding(dp(5),dp(9),dp(5),dp(9));
        if (bold) text.setTypeface(null,Typeface.BOLD);
        content.addView(text, margin(10));
    }
    private int dp(int n) { return (int)(getResources().getDisplayMetrics().density * n + 0.5f); }
}
