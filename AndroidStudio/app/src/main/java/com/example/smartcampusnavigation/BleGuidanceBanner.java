package com.example.smartcampusnavigation;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * BLE checkpoint turn-by-turn guidance (on-screen, not a push notification).
 * On Level 4 the card sits BETWEEN camera and map and stays visible until the
 * next confirmed checkpoint. Other screens keep the previous short overlay.
 */
public final class BleGuidanceBanner {
    private static final long SAME_EVENT_COOLDOWN_MS = 60000L;
    private static final long OVERLAY_DURATION_MS = 7200L;

    private final Activity activity;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView banner;
    private FrameLayout currentSlot;
    // Non-XML reverse screens can supply the exact position of the BLE card.
    private FrameLayout preferredSlot;
    private String lastEventKey = "";
    private long lastEventAt = 0;
    private final Runnable hide = this::dismiss;

    public BleGuidanceBanner(Activity activity) {
        this.activity = activity;
    }

    public void setPreferredSlot(FrameLayout slot) {
        preferredSlot = slot;
    }

    private int dp(float size) {
        return Math.round(size * activity.getResources().getDisplayMetrics().density);
    }

    /** A confirmed checkpoint updates the next instruction without overlaying the camera. */
    public void show(String eventKey, String title, String instruction) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        long now = SystemClock.elapsedRealtime();
        String key = eventKey == null ? "" : eventKey;
        if (banner != null && key.equals(lastEventKey) && now - lastEventAt < SAME_EVENT_COOLDOWN_MS) {
            return;
        }
        lastEventKey = key;
        lastEventAt = now;
        dismiss();

        // This container is declared in activity_level4_navigation.xml.
        // Other activities (e.g., reverse Lab -> Lift) still use a short overlay.
        FrameLayout slot = preferredSlot != null
                ? preferredSlot : activity.findViewById(R.id.level4BleGuidanceSlot);
        FrameLayout parent = slot != null ? slot : activity.findViewById(android.R.id.content);
        if (parent == null) return;

        TextView view = new TextView(activity);
        banner = view;
        currentSlot = slot;
        view.setText(AppLanguage.t(activity, "📍 " + title + "\n" + instruction));
        view.setTextSize(15f);
        view.setTextColor(Color.WHITE);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setLineSpacing(dp(3), 1f);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        view.setContentDescription(AppLanguage.t(activity, title + ". " + instruction));
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(90, 62, 187));
        background.setCornerRadius(dp(18));
        view.setBackground(background);
        view.setElevation(dp(3));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(12);
        params.rightMargin = dp(12);

        if (slot != null) {
            // Real layout slot: persist until next confirmed checkpoint or leaving page.
            slot.removeAllViews();
            slot.addView(view, params);
            slot.setVisibility(View.VISIBLE);
        } else {
            // Backward-compatible fallback for other navigation pages.
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.topMargin = dp(78);
            parent.addView(view, params);
            view.setOnClickListener(v -> dismiss());
            ui.postDelayed(hide, OVERLAY_DURATION_MS);
        }
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(180L).start();
    }

    public void dismiss() {
        ui.removeCallbacks(hide);
        if (banner != null) {
            banner.animate().cancel();
            if (banner.getParent() instanceof ViewGroup) {
                ((ViewGroup) banner.getParent()).removeView(banner);
            }
            banner = null;
        }
        if (currentSlot != null) {
            currentSlot.setVisibility(View.GONE);
            currentSlot = null;
        }
    }

    public void release() {
        dismiss();
    }
}
