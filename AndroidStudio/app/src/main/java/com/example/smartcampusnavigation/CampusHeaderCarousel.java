package com.example.smartcampusnavigation;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Photos used as the background of the existing Home header.
 * The text, profile button, announcement button and navigation card remain clickable.
 * Call start() from Activity.onResume() and stop() from Activity.onPause().
 */
public final class CampusHeaderCarousel {

    private static final long CHANGE_EVERY_MS = 5_000L;
    private static final long FADE_DURATION_MS = 700L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final CampusPhotoDrawable background;
    private boolean started;
    @Nullable private ValueAnimator animator;

    private final Runnable changePhoto = new Runnable() {
        @Override public void run() {
            if (!started) return;
            animateNextPhoto();
            handler.postDelayed(this, CHANGE_EVERY_MS);
        }
    };

    public CampusHeaderCarousel(@NonNull View header,
                                @DrawableRes int firstPhoto,
                                @DrawableRes int secondPhoto) {
        Context context = header.getContext();
        Bitmap first = BitmapFactory.decodeResource(context.getResources(), firstPhoto);
        Bitmap second = BitmapFactory.decodeResource(context.getResources(), secondPhoto);
        if (first == null || second == null) {
            throw new IllegalArgumentException("Campus photo resources could not be loaded.");
        }
        background = new CampusPhotoDrawable(first, second);
        // Only replace the background of the header, NOT the views inside it.
        header.setBackground(background);
    }

    /** Display the first image for 5 seconds, then rotate every 5 seconds. */
    public void start() {
        if (started) return;
        started = true;
        handler.removeCallbacks(changePhoto);
        handler.postDelayed(changePhoto, CHANGE_EVERY_MS);
    }

    /** Stops the timer when HomeActivity goes into the background. */
    public void stop() {
        started = false;
        handler.removeCallbacks(changePhoto);
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        background.finishTransition();
    }

    private void animateNextPhoto() {
        if (animator != null) {
            animator.cancel();
            animator = null;
            background.finishTransition();
        }
        background.beginTransition();
        ValueAnimator next = ValueAnimator.ofFloat(0f, 1f);
        animator = next;
        next.setDuration(FADE_DURATION_MS);
        next.setInterpolator(new DecelerateInterpolator());
        next.addUpdateListener(a -> background.setTransitionProgress((Float) a.getAnimatedValue()));
        next.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (animator == next) {
                    background.finishTransition();
                    animator = null;
                }
            }
        });
        next.start();
    }

    private static final class CampusPhotoDrawable extends Drawable {
        private final Bitmap[] photos;
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int index = 0;
        private float fraction = 0f;
        private boolean transitioning = false;
        private int globalAlpha = 255;

        CampusPhotoDrawable(Bitmap first, Bitmap second) {
            photos = new Bitmap[]{first, second};
        }

        void beginTransition() {
            transitioning = true;
            fraction = 0f;
            invalidateSelf();
        }

        void setTransitionProgress(float progress) {
            fraction = Math.max(0f, Math.min(1f, progress));
            invalidateSelf();
        }

        void finishTransition() {
            if (transitioning) {
                // If an animation is interrupted, show whichever photo is most visible.
                if (fraction >= 0.5f) index = 1 - index;
            }
            transitioning = false;
            fraction = 0f;
            invalidateSelf();
        }

        @Override public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            drawCenterCrop(canvas, photos[index], b, transitioning ? 1f - fraction : 1f);
            if (transitioning) drawCenterCrop(canvas, photos[1 - index], b, fraction);

            // A semi-transparent purple-to-orange overlay keeps the existing
            // white TAHOTECH title readable while campus photos remain visible.
            tintPaint.setShader(new LinearGradient(
                    b.left, b.top, b.right, b.top,
                    new int[]{Color.argb(145, 49, 28, 117),
                            Color.argb(104, 146, 53, 123),
                            Color.argb(118, 213, 78, 63)},
                    null, Shader.TileMode.CLAMP));
            tintPaint.setAlpha(globalAlpha);
            canvas.drawRect(b, tintPaint);
            tintPaint.setShader(null);
        }

        private void drawCenterCrop(Canvas canvas, Bitmap bitmap, Rect dest, float opacity) {
            if (opacity <= 0f) return;
            int bw = bitmap.getWidth(), bh = bitmap.getHeight();
            float frameRatio = (float) dest.width() / dest.height();
            float photoRatio = (float) bw / bh;
            Rect source;
            if (photoRatio > frameRatio) {
                int cropW = Math.max(1, Math.min(bw, Math.round(bh * frameRatio)));
                int left = (bw - cropW) / 2;
                source = new Rect(left, 0, left + cropW, bh);
            } else {
                int cropH = Math.max(1, Math.min(bh, Math.round(bw / frameRatio)));
                int top = (bh - cropH) / 2;
                source = new Rect(0, top, bw, top + cropH);
            }
            bitmapPaint.setAlpha(Math.round(255f * opacity * globalAlpha / 255f));
            canvas.drawBitmap(bitmap, source, dest, bitmapPaint);
        }

        @Override public void setAlpha(int alpha) {
            globalAlpha = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {
            bitmapPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
