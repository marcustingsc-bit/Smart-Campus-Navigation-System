package com.example.smartcampusnavigation;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Persist only the most recently OPENED campus route on this device, and
 * re-open its existing navigation Activity instead of guessing a map path.
 *
 * No Firebase changes are required: the target Activity draws the same route
 * it would draw from the normal destination-selection screen.
 */
public final class RecentRouteStore {
    private RecentRouteStore() { }

    private static final String PREFS = "smart_campus_recent_route_v1";
    private static final String KEY_TYPE = "targetType";
    private static final String KEY_CAMPUS = "campus";
    private static final String KEY_START_LEVEL = "startLevel";
    private static final String KEY_START = "start";
    private static final String KEY_DEST_LEVEL = "destinationLevel";
    private static final String KEY_DEST = "destination";
    private static final String KEY_FINAL_DEST = "finalDestination";
    private static final String KEY_TARGET_FLOOR = "classroomTargetFloor";
    private static final String KEY_NAV_START = "navStart";
    private static final String KEY_NAV_DEST = "navDestination";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_VIA_STAIRS = "viaStairs";
    private static final String KEY_STAIRS_EXIT = "stairExit";

    private static final String TYPE_LEVEL1 = "LEVEL1";
    private static final String TYPE_LEVEL4 = "LEVEL4";
    private static final String TYPE_LEVEL3 = "LEVEL3";
    private static final String TYPE_CROSS = "CROSS_FLOOR";
    private static final String TYPE_INDOOR = "INDOOR";
    private static final String TYPE_CAMPUS = "CAMPUS";

    private static final WeakHashMap<Activity, CardBinding> BINDINGS = new WeakHashMap<>();

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Call AFTER startActivity(intent) successfully returns. */
    public static void save(Context context,
                            String campus, String startLevel, String start,
                            String destinationLevel, String destination,
                            Intent navigationIntent) {
        if (navigationIntent == null) return;
        ComponentName component = navigationIntent.getComponent();
        if (component == null) return;
        String name = component.getClassName();
        String type;
        if (name.equals(Level1NavigationActivity.class.getName())) type = TYPE_LEVEL1;
        else if (name.equals(Level4NavigationActivity.class.getName())) type = TYPE_LEVEL4;
        else if (name.equals(Level3NavigationActivity.class.getName())) type = TYPE_LEVEL3;
        else if (name.equals(CrossFloorNavigationActivity.class.getName())) type = TYPE_CROSS;
        else if (name.equals(IndoorNavigationActivity.class.getName())) type = TYPE_INDOOR;
        else if (name.equals(CampusRouteActivity.class.getName())) type = TYPE_CAMPUS;
        else return; // Never store unknown Activities as replay targets.

        // Explicitly store only route-related extras (never arbitrary Intent data).
        prefs(context).edit()
                .clear()
                .putString(KEY_TYPE, type)
                .putString(KEY_CAMPUS, safe(campus))
                .putString(KEY_START_LEVEL, safe(startLevel))
                .putString(KEY_START, safe(start))
                .putString(KEY_DEST_LEVEL, safe(destinationLevel))
                .putString(KEY_DEST, safe(destination))
                .putString(KEY_FINAL_DEST, safe(navigationIntent.getStringExtra("finalDestination")))
                .putInt(KEY_TARGET_FLOOR, navigationIntent.getIntExtra("classroomTargetFloor", 0))
                .putString(KEY_NAV_START, safe(navigationIntent.getStringExtra("start")))
                .putString(KEY_NAV_DEST, safe(navigationIntent.getStringExtra("destination")))
                .putString(KEY_LEVEL, safe(navigationIntent.getStringExtra("level")))
                .putBoolean(KEY_VIA_STAIRS, navigationIntent.getBooleanExtra("viaStairs", false))
                .putString(KEY_STAIRS_EXIT, safe(navigationIntent.getStringExtra("stairExit")))
                .apply();
    }

    /**
     * Persist changed Lift/Stairs choice after entering Level 1 navigation.
     * A recent-route replay then restores the same connector and stair option.
     */
    public static void updateLevel1Choice(Context context,
                                          String currentStart, String currentFinalDestination,
                                          boolean viaStairs, String stairExit) {
        SharedPreferences p = prefs(context);
        if (!TYPE_LEVEL1.equals(p.getString(KEY_TYPE, ""))) return;
        if (!safe(currentStart).equals(p.getString(KEY_NAV_START, ""))) return;
        if (!safe(currentFinalDestination).equals(p.getString(KEY_FINAL_DEST, ""))) return;
        p.edit().putBoolean(KEY_VIA_STAIRS, viaStairs)
                .putString(KEY_STAIRS_EXIT, safe(stairExit)).apply();
    }

    public static boolean hasRecentRoute(Context context) {
        return !prefs(context).getString(KEY_TYPE, "").isEmpty();
    }

    public static String title(Context context) {
        if (!hasRecentRoute(context)) return "No recent route yet";
        SharedPreferences p = prefs(context);
        return p.getString(KEY_START, "") + " \u2192 " + p.getString(KEY_DEST, "");
    }

    public static String subtitle(Context context) {
        if (!hasRecentRoute(context)) return "Select a destination to get started";
        SharedPreferences p = prefs(context);
        String campus = p.getString(KEY_CAMPUS, "");
        String a = p.getString(KEY_START_LEVEL, "");
        String b = p.getString(KEY_DEST_LEVEL, "");
        String floor = a.equals(b) ? a : a + " \u2192 " + b;
        String type = p.getString(KEY_TYPE, "");
        String via = "";
        if (TYPE_LEVEL1.equals(type) && !"Lift".equalsIgnoreCase(p.getString(KEY_FINAL_DEST, ""))
                && !"Staircase".equalsIgnoreCase(p.getString(KEY_FINAL_DEST, ""))) {
            if (p.getBoolean(KEY_VIA_STAIRS, false)) {
                String stair = p.getString(KEY_STAIRS_EXIT, "UPPER");
                via = " \u2022 via " + ("MIDDLE".equals(stair) ? "Middle Stairs" : "Upper Stairs");
            } else {
                via = " \u2022 via Lift";
            }
        }
        return campus + " \u2022 " + floor + via;
    }

    /** Immediately opens the same routing Activity, with the original route extras. */
    public static void reopen(Activity activity) {
        SharedPreferences p = prefs(activity);
        String type = p.getString(KEY_TYPE, "");
        Intent intent;
        switch (type) {
            case TYPE_LEVEL1:
                intent = new Intent(activity, Level1NavigationActivity.class);
                intent.putExtra("finalDestination", p.getString(KEY_FINAL_DEST, ""));
                int targetFloor = p.getInt(KEY_TARGET_FLOOR, 0);
                // Backwards-compatible for recent routes saved before this update.
                if (targetFloor == 0) {
                    String oldLevel = p.getString(KEY_DEST_LEVEL, "");
                    if ("Level 3".equals(oldLevel)) targetFloor = 3;
                    else if ("Level 4".equals(oldLevel)) targetFloor = 4;
                }
                intent.putExtra("classroomTargetFloor", targetFloor);
                intent.putExtra("recentViaStairs", p.getBoolean(KEY_VIA_STAIRS, false));
                intent.putExtra("recentStairExit", p.getString(KEY_STAIRS_EXIT, "UPPER"));
                break;
            case TYPE_LEVEL3:
                intent = new Intent(activity, Level3NavigationActivity.class);
                intent.putExtra("destination", p.getString(KEY_NAV_DEST, ""));
                break;
            case TYPE_CROSS:
                intent = new Intent(activity, CrossFloorNavigationActivity.class);
                intent.putExtra("startLevel", p.getString(KEY_START_LEVEL, ""));
                intent.putExtra("destinationLevel", p.getString(KEY_DEST_LEVEL, ""));
                intent.putExtra("destination", p.getString(KEY_NAV_DEST, ""));
                break;
            case TYPE_LEVEL4:
                intent = new Intent(activity, Level4NavigationActivity.class);
                intent.putExtra("viaStairs", p.getBoolean(KEY_VIA_STAIRS, false));
                intent.putExtra("stairExit", p.getString(KEY_STAIRS_EXIT, ""));
                intent.putExtra("destination", p.getString(KEY_NAV_DEST, ""));
                break;
            case TYPE_INDOOR:
                intent = new Intent(activity, IndoorNavigationActivity.class);
                intent.putExtra("destination", p.getString(KEY_NAV_DEST, ""));
                break;
            case TYPE_CAMPUS:
                intent = new Intent(activity, CampusRouteActivity.class);
                intent.putExtra("campus", p.getString(KEY_CAMPUS, ""));
                intent.putExtra("level", p.getString(KEY_LEVEL, p.getString(KEY_START_LEVEL, "")));
                intent.putExtra("destinationLevel", p.getString(KEY_DEST_LEVEL, ""));
                intent.putExtra("destination", p.getString(KEY_NAV_DEST, ""));
                break;
            default:
                // No route selected yet: open existing destination picker.
                activity.startActivity(new Intent(activity, NavigationActivity.class));
                return;
        }
        intent.putExtra("start", p.getString(KEY_NAV_START, p.getString(KEY_START, "")));
        try {
            activity.startActivity(intent);
        } catch (RuntimeException error) {
            Toast.makeText(activity, "Unable to open this route. Choose it again.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Most reliable option: pass references to your Home screen's existing card
     * and its two TextViews (no layout redesign needed).
     */
    public static void bind(Activity home, View card,
                            TextView routeTitle, TextView routeSubtitle) {
        if (card == null || routeTitle == null || routeSubtitle == null) return;
        routeTitle.setText(title(home));
        routeSubtitle.setText(subtitle(home));
        View.OnClickListener open = v -> reopen(home);
        card.setOnClickListener(open);
        routeTitle.setOnClickListener(open);
        routeSubtitle.setOnClickListener(open);
        // Override old hard-coded arrow/image click handlers in the same card.
        updateClickableChildren(card, open, routeTitle, routeSubtitle);
    }

    private static void updateClickableChildren(View root, View.OnClickListener open,
                                                TextView title, TextView subtitle) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child != title && child != subtitle && child.hasOnClickListeners()) {
                child.setOnClickListener(open);
            }
            updateClickableChildren(child, open, title, subtitle);
        }
    }

    /**
     * Convenience binding for the supplied Home screenshot if HomeActivity's
     * source and view IDs are not available. Recognizes the existing literal
     * "Android Lab \u2192 Lift" and its subtitle. Add a ONE-LINE call in onResume().
     * If your Home card uses different labels, use bind() with explicit IDs.
     */
    public static void bindToHome(Activity home) {
        CardBinding existing = BINDINGS.get(home);
        if (existing != null) {
            View card = existing.card.get();
            TextView t = existing.title.get();
            TextView s = existing.subtitle.get();
            if (card != null && t != null && s != null) {
                bind(home, card, t, s);
                return;
            }
        }

        View root = home.findViewById(android.R.id.content);
        TextView t = byId(home, "txtRecentRouteTitle", "tvRecentRouteTitle", "recentRouteTitle",
                "txtRecentRoute", "tvRecentRoute");
        TextView s = byId(home, "txtRecentRouteSubtitle", "tvRecentRouteSubtitle",
                "recentRouteSubtitle", "txtRecentRouteInfo");
        if (t == null) t = findText(root, "Android Lab", "Lift");
        if (s == null) s = findText(root, "Level 4 Indoor Navigation");
        if (t == null || s == null) return;

        View card = chooseCard(root, t, s);
        if (card == null) return;
        BINDINGS.put(home, new CardBinding(card, t, s));
        bind(home, card, t, s);
    }

    private static TextView byId(Activity home, String... names) {
        for (String name : names) {
            int id = home.getResources().getIdentifier(name, "id", home.getPackageName());
            if (id != 0) {
                View v = home.findViewById(id);
                if (v instanceof TextView) return (TextView) v;
            }
        }
        return null;
    }

    private static TextView findText(View root, String... fragments) {
        if (root instanceof TextView) {
            TextView t = (TextView) root;
            String value = t.getText().toString().toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String f : fragments) if (!value.contains(f.toLowerCase(Locale.ROOT))) all = false;
            if (all) return t;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), fragments);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View chooseCard(View root, TextView title, TextView subtitle) {
        View p = title;
        while (p != null && p != root) {
            String name = p.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            if (name.contains("cardview")) return p;
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        // Fallback: smallest common parent contains title + subtitle;
        // the next parent normally contains the map icon and right arrow.
        p = title;
        while (p != null && p != root) {
            if (p instanceof ViewGroup && isDescendant((ViewGroup) p, subtitle)) {
                View candidate = p;
                if (candidate.getParent() instanceof View && candidate.getParent() != root) {
                    candidate = (View) candidate.getParent();
                }
                return candidate;
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return null;
    }

    private static boolean isDescendant(ViewGroup root, View child) {
        View p = child;
        while (p != null) {
            if (p == root) return true;
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private static final class CardBinding {
        final WeakReference<View> card;
        final WeakReference<TextView> title;
        final WeakReference<TextView> subtitle;
        CardBinding(View c, TextView t, TextView s) {
            card = new WeakReference<>(c);
            title = new WeakReference<>(t);
            subtitle = new WeakReference<>(s);
        }
    }
}
