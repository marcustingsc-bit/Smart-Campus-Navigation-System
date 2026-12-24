package com.example.smartcampusnavigation;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Pan and pinch zoom for a RouteMapView without changing its internal
 * normalized coordinates, Firebase route, BLE tracking or drawing code.
 *
 * Gestures: pinch to zoom, one finger to pan when zoomed, double tap to reset.
 * Optional controls can call zoomIn(), zoomOut(), resetZoom().
 */
public class ZoomableRouteContainer extends FrameLayout {

    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 5.0f;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector tapDetector;
    private View mapContent;
    private float mapScale = MIN_SCALE;
    private float translateX = 0f;
    private float translateY = 0f;
    private float lastX = 0f;
    private float lastY = 0f;

    public ZoomableRouteContainer(Context context) {
        this(context, null);
    }

    public ZoomableRouteContainer(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ZoomableRouteContainer(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        setClipChildren(true);
        setClipToPadding(true);
        setClickable(true);
        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float target = clamp(mapScale * detector.getScaleFactor(),
                                MIN_SCALE, MAX_SCALE);
                        zoomAround(target, detector.getFocusX(), detector.getFocusY());
                        return true;
                    }
                });
        tapDetector = new GestureDetector(context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        resetZoom();
                        return true;
                    }
                });
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        if (getChildCount() > 0) {
            // The only child is RouteMapView. Scale it as a unit.
            mapContent = getChildAt(0);
            post(this::applyTransform);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) {
            post(this::resetZoom);
        }
    }

    /** RouteMapView itself has no clickable children: handle map gestures here. */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        tapDetector.onTouchEvent(event);
        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1 && !scaleDetector.isInProgress()
                        && mapScale > MIN_SCALE) {
                    translateX += event.getX() - lastX;
                    translateY += event.getY() - lastY;
                    applyTransform();
                }
                lastX = event.getX();
                lastY = event.getY();
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // Continue smooth dragging with the remaining finger.
                int pointerUp = event.getActionIndex();
                int remaining = pointerUp == 0 ? 1 : 0;
                if (remaining < event.getPointerCount()) {
                    lastX = event.getX(remaining);
                    lastY = event.getY(remaining);
                }
                break;
            case MotionEvent.ACTION_UP:
                performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
                break;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    public void zoomIn() {
        zoomAround(Math.min(MAX_SCALE, mapScale * 1.5f),
                getWidth() / 2f, getHeight() / 2f);
    }

    public void zoomOut() {
        zoomAround(Math.max(MIN_SCALE, mapScale / 1.5f),
                getWidth() / 2f, getHeight() / 2f);
    }

    public void resetZoom() {
        mapScale = MIN_SCALE;
        translateX = 0f;
        translateY = 0f;
        applyTransform();
    }

    private void zoomAround(float target, float focusX, float focusY) {
        if (mapContent == null || getWidth() == 0 || getHeight() == 0) return;
        target = clamp(target, MIN_SCALE, MAX_SCALE);
        float ratio = target / mapScale;
        float relativeX = focusX - getWidth() / 2f;
        float relativeY = focusY - getHeight() / 2f;
        // Keep the map point under the user's fingers at the same screen position.
        translateX = relativeX - ratio * (relativeX - translateX);
        translateY = relativeY - ratio * (relativeY - translateY);
        mapScale = target;
        applyTransform();
    }

    private void applyTransform() {
        if (mapContent == null || getWidth() == 0 || getHeight() == 0) return;
        float maxX = (mapScale - MIN_SCALE) * getWidth() / 2f;
        float maxY = (mapScale - MIN_SCALE) * getHeight() / 2f;
        translateX = clamp(translateX, -maxX, maxX);
        translateY = clamp(translateY, -maxY, maxY);
        mapContent.setPivotX(mapContent.getWidth() / 2f);
        mapContent.setPivotY(mapContent.getHeight() / 2f);
        mapContent.setScaleX(mapScale);
        mapContent.setScaleY(mapScale);
        mapContent.setTranslationX(translateX);
        mapContent.setTranslationY(translateY);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
