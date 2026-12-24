package com.example.smartcampusnavigation;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.firestore.Source;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/** User-owned Firestore records; Firestore Security Rules MUST enforce access control. */
public final class BeaconHistoryRepository {
    public interface Result { void done(boolean success, String message); }

    // Shared across both the background scanner and navigation scanner.
    // Avoid two history entries when they confirm the same beacon almost together.
    private static final Object RECENT_LOCK = new Object();
    private static final Map<String, Long> RECENT_QUEUED = new HashMap<>();
    private static final long SAME_BEACON_DEDUP_MS = 25_000L;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final String uid;
    private final String sessionId;

    private BeaconHistoryRepository(String uid) {
        this.uid = uid;
        this.sessionId = db.collection("beaconTracking").document().getId();
    }

    public static BeaconHistoryRepository forSignedInUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : new BeaconHistoryRepository(user.getUid());
    }

    public String userId() { return uid; }
    private DocumentReference userDoc() { return db.collection("beaconTracking").document(uid); }

    public void updateSession(boolean enabled, Result result) {
        if (!isSameUser()) { result.done(false, "Sign-in changed. Tracking stopped."); return; }
        Map<String,Object> data = new HashMap<>();
        data.put("ownerUid", uid);
        data.put("trackingEnabled", enabled);
        data.put("updatedAt", FieldValue.serverTimestamp());
        if (enabled) {
            data.put("sessionStartedAt", FieldValue.serverTimestamp());
            data.put("lastSessionId", sessionId);
        } else {
            data.put("sessionStoppedAt", FieldValue.serverTimestamp());
        }
        userDoc().set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> result.done(true, enabled ? "Tracking enabled" : "Tracking stopped"))
                .addOnFailureListener(error -> result.done(false, error.getMessage()));
    }

    /** One event document per confirmed checkpoint; never overwrite earlier events. */
    public void record(BeaconCheckpointRegistry.Checkpoint cp, int rssi, Result result) {
        if (!isSameUser()) { result.done(false, "User has changed; event not saved."); return; }
        // This check is process-wide: navigation and the background service may both
        // submit the same physical checkpoint. Do not block the first real event.
        final String dedupKey = uid + "|" + cp.mac;
        final long queuedAt = android.os.SystemClock.elapsedRealtime();
        synchronized (RECENT_LOCK) {
            Long previous = RECENT_QUEUED.get(dedupKey);
            if (previous != null && queuedAt - previous < SAME_BEACON_DEDUP_MS
                    && queuedAt >= previous) {
                result.done(true, "Recent checkpoint already queued");
                return;
            }
            RECENT_QUEUED.put(dedupKey, queuedAt);
        }
        Timestamp detectedOnPhone = new Timestamp(new Date());
        DocumentReference parent = userDoc();
        DocumentReference event = parent.collection("events").document();
        Map<String,Object> history = new HashMap<>();
        history.put("beaconId", cp.id);
        history.put("beaconMac", cp.mac);
        history.put("place", cp.place);
        history.put("campus", cp.campus);
        history.put("floor", cp.floor);
        history.put("rssiDbm", rssi);
        history.put("sessionId", sessionId);
        history.put("detectedAtClient", detectedOnPhone);
        history.put("uploadedAt", FieldValue.serverTimestamp());
        history.put("kind", "beacon_proximity_detection");

        Map<String,Object> latest = new HashMap<>();
        latest.put("ownerUid", uid);
        latest.put("trackingEnabled", true);
        latest.put("lastBeaconId", cp.id);
        latest.put("lastBeaconMac", cp.mac);
        latest.put("lastPlace", cp.place);
        latest.put("lastCampus", cp.campus);
        latest.put("lastFloor", cp.floor);
        latest.put("lastRssiDbm", rssi);
        latest.put("lastClientDetectedAt", detectedOnPhone);
        latest.put("lastUploadedAt", FieldValue.serverTimestamp());
        latest.put("updatedAt", FieldValue.serverTimestamp());

        WriteBatch batch = db.batch();
        batch.set(event, history);
        batch.set(parent, latest, SetOptions.merge());
        batch.commit()
                .addOnSuccessListener(unused -> result.done(true, "Checkpoint uploaded"))
                .addOnFailureListener(error -> {
                    // A failed write must not suppress the user's next retry.
                    synchronized (RECENT_LOCK) {
                        Long saved = RECENT_QUEUED.get(dedupKey);
                        if (saved != null && saved == queuedAt) RECENT_QUEUED.remove(dedupKey);
                    }
                    result.done(false, error.getMessage());
                });
    }

    /** Permanently delete this user's own stored history. Requires network, runs in 100-event pages. */
    public void deleteMyHistory(Result result) {
        if (!isSameUser()) { result.done(false, "Sign in to delete your own history."); return; }
        deletePage(result);
    }

    private void deletePage(Result result) {
        if (!isSameUser()) { result.done(false, "Authentication changed."); return; }
        userDoc().collection("events").limit(100).get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.isEmpty()) {
                        userDoc().delete()
                                .addOnSuccessListener(unused -> result.done(true, "History permanently deleted."))
                                .addOnFailureListener(e -> result.done(false, e.getMessage()));
                        return;
                    }
                    WriteBatch batch = db.batch();
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments())
                        batch.delete(doc.getReference());
                    batch.commit()
                            .addOnSuccessListener(unused -> deletePage(result))
                            .addOnFailureListener(e -> result.done(false, e.getMessage()));
                })
                .addOnFailureListener(e -> result.done(false,
                        "Deletion requires network and Firestore permission: " + e.getMessage()));
    }

    private boolean isSameUser() {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        return current != null && uid.equals(current.getUid());
    }
}
