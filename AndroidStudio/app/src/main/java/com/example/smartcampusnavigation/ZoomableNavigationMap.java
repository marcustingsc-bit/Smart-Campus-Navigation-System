package com.example.smartcampusnavigation;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Pinch, drag, double-tap and button zoom for the existing RouteMapView.
 * Only the floor-plan view is transformed: route, position and heading are
 * drawn by that same view, so normalized Firebase coordinates stay unchanged.
 *
 * This class is self-contained and does not change the BLE or camera logic.
 */
public class ZoomableNavigationMap extends FrameLayout {

    private static final float MIN_SCALE = 1f;
    private static final float MAX_SCALE = 5f;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private View mapContent;
    private LinearLayout controls;
    private float scale = MIN_SCALE;
    private float panX;
    private float panY;
    private float lastX;
    private float lastY;
    private boolean touchingControls;

    public ZoomableNavigationMap(Context context) {
        this(context, null);
    }

    public ZoomableNavigationMap(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ZoomableNavigationMap(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipChildren(true);
        setClipToPadding(true);
        setClickable(true);
        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float updated = clamp(scale * detector.getScaleFactor(),
                                MIN_SCALE, MAX_SCALE);
                        zoomAround(updated, detector.getFocusX(), detector.getFocusY());
                        return true;
                    }
                });
        gestureDetector = new GestureDetector(context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent event) {
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent event) {
                        resetZoom();
                        return true;
                    }
                });
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        if (getChildCount() == 0) return;
        if (mapContent == null) mapContent = getChildAt(0);
        if (controls == null) addZoomControls();
        post(this::applyTransform);
    }

    /** Support wrapping an existing XML RouteMapView from an Activity in Java. */
    public void setMapContent(View map) {
        if (map == null) return;
        if (map.getParent() instanceof ViewGroup) {
            ((ViewGroup) map.getParent()).removeView(map);
        }
        if (mapContent != null && mapContent != map) removeView(mapContent);
        mapContent = map;
        addView(map, 0, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        if (controls == null) addZoomControls();
        post(this::applyTransform);
    }

    private void addZoomControls() {
        controls = new LinearLayout(getContext());
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setBackgroundColor(Color.argb(225, 255, 255, 255));
        controls.setPadding(dp(2), dp(2), dp(2), dp(2));

        TextView plus = makeButton("+", "放大地图", 36, 22);
        TextView minus = makeButton("−", "缩小地图", 36, 22);
        TextView reset = makeButton("Reset", "重置地图缩放", 54, 12);
        plus.setOnClickListener(v -> zoomIn());
        minus.setOnClickListener(v -> zoomOut());
        reset.setOnClickListener(v -> resetZoom());
        controls.addView(plus);
        controls.addView(minus);
        controls.addView(reset);

        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        params.setMargins(dp(6), dp(6), 0, 0);
        addView(controls, params);
    }

    private TextView makeButton(String label, String description, int widthDp, int textSp) {
        TextView view = new TextView(getContext());
        view.setText(AppLanguage.t(getContext(), label));
        view.setTextSize(textSp);
        view.setTextColor(Color.rgb(54, 38, 90));
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(AppLanguage.t(getContext(), description));
        view.setClickable(true);
        view.setFocusable(true);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), dp(36)));
        return view;
    }

    private boolean isControlTouch(MotionEvent event) {
        if (controls == null || controls.getVisibility() != VISIBLE) return false;
        Rect area = new Rect();
        controls.getHitRect(area);
        return area.contains((int) event.getX(), (int) event.getY());
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchingControls = isControlTouch(event);
            if (!touchingControls && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        }
        // Let the buttons receive taps, but take all other touches for panning/zooming.
        return !touchingControls;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        gestureDetector.onTouchEvent(event);
        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                lastX = event.getX(0);
                lastY = event.getY(0);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1
                        && !scaleDetector.isInProgress() && scale > MIN_SCALE) {
                    panX += event.getX() - lastX;
                    panY += event.getY() - lastY;
                    applyTransform();
                }
                lastX = event.getX(0);
                lastY = event.getY(0);
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                int released = event.getActionIndex();
                int remaining = released == 0 ? 1 : 0;
                if (remaining < event.getPointerCount()) {
                    lastX = event.getX(remaining);
                    lastY = event.getY(remaining);
                }
                return true;
            case MotionEvent.ACTION_UP:
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Status text can change panel height; preserve the user's zoom instead of resetting.
        if (w != oldw || h != oldh) post(this::applyTransform);
    }

    public void zoomIn() {
        zoomAround(Math.min(MAX_SCALE, scale * 1.5f), getWidth() / 2f, getHeight() / 2f);
    }

    public void zoomOut() {
        zoomAround(Math.max(MIN_SCALE, scale / 1.5f), getWidth() / 2f, getHeight() / 2f);
    }

    public void resetZoom() {
        scale = MIN_SCALE;
        panX = 0f;
        panY = 0f;
        applyTransform();
    }

    private void zoomAround(float targetScale, float focusX, float focusY) {
        if (mapContent == null || getWidth() <= 0 || getHeight() <= 0) return;
        targetScale = clamp(targetScale, MIN_SCALE, MAX_SCALE);
        float ratio = targetScale / scale;
        float centeredX = focusX - getWidth() / 2f;
        float centeredY = focusY - getHeight() / 2f;
        panX = centeredX - ratio * (centeredX - panX);
        panY = centeredY - ratio * (centeredY - panY);
        scale = targetScale;
        applyTransform();
    }

    private void applyTransform() {
        if (mapContent == null || getWidth() <= 0 || getHeight() <= 0) return;
        float maxX = (scale - 1f) * getWidth() / 2f;
        float maxY = (scale - 1f) * getHeight() / 2f;
        panX = clamp(panX, -maxX, maxX);
        panY = clamp(panY, -maxY, maxY);
        mapContent.setPivotX(mapContent.getWidth() / 2f);
        mapContent.setPivotY(mapContent.getHeight() / 2f);
        mapContent.setScaleX(scale);
        mapContent.setScaleY(scale);
        mapContent.setTranslationX(panX);
        mapContent.setTranslationY(panY);
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
