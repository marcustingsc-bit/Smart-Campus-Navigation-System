package com.example.smartcampusnavigation;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class RouteMapView extends View {

    private Bitmap floorPlan;

    private Paint imagePaint;
    private Paint routePaint;
    private Paint routePointPaint;

    private Paint currentLocationPaint;
    private Paint currentLocationBorderPaint;

    private List<RoutePoint> routePoints =
            new ArrayList<>();

    // 0 = entire route, 1 = all route segments completed/hidden.
    // Other pages preserve their old behavior because this defaults to 0.
    private double visibleRouteStartFraction = 0.0;

    private double currentX = -1;
    private double currentY = -1;

    // Enabled only on the live navigation screen; legacy maps keep a blue dot.
    private boolean showHeadingArrow = false;
    private float userHeadingDegrees = 0f;

    public RouteMapView(Context context) {
        super(context);
        init();
    }

    public RouteMapView(
            Context context,
            AttributeSet attrs) {

        super(context, attrs);
        init();
    }

    public RouteMapView(
            Context context,
            AttributeSet attrs,
            int defStyleAttr) {

        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {

        imagePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);


        // RED ROUTE
        routePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        routePaint.setColor(Color.RED);
        routePaint.setStrokeWidth(12f);
        routePaint.setStyle(Paint.Style.STROKE);
        routePaint.setStrokeCap(Paint.Cap.ROUND);
        routePaint.setStrokeJoin(Paint.Join.ROUND);


        // RED POINTS
        routePointPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        routePointPaint.setColor(Color.RED);
        routePointPaint.setStyle(Paint.Style.FILL);


        // BLUE CURRENT LOCATION
        currentLocationPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        currentLocationPaint.setColor(
                Color.rgb(33, 150, 243)
        );

        currentLocationPaint.setStyle(
                Paint.Style.FILL
        );


        // WHITE BORDER
        currentLocationBorderPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        currentLocationBorderPaint.setColor(
                Color.WHITE
        );

        currentLocationBorderPaint.setStyle(
                Paint.Style.FILL
        );
    }


    // ================================
    // FLOOR PLAN
    // ================================

    public void setFloorPlanResource(
            int resourceId) {

        floorPlan =
                BitmapFactory.decodeResource(
                        getResources(),
                        resourceId
                );

        invalidate();
    }


    // ================================
    // ROUTE
    // ================================

    public void setRoutePoints(
            List<RoutePoint> points) {

        routePoints.clear();

        if (points != null) {
            routePoints.addAll(points);
        }

        invalidate();
    }


    /** Show only the route remaining AFTER the latest confirmed BLE checkpoint.
     *  Does not remove or overwrite any Firestore waypoint data.
     */
    public void setVisibleRouteStartFraction(double fraction) {
        if (Double.isNaN(fraction) || Double.isInfinite(fraction)) return;
        visibleRouteStartFraction = Math.max(0.0, Math.min(1.0, fraction));
        invalidate();
    }

    // ================================
    // CURRENT LOCATION
    // ================================

    public void setCurrentLocation(
            String name,
            double x,
            double y) {

        currentX = x;
        currentY = y;

        invalidate();
    }


    /** Rotate only the user marker; the campus floorplan does not rotate. */
    public void setUserHeading(float degrees) {
        userHeadingDegrees = (degrees % 360f + 360f) % 360f;
        invalidate();
    }

    public void setShowHeadingArrow(boolean enabled) {
        showHeadingArrow = enabled;
        invalidate();
    }

    // ================================
    // DRAW
    // ================================

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);

        if (floorPlan == null) {
            return;
        }


        // IMPORTANT:
        // Restore old coordinate system
        RectF imageRect =
                new RectF(
                        0,
                        0,
                        getWidth(),
                        getHeight()
                );


        canvas.drawBitmap(
                floorPlan,
                null,
                imageRect,
                imagePaint
        );


        // ================================
        // DRAW ROUTE
        // ================================

        if (routePoints.size() >= 2 && visibleRouteStartFraction < 1.0) {
            // Calculate exact segment lengths in the displayed map's pixel space.
            // This permits hiding a partial first segment without snapping to
            // an unrelated waypoint or changing the original route geometry.
            double length = 0.0;
            for (int i = 1; i < routePoints.size(); i++) {
                RoutePoint a = routePoints.get(i - 1), b = routePoints.get(i);
                length += Math.hypot((b.x - a.x) * getWidth(),
                        (b.y - a.y) * getHeight());
            }
            double removeDistance = length * visibleRouteStartFraction;
            if (visibleRouteStartFraction == 0.0) {
                RoutePoint origin = routePoints.get(0);
                canvas.drawCircle((float) (origin.x * getWidth()),
                        (float) (origin.y * getHeight()), 9f, routePointPaint);
            }
            double covered = 0.0;
            boolean pathStarted = false;
            Path remainingPath = new Path();
            for (int i = 1; i < routePoints.size(); i++) {
                RoutePoint a = routePoints.get(i - 1), b = routePoints.get(i);
                double segment = Math.hypot((b.x - a.x) * getWidth(),
                        (b.y - a.y) * getHeight());
                if (covered + segment <= removeDistance + 0.00001) {
                    covered += segment;
                    continue;
                }
                if (!pathStarted) {
                    double t = segment < 0.0000001 ? 1.0 :
                            Math.max(0, Math.min(1, (removeDistance - covered) / segment));
                    remainingPath.moveTo((float) ((a.x + (b.x - a.x) * t) * getWidth()),
                            (float) ((a.y + (b.y - a.y) * t) * getHeight()));
                    pathStarted = true;
                }
                remainingPath.lineTo((float) (b.x * getWidth()),
                        (float) (b.y * getHeight()));
                // Show red points only for the uncompleted route, too.
                canvas.drawCircle((float) (b.x * getWidth()),
                        (float) (b.y * getHeight()), 9f, routePointPaint);
                covered += segment;
            }
            if (pathStarted) canvas.drawPath(remainingPath, routePaint);
        }


        // ================================
        // CURRENT LOCATION BLUE DOT
        // ================================

        if (currentX >= 0
                && currentY >= 0) {

            float x =
                    (float) (
                            currentX
                                    * getWidth()
                    );

            float y =
                    (float) (
                            currentY
                                    * getHeight()
                    );


            // White halo remains visible on dark parts of the floorplan.
            canvas.drawCircle(x, y, 22f, currentLocationBorderPaint);

            if (showHeadingArrow) {
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(userHeadingDegrees);
                Path arrow = new Path();
                arrow.moveTo(0f, -18f);
                arrow.lineTo(-13f, 13f);
                arrow.lineTo(0f, 7f);
                arrow.lineTo(13f, 13f);
                arrow.close();
                canvas.drawPath(arrow, currentLocationPaint);
                canvas.restore();
            } else {
                // Other existing pages retain the original blue-dot behavior.
                canvas.drawCircle(x, y, 12f, currentLocationPaint);
            }
        }
    }


    // ================================
    // ROUTE POINT CLASS
    // ================================

    public static class RoutePoint {

        public String name;

        public int order;

        public double x;
        public double y;


        public RoutePoint(
                String name,
                int order,
                double x,
                double y) {

            this.name = name;
            this.order = order;

            this.x = x;
            this.y = y;
        }
    }
}