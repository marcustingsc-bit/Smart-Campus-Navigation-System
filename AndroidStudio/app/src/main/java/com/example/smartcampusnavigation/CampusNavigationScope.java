package com.example.smartcampusnavigation;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The campus chosen on START NAVIGATION. The same portable BLE MACs are reused
 * at Stampin and Tropic City, but are never mapped to both at the same time.
 * This controls scanning/interpretation inside the app; it does NOT remotely
 * switch off the physical beacon transmitters or establish actual campus GPS.
 */
public final class CampusNavigationScope {
    public static final String STAMPIN = "Stampin";
    public static final String TROPIC_CITY = "Tropic City";
    private static final String PREFS = "campus_navigation_scope";
    private static final String KEY_ACTIVE = "active_campus";

    private CampusNavigationScope() { }

    public static void activate(Context context, String campus) {
        if (!STAMPIN.equals(campus) && !TROPIC_CITY.equals(campus)) {
            throw new IllegalArgumentException("Unknown campus: " + campus);
        }
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ACTIVE, campus).apply();
    }

    public static String current(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getString(KEY_ACTIVE, "");
    }

    /** Empty value supports older direct-to-navigation links before first selection. */
    public static boolean allows(Context context, String campus) {
        String selected = current(context);
        return selected.isEmpty() || selected.equals(campus);
    }
}
