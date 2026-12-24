package com.example.smartcampusnavigation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

public class BeaconTrackView extends View {

    private Paint linePaint;

    private Paint userPaint;

    private Paint androidBeaconPaint;

    private Paint liftBeaconPaint;

    private Paint textPaint;


    private String leftLabel = "ANDROID LAB";
    private String rightLabel = "LIFT";

    public void setEndpointLabels(String left, String right) {
        leftLabel = left;
        rightLabel = right;
        invalidate();
    }

    // 0 = left checkpoint, 1 = right checkpoint
    private float progress =
            0.5f;


    public BeaconTrackView(Context context) {

        super(context);

        init();
    }


    public BeaconTrackView(
            Context context,
            AttributeSet attrs) {

        super(context, attrs);

        init();
    }


    public BeaconTrackView(
            Context context,
            AttributeSet attrs,
            int defStyleAttr) {

        super(
                context,
                attrs,
                defStyleAttr
        );

        init();
    }


    private void init() {

        // =====================================
        // ROUTE LINE
        // =====================================

        linePaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        linePaint.setColor(
                Color.LTGRAY
        );


        linePaint.setStrokeWidth(
                10f
        );


        // =====================================
        // USER BLUE DOT
        // =====================================

        userPaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        userPaint.setColor(
                Color.rgb(
                        33,
                        150,
                        243
                )
        );


        // =====================================
        // ANDROID LAB
        // =====================================

        androidBeaconPaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        androidBeaconPaint.setColor(
                Color.rgb(
                        244,
                        67,
                        54
                )
        );


        // =====================================
        // LIFT
        // =====================================

        liftBeaconPaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        liftBeaconPaint.setColor(
                Color.rgb(
                        255,
                        87,
                        34
                )
        );


        // =====================================
        // TEXT
        // =====================================

        textPaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        textPaint.setColor(
                Color.DKGRAY
        );


        textPaint.setTextSize(
                29f
        );
    }


    // =====================================================
    // SET POSITION
    // =====================================================

    public void setProgress(
            float value) {


        progress =
                Math.max(
                        0.05f,
                        Math.min(
                                0.95f,
                                value
                        )
                );


        invalidate();
    }


    // =====================================================
    // DRAW
    // =====================================================

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);


        float startX =
                80f;


        float endX =
                getWidth()
                        -
                        80f;


        float centerY =
                getHeight()
                        /
                        2f;


        // =====================================
        // ROUTE LINE
        // =====================================

        canvas.drawLine(
                startX,
                centerY,
                endX,
                centerY,
                linePaint
        );


        // =====================================
        // ANDROID LAB BEACON
        // =====================================

        canvas.drawCircle(
                startX,
                centerY,
                23f,
                androidBeaconPaint
        );


        // =====================================
        // LIFT BEACON
        // =====================================

        canvas.drawCircle(
                endX,
                centerY,
                23f,
                liftBeaconPaint
        );


        // =====================================
        // USER
        // =====================================

        float userX =
                startX
                        +
                        (
                                endX
                                        -
                                        startX
                        )
                                *
                                progress;


        // White border
        Paint whitePaint =
                new Paint(
                        Paint.ANTI_ALIAS_FLAG
                );


        whitePaint.setColor(
                Color.WHITE
        );


        canvas.drawCircle(
                userX,
                centerY,
                32f,
                whitePaint
        );


        // Blue dot
        canvas.drawCircle(
                userX,
                centerY,
                25f,
                userPaint
        );


        // =====================================
        // LABELS
        // =====================================

        canvas.drawText(leftLabel,
                Math.max(4f, startX - textPaint.measureText(leftLabel) / 2f),
                centerY + 70f, textPaint);
        canvas.drawText(rightLabel,
                Math.min(getWidth() - textPaint.measureText(rightLabel) - 4f,
                        endX - textPaint.measureText(rightLabel) / 2f),
                centerY + 70f, textPaint);


        canvas.drawText(
                "YOU",
                userX - 25f,
                centerY - 45f,
                textPaint
        );
    }
}