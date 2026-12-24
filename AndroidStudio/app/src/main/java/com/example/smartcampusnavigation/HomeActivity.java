package com.example.smartcampusnavigation;

import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.os.Bundle;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.app.ActivityCompat;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.DocumentSnapshot;
import java.util.HashSet;
import java.util.Set;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.HashMap;
import java.util.Map;

public class HomeActivity extends LanguageActivity {

    private LinearLayout btnFacilities;
    private LinearLayout btnFavourites;
    private LinearLayout btnAnnouncements;

    private LinearLayout btnViewCampusMap;
    private LinearLayout btnRecentRoute;

    private TextView btnProfile;
    private TextView btnNotification;
    // Red dot over the Announcements card (the Home bell remains hidden).
    private Drawable announcementsBadge;
    private ListenerRegistration announcementsListener;
    private final Set<String> publishedAnnouncementIds = new HashSet<>();
    private static final String ANNOUNCEMENT_TOPIC = "scns_announcements";
    private static final int REQUEST_NOTIFICATION_PERMISSION = 3301;

    private android.widget.Button btnStartNavigation;

    private TextView txtWelcome;
    private TextView txtCurrentLocation;

    private FirebaseAuth mAuth;

    private static final String PROFILE_PREFS = "smart_campus_profile_v1";
    private static final int DARK = Color.rgb(28, 25, 55);
    private static final int PURPLE = Color.rgb(108, 76, 207);

    // Loaded from users/{uid}; never reuse another account's profile.
    private final Map<String, Object> profileFields = new HashMap<>();
    private String profileUid;
    private boolean profileLoaded;
    private Drawable incompleteBadge;

    // Automatic 5-second photo carousel in the existing Home header.
    private CampusHeaderCarousel headerCarousel;

    @Override
    protected void onStart() {
        super.onStart();
        listenForAnnouncements();
    }

    @Override
    protected void onStop() {
        if (announcementsListener != null) {
            announcementsListener.remove();
            announcementsListener = null;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // A notification is only marked read after its card is opened.
        // This refreshes the red dot when returning from the announcements page.
        refreshAnnouncementsBadge();
        RecentRouteStore.bindToHome(this);
        updateWelcomeName();
        refreshProfileFromFirestore();
        // Show campus photos whenever Home is visible.
        if (headerCarousel != null) headerCarousel.start();
        // First time: explain and request permission to save BLE history.
        // After opt-in: start automatically on Home, while the Activity is visible.
        AutomaticBeaconTracking.offerOrResume(this);
    }

    @Override
    protected void onPause() {
        // Avoid an animation/timer running behind other Activities.
        if (headerCarousel != null) headerCarousel.stop();
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_home);
        ClassroomUi.fitHomeInsets(this);

        // The existing layout already calls this purple/orange top area
        // "homeHeader" (see ClassroomUi.fitHomeInsets). No XML ID changes needed.
        android.view.View homeHeader = findViewById(R.id.homeHeader);
        if (homeHeader != null) {
            headerCarousel = new CampusHeaderCarousel(
                    homeHeader,
                    R.drawable.campus_stampin,
                    R.drawable.campus_tropic_city);
        } else {
            Toast.makeText(this,AppLanguage.t(this, "Home header not found"), Toast.LENGTH_LONG).show();
        }


        // =====================================
        // FIREBASE
        // =====================================

        mAuth =
                FirebaseAuth.getInstance();


        // =====================================
        // CONNECT XML
        // =====================================

        txtWelcome =
                findViewById(
                        R.id.txtWelcome
                );


        txtCurrentLocation =
                findViewById(
                        R.id.txtCurrentLocation
                );


        btnProfile =
                findViewById(
                        R.id.btnProfile
                );

        // Keep the warning anchored to the avatar's upper-right corner even
        // after a device rotation or a layout resize. No layout XML edits.
        if (btnProfile != null) {
            btnProfile.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                  oldLeft, oldTop, oldRight, oldBottom) ->
                    positionProfileBadge());
        }


        // Reuse the former notification bell's top-right position as an icon-only
        // language switcher. Announcements are still under All Services and
        // Firebase Cloud Messaging push notifications remain enabled below.
        // No layout XML / AndroidManifest changes are necessary.
        btnNotification = findViewById(R.id.btnNotification);
        if (btnNotification != null) {
            btnNotification.setVisibility(View.VISIBLE);
            btnNotification.setText("🌐");
            btnNotification.setTextSize(25f);
            btnNotification.setGravity(Gravity.CENTER);
            btnNotification.setContentDescription(AppLanguage.t(this, "Choose Language"));
            btnNotification.setOnClickListener(v -> AppLanguage.choose(HomeActivity.this));
        }
        CampusMessagingService.ensureChannel(this);
        FirebaseMessaging.getInstance().subscribeToTopic(ANNOUNCEMENT_TOPIC)
                .addOnSuccessListener(unused -> android.util.Log.i(
                        "SCNS_PUSH", "Topic subscription OK: " + ANNOUNCEMENT_TOPIC))
                .addOnFailureListener(e -> android.util.Log.e(
                        "SCNS_PUSH", "FCM topic subscription FAILED", e));
        // Debug-only device token for Firebase Console > Messaging > Send test message.
        // Do not include the token in public bug reports or screenshots.
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                android.util.Log.e("SCNS_PUSH", "FCM getToken FAILED", task.getException());
                return;
            }
            boolean debuggable = (getApplicationInfo().flags
                    & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (debuggable) android.util.Log.i("SCNS_PUSH", "FCM_TEST_TOKEN: " + task.getResult());
        });
        // Only the system can grant Android 13+ notification permission.
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATION_PERMISSION);
        }


        btnStartNavigation =
                findViewById(
                        R.id.btnStartNavigation
                );


        btnFacilities =
                findViewById(
                        R.id.btnFacilities
                );


        btnFavourites =
                findViewById(
                        R.id.btnFavourites
                );


        btnAnnouncements =
                findViewById(
                        R.id.btnAnnouncements
                );
        if (btnAnnouncements != null) {
            btnAnnouncements.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                        oldLeft, oldTop, oldRight, oldBottom) -> positionAnnouncementsBadge());
        }

        btnViewCampusMap = findViewById(R.id.btnViewCampusMap);

        btnRecentRoute =
                findViewById(
                        R.id.btnRecentRoute
                );


        // Show the user's Firestore registered Full Name, not a device-only alias.
        updateWelcomeName();
        updateProfileBadge();


        // =====================================
        // CURRENT LOCATION
        // =====================================

        txtCurrentLocation.setText(AppLanguage.t(this, 
                "📍 Current Location: Not detected"
        ));


        // =====================================
        // START NAVIGATION
        // =====================================

        btnStartNavigation
                .setOnClickListener(v -> {

                    Intent intent =
                            new Intent(
                                    HomeActivity.this,
                                    NavigationActivity.class
                            );

                    startActivity(intent);

                });


        // Browse floorplans independently of navigation
        btnViewCampusMap.setOnClickListener(v ->
                startActivity(new Intent(HomeActivity.this,
                        CampusMapBrowserActivity.class)));


        // =====================================
        // FACILITIES
        // =====================================

        btnFacilities.setOnClickListener(v -> startActivity(new Intent(this, FacilitiesActivity.class)));


        // =====================================
        // FAVOURITES
        // =====================================

        btnFavourites
                .setOnClickListener(v -> {

                    Intent intent =
                            new Intent(
                                    HomeActivity.this,
                                    FavouritesActivity.class
                            );

                    startActivity(intent);

                });


        // =====================================
        // ANNOUNCEMENTS
        // =====================================

        // Restore the original All Services card shown in the FYP poster.
        // Retain the improved Firestore-backed list and push notification support.
        restoreAnnouncementsCardLabel(btnAnnouncements);
        if (btnAnnouncements != null) {
            btnAnnouncements.setOnClickListener(v -> PublicCampusActivity.open(this, "announcements"));
        }
        refreshAnnouncementsBadge();


        // =====================================
        // RECENT ROUTE
        // Open the last route selected in Campus Navigation.
        // =====================================

        btnRecentRoute.setOnClickListener(v -> RecentRouteStore.reopen(this));


        // =====================================
        // PROFILE
        // =====================================

        btnProfile
                .setOnClickListener(v -> {

                    showProfileMenu();

                });


        // Help & Support is available in Profile instead of the old Fix Bug entry.
    }


    /** Listen to published notices while Home is visible. No new Firestore writes. */
    private void listenForAnnouncements() {
        if (announcementsListener != null) return;
        announcementsListener = FirebaseFirestore.getInstance()
                .collection("announcements")
                .whereEqualTo("published", true)
                .limit(100) // Same published messages shown by PublicCampusActivity.
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        android.util.Log.w("SCNS_ANNOUNCEMENTS", "Unread badge listener failed", error);
                        return; // Keep the previous badge when offline / access fails.
                    }
                    if (snapshots == null) return;
                    publishedAnnouncementIds.clear();
                    for (DocumentSnapshot document : snapshots.getDocuments()) {
                        publishedAnnouncementIds.add(document.getId());
                    }
                    refreshAnnouncementsBadge();
                });
    }

    /** Uses the *same* local per-account read flags as the Notifications page. */
    private void refreshAnnouncementsBadge() {
        if (btnAnnouncements == null) return;
        Set<String> readIds = PublicCampusActivity.readAnnouncementIds(this);
        boolean hasUnread = false;
        for (String id : publishedAnnouncementIds) {
            if (!readIds.contains(id)) {
                hasUnread = true;
                break;
            }
        }
        if (hasUnread) {
            if (announcementsBadge == null) {
                announcementsBadge = new AnnouncementDotDrawable();
                btnAnnouncements.getOverlay().add(announcementsBadge);
            }
            positionAnnouncementsBadge();
        } else if (announcementsBadge != null) {
            btnAnnouncements.getOverlay().remove(announcementsBadge);
            announcementsBadge = null;
        }
        btnAnnouncements.setContentDescription(AppLanguage.t(this, 
                hasUnread ? "Announcements, unread messages" : "Announcements"));
    }

    private void positionAnnouncementsBadge() {
        if (btnAnnouncements == null || announcementsBadge == null) return;
        int size = dp(19);
        int rightInset = dp(17);
        int topInset = dp(9);
        int right = btnAnnouncements.getWidth() - rightInset;
        if (right <= size) return;
        announcementsBadge.setBounds(right - size, topInset, right, topInset + size);
        btnAnnouncements.invalidate();
    }

    /** Small red status dot; rendered above the card without any XML changes. */
    private final class AnnouncementDotDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = Math.min(b.width(), b.height()) / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(227, 35, 45));
            canvas.drawCircle(cx, cy, radius - dp(1), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, radius - dp(1), paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public void setAlpha(int alpha) { /* Status dot uses an opaque color. */ }
        @Override public void setColorFilter(ColorFilter filter) { /* No tint. */ }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Restore the Announcements title and loudspeaker icon without changing XML. */
    private void restoreAnnouncementsCardLabel(View view) {
        if (view == null) return;
        view.setContentDescription(AppLanguage.t(this, "Announcements"));
        if (view instanceof TextView) {
            TextView label = (TextView) view;
            String text = String.valueOf(label.getText()).trim();
            if ("Help & Support".equalsIgnoreCase(text)
                    || "Announcements".equalsIgnoreCase(text)) {
                label.setText(AppLanguage.t(this, "Announcements"));
            } else if (text.contains("❓") || text.contains("❔")
                    || text.contains("📢") || text.contains("📣") || text.contains("📯")) {
                label.setText(AppLanguage.t(this, "📢"));
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup children = (ViewGroup) view;
            for (int i = 0; i < children.getChildCount(); i++) {
                restoreAnnouncementsCardLabel(children.getChildAt(i));
            }
        }
    }

    // =========================================
    // PROFILE PANEL — no new XML / Manifest required
    // =========================================

    private String profileKey() {
        if (mAuth.getCurrentUser() != null) {
            return "display_name_" + mAuth.getCurrentUser().getUid();
        }
        return "display_name_guest";
    }

    private String accountEmail() {
        if (mAuth.getCurrentUser() != null && mAuth.getCurrentUser().getEmail() != null) {
            return mAuth.getCurrentUser().getEmail();
        }
        return "Not signed in";
    }

    private String displayName() {
        // A newly registered fullName always wins, then legacy username for old accounts.
        String stored = CampusUserProfile.fullName(profileFields);
        if (!stored.isEmpty()) return stored;
        if (mAuth != null && mAuth.getCurrentUser() != null) {
            String firebaseName = mAuth.getCurrentUser().getDisplayName();
            if (firebaseName != null && !firebaseName.trim().isEmpty()) return firebaseName.trim();
        }
        // Compatibility fallback only: old device-only display names must not override Full Name.
        SharedPreferences prefs = getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE);
        String legacy = prefs.getString(profileKey(), "");
        if (legacy != null && !legacy.trim().isEmpty()) return legacy.trim();
        String email = accountEmail();
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : "User";
    }

    private void updateWelcomeName() {
        if (txtWelcome != null && mAuth != null) {
            txtWelcome.setText(AppLanguage.t(this, "Welcome, " + displayName()));
        }
    }

    /** Refresh on every Home visit so changes made on another device are reflected. */
    private void refreshProfileFromFirestore() {
        FirebaseUser current = mAuth == null ? null : mAuth.getCurrentUser();
        if (current == null) {
            profileUid = null;
            profileFields.clear();
            profileLoaded = false;
            updateWelcomeName();
            updateProfileBadge();
            return;
        }
        String uid = current.getUid();
        if (!uid.equals(profileUid)) {
            profileUid = uid;
            profileFields.clear();
            profileLoaded = false;
            updateWelcomeName();
        }
        updateProfileBadge();
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnCompleteListener(this, task -> {
                    FirebaseUser active = mAuth.getCurrentUser();
                    if (active == null || !uid.equals(active.getUid()) || isFinishing()) return;
                    if (task.isSuccessful()) {
                        profileFields.clear();
                        if (task.getResult() != null && task.getResult().getData() != null) {
                            profileFields.putAll(task.getResult().getData());
                        }
                        profileLoaded = true;
                        updateWelcomeName();
                    }
                    // On failure / unknown data, keep the warning visible rather
                    // than incorrectly claiming the profile is complete.
                    updateProfileBadge();
                });
    }

    /** Red ! over Profile until all required details are saved; guests have no badge. */
    private void updateProfileBadge() {
        if (btnProfile == null) return;
        if (incompleteBadge != null) {
            btnProfile.getOverlay().remove(incompleteBadge);
            incompleteBadge = null;
        }
        FirebaseUser current = mAuth == null ? null : mAuth.getCurrentUser();
        boolean incomplete = current != null &&
                (!profileLoaded || !CampusUserProfile.complete(profileFields, current));
        if (!incomplete) {
            btnProfile.setContentDescription(AppLanguage.t(this, "Profile"));
            return;
        }
        incompleteBadge = new ProfileAlertDrawable(dp(20));
        btnProfile.getOverlay().add(incompleteBadge);
        btnProfile.setContentDescription(AppLanguage.t(this, "Profile — missing required information, tap to complete"));
        // Badge sits directly on the Home avatar (not inside the popup menu).
        btnProfile.post(this::positionProfileBadge);
    }

    private void positionProfileBadge() {
        if (btnProfile == null || incompleteBadge == null) return;
        final int diameter = dp(20);
        final int w = btnProfile.getWidth();
        final int h = btnProfile.getHeight();
        if (w <= 0 || h <= 0) return;
        // Top-right of the actual avatar. Keep inside its bounds so the red
        // exclamation stays visible even if the surrounding header clips views.
        incompleteBadge.setBounds(Math.max(0, w - diameter), 0,
                w, Math.min(h, diameter));
        btnProfile.invalidate();
    }

    private static final class ProfileAlertDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        ProfileAlertDrawable(int size) { this.size = size; }
        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float x = b.centerX();
            float y = b.centerY();
            paint.setStyle(Paint.Style.FILL);
            float radius = Math.min(b.width(), b.height()) * .49f;
            // White outline makes the badge clear on both dark photo and white avatar.
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(Color.rgb(221, 34, 51));
            canvas.drawCircle(x, y, radius * .82f, paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(size * .73f);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText("!", x, y - (fm.ascent + fm.descent) / 2, paint);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(AppLanguage.t(this, value));
        t.setTextColor(color);
        t.setTextSize(sizeSp);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private void addOption(LinearLayout parent, String icon, String label,
                           String detail, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(13), dp(12), dp(13));
        row.setBackground(rounded(Color.rgb(247, 247, 251), 14));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(8);
        parent.addView(row, rowParams);

        TextView symbol = text(icon, 22, PURPLE, false);
        row.addView(symbol, new LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        row.addView(labels, contentParams);
        labels.addView(text(label, 15, DARK, true));
        if (detail != null && !detail.isEmpty()) {
            TextView sub = text(detail, 12, Color.rgb(112, 109, 126), false);
            sub.setPadding(0, dp(3), 0, 0);
            labels.addView(sub);
        }
        row.addView(text("›", 26, PURPLE, false));
        row.setOnClickListener(v -> onClick.run());
    }

    private void showProfileMenu() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(21), dp(20), dp(20));
        root.setBackground(rounded(Color.WHITE, 24));
        scroll.addView(root);

        TextView title = text("My Profile", 23, DARK, true);
        root.addView(title);

        FirebaseUser signedIn = mAuth.getCurrentUser();
        if (signedIn != null) {
            int left = CampusUserProfile.fieldsRemaining(profileFields, signedIn);
            if (!profileLoaded || left > 0) {
                TextView warning = text(profileLoaded
                                ? "❗ Profile incomplete · " + left + " required fields remaining"
                                : "❗ Profile information not yet verified",
                        13, Color.rgb(185, 36, 52), true);
                warning.setPadding(dp(9), dp(11), dp(9), dp(9));
                root.addView(warning);
            } else {
                TextView done = text("✓ Profile complete", 13,
                        Color.rgb(33, 119, 80), true);
                done.setPadding(dp(9), dp(11), dp(9), dp(9));
                root.addView(done);
            }
        }

        TextView avatar = text("👤", 30, Color.WHITE, false);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(rounded(PURPLE, 36));
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(66), dp(66));
        avatarParams.gravity = Gravity.CENTER_HORIZONTAL;
        avatarParams.topMargin = dp(14);
        root.addView(avatar, avatarParams);

        TextView nameView = text(displayName(), 20, DARK, true);
        nameView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = dp(10);
        root.addView(nameView, nameParams);

        TextView emailView = text(accountEmail(), 13, Color.rgb(112, 109, 126), false);
        emailView.setGravity(Gravity.CENTER_HORIZONTAL);
        emailView.setPadding(0, dp(4), 0, dp(12));
        root.addView(emailView);

        TextView schoolTitle = text("UNIVERSITY", 11, PURPLE, true);
        schoolTitle.setPadding(0, dp(8), 0, dp(4));
        root.addView(schoolTitle);
        TextView school = text("Sarawak Tun Openg University of Technology (TAHOTECH)",
                13, DARK, false);
        school.setPadding(dp(12), dp(12), dp(12), dp(12));
        school.setBackground(rounded(Color.rgb(241, 239, 251), 12));
        root.addView(school);

        TextView actionTitle = text("ACCOUNT SETTINGS", 11, PURPLE, true);
        actionTitle.setPadding(0, dp(18), 0, dp(10));
        root.addView(actionTitle);

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(scroll).create();

        addOption(root, "✎", "Edit Profile", "Name, student ID, birthday, address and emergency contact", () -> {
            dialog.dismiss();
            showEditProfile();
        });
        addOption(root, "🔒", "Reset password", "Send a reset link to your account email", () -> {
            dialog.dismiss();
            confirmPasswordReset();
        });
        addOption(root, "❓", "Help & Support", "User guide, FAQ and Report a Bug", () -> {
            dialog.dismiss();
            PublicCampusActivity.open(this, "help");
        });
        // If tracking is off, allow a deliberate one-time opt-in from Profile.
        // The BLE Location History page remains history-only (no tracking switch on it).
        addOption(root, "⌖", "Location Tracking",
                AutomaticBeaconTracking.enabledForCurrentUser(this)
                        ? "Automatic BLE tracking enabled · view history"
                        : "Tracking off · enable it or view history", () -> {
                    dialog.dismiss();
                    if (AutomaticBeaconTracking.enabledForCurrentUser(this)) {
                        startActivity(new Intent(this, BeaconTrackingActivity.class));
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle(AppLanguage.t(this, "BLE Location History"))
                                .setMessage(AppLanguage.t(this, "Automatic BLE history tracking is currently off for this account. "
                                        + "You can view existing records without enabling tracking, or "
                                        + "review the safety tracking disclosure and opt in."))
                                .setPositiveButton(AppLanguage.t(this, "ENABLE TRACKING"), (d, which) ->
                                        AutomaticBeaconTracking.requestEnableFromProfile(this))
                                .setNeutralButton(AppLanguage.t(this, "VIEW HISTORY"), (d, which) ->
                                        startActivity(new Intent(this, BeaconTrackingActivity.class)))
                                .setNegativeButton(AppLanguage.t(this, "CANCEL"), null)
                                .show();
                    }
                });

        TextView logout = text("LOG OUT", 15, Color.WHITE, true);
        logout.setGravity(Gravity.CENTER);
        logout.setBackground(rounded(PURPLE, 30));
        logout.setPadding(dp(12), dp(14), dp(12), dp(14));
        LinearLayout.LayoutParams logoutParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        logoutParams.topMargin = dp(8);
        root.addView(logout, logoutParams);
        logout.setOnClickListener(v -> {
            dialog.dismiss();
            new AlertDialog.Builder(this)
                    .setTitle(AppLanguage.t(this, "Log out?"))
                    .setMessage(AppLanguage.t(this, "You will need to sign in again to access your account."))
                    .setNegativeButton(AppLanguage.t(this, "CANCEL"), null)
                    .setPositiveButton(AppLanguage.t(this, "LOG OUT"), (d, which) -> logoutUser())
                    .show();
        });

        TextView close = text("CLOSE", 13, PURPLE, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(15), 0, dp(3));
        root.addView(close);
        close.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    Math.min(dp(440), (int)(getResources().getDisplayMetrics().widthPixels * .92f)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showEditProfile() {
        FirebaseUser current = mAuth.getCurrentUser();
        if (current == null) {
            Toast.makeText(this,AppLanguage.t(this, "Sign in to edit your profile."), Toast.LENGTH_LONG).show();
            return;
        }
        // Do not overwrite an existing server profile with blank fields when the
        // initial data has not been loaded yet.
        if (!profileLoaded) {
            Toast.makeText(this,AppLanguage.t(this, "Loading your profile..."), Toast.LENGTH_SHORT).show();
            String uid = current.getUid();
            FirebaseFirestore.getInstance().collection("users").document(uid).get()
                    .addOnCompleteListener(this, task -> {
                        FirebaseUser active = mAuth.getCurrentUser();
                        if (active == null || !uid.equals(active.getUid()) || isFinishing()) return;
                        if (!task.isSuccessful()) {
                            Toast.makeText(this,AppLanguage.t(this, "Unable to load profile. Check your connection."),
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        profileFields.clear();
                        if (task.getResult() != null && task.getResult().getData() != null) {
                            profileFields.putAll(task.getResult().getData());
                        }
                        profileLoaded = true;
                        updateWelcomeName();
                        updateProfileBadge();
                        openProfileEditor(active);
                    });
            return;
        }
        openProfileEditor(current);
    }

    private void openProfileEditor(FirebaseUser account) {
        new CampusEditProfileDialog(this, account, profileFields, updated -> {
            if (mAuth.getCurrentUser() == null ||
                    !account.getUid().equals(mAuth.getCurrentUser().getUid())) return;
            profileFields.clear();
            profileFields.putAll(updated);
            profileLoaded = true;
            updateWelcomeName();
            updateProfileBadge();
            showProfileMenu();
        }).show();
    }

    private void confirmPasswordReset() {
        String email = accountEmail();
        if (mAuth.getCurrentUser() == null || !email.contains("@")) {
            Toast.makeText(this,AppLanguage.t(this, "Sign in with an email account first."),
                    Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Reset password"))
                .setMessage(AppLanguage.t(this, "Send a Firebase password-reset link to " + email + "?"))
                .setNegativeButton(AppLanguage.t(this, "CANCEL"), null)
                .setPositiveButton(AppLanguage.t(this, "SEND"), (dialog, which) ->
                        mAuth.sendPasswordResetEmail(email).addOnCompleteListener(task -> {
                            if (task.isSuccessful()) {
                                Toast.makeText(this,AppLanguage.t(this, "If this account supports password reset, check your email."),
                                        Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(this,AppLanguage.t(this, "Unable to send reset email. Check your connection."),
                                        Toast.LENGTH_LONG).show();
                            }
                        })).show();
    }


    // =========================================
    // LOGOUT
    // =========================================

    private void logoutUser() {

        BeaconTrackingService.stopForLogout(this);
        mAuth.signOut();


        Intent intent =
                new Intent(
                        HomeActivity.this,
                        MainActivity.class
                );


        intent.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK
                        |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK

        );


        startActivity(intent);

        finish();
    }
}