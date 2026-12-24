package com.example.smartcampusnavigation;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * Map image only: pinch zoom, drag and double-tap reset.
 * This view DOES NOT draw navigation routes or current-location markers.
 */
public class ZoomableFloorView extends AppCompatImageView {

    private final Matrix mapMatrix = new Matrix();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector tapDetector;

    private float fittedScale = 1f;
    private float currentScale = 1f;
    private float lastX;
    private float lastY;
    private boolean dragging = false;

    public ZoomableFloorView(@NonNull Context context) {
        this(context, null);
    }

    public ZoomableFloorView(@NonNull Context context,
                             @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ZoomableFloorView(@NonNull Context context,
                             @Nullable AttributeSet attrs,
                             int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setScaleType(ScaleType.MATRIX);
        setBackgroundColor(0xFFFFFFFF);
        setClickable(true);

        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        if (getDrawable() == null) return false;
                        float factor = detector.getScaleFactor();
                        float target = currentScale * factor;
                        float min = fittedScale;
                        float max = fittedScale * 5f;
                        if (target < min) factor = min / currentScale;
                        if (target > max) factor = max / currentScale;
                        currentScale *= factor;
                        mapMatrix.postScale(factor, factor,
                                detector.getFocusX(), detector.getFocusY());
                        keepInBounds();
                        setImageMatrix(mapMatrix);
                        return true;
                    }
                });

        tapDetector = new GestureDetector(context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) { return true; }
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        resetZoom();
                        return true;
                    }
                });
    }

    public void showFloor(int imageResource) {
        setImageResource(imageResource);
        post(this::resetZoom);
    }

    @Override
    protected void onSizeChanged(int width, int height,
                                 int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        post(this::resetZoom);
    }

    public void resetZoom() {
        Drawable image = getDrawable();
        if (image == null || getWidth() <= 0 || getHeight() <= 0) return;
        int imageWidth = image.getIntrinsicWidth();
        int imageHeight = image.getIntrinsicHeight();
        if (imageWidth <= 0 || imageHeight <= 0) return;

        fittedScale = Math.min((float) getWidth() / imageWidth,
                (float) getHeight() / imageHeight);
        currentScale = fittedScale;
        mapMatrix.reset();
        mapMatrix.postScale(fittedScale, fittedScale);
        mapMatrix.postTranslate((getWidth() - imageWidth * fittedScale) / 2f,
                (getHeight() - imageHeight * fittedScale) / 2f);
        setImageMatrix(mapMatrix);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        tapDetector.onTouchEvent(event);
        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                dragging = true;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1 && dragging &&
                        !scaleDetector.isInProgress()) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    mapMatrix.postTranslate(dx, dy);
                    keepInBounds();
                    setImageMatrix(mapMatrix);
                }
                lastX = event.getX();
                lastY = event.getY();
                break;
            case MotionEvent.ACTION_POINTER_UP:
                dragging = false;
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return true;
    }

    private void keepInBounds() {
        Drawable image = getDrawable();
        if (image == null) return;
        RectF rect = new RectF(0, 0,
                image.getIntrinsicWidth(), image.getIntrinsicHeight());
        mapMatrix.mapRect(rect);

        float dx = 0f;
        float dy = 0f;
        if (rect.width() <= getWidth()) {
            dx = (getWidth() - rect.width()) / 2f - rect.left;
        } else if (rect.left > 0) {
            dx = -rect.left;
        } else if (rect.right < getWidth()) {
            dx = getWidth() - rect.right;
        }

        if (rect.height() <= getHeight()) {
            dy = (getHeight() - rect.height()) / 2f - rect.top;
        } else if (rect.top > 0) {
            dy = -rect.top;
        } else if (rect.bottom < getHeight()) {
            dy = getHeight() - rect.bottom;
        }
        mapMatrix.postTranslate(dx, dy);
    }
}
