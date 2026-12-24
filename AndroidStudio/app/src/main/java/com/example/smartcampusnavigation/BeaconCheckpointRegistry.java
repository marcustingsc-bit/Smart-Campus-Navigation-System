package com.example.smartcampusnavigation;

import android.content.Context;
import java.util.Locale;

/** Reuses the MAC assignments from the existing, working four-beacon scanner. */
public final class BeaconCheckpointRegistry {
    private BeaconCheckpointRegistry() { }

    public static final class Checkpoint {
        public final String id, mac, place, campus;
        public final int floor;
        private Checkpoint(String id, String mac, String place, int floor) {
            this.id = id;
            this.mac = mac.toUpperCase(Locale.US);
            this.place = place;
            this.floor = floor;
            this.campus = "Stampin";
        }
    }

    /** B3 can be customized in DualBeaconScanner settings, so do not hardcode it here. */
    public static Checkpoint fromMac(Context context, String mac) {
        if (mac == null) return null;
        String normalized = mac.toUpperCase(Locale.US);
        if (normalized.equals(Level3LocalRoutes.L3B1_MAC))
            return new Checkpoint("L3B1", normalized, "Level 3 Lift", 3);
        if (normalized.equals(Level3LocalRoutes.L3B2_MAC))
            return new Checkpoint("L3B2", normalized, "Level 3 First Turn", 3);
        if (normalized.equals(Level3LocalRoutes.L3B3_MAC))
            return new Checkpoint("L3B3", normalized, "Level 3 Second Turn", 3);
        if (normalized.equals(Level3LocalRoutes.L3B4_MAC))
            return new Checkpoint("L3B4", normalized, "A304/A305 Science Lab wall", 3);
        if (normalized.equals(DualBeaconScanner.LIFT_MAC))
            return new Checkpoint("B1", normalized, "Level 4 Lift", 4);
        if (normalized.equals(DualBeaconScanner.FIRST_TURN_MAC))
            return new Checkpoint("B2", normalized, "Level 4 First Turn", 4);
        if (normalized.equals(DualBeaconScanner.getSecondTurnMac(context)))
            return new Checkpoint("B3", normalized, "Level 4 Second Turn", 4);
        if (normalized.equals(DualBeaconScanner.LAB_MAC))
            return new Checkpoint("B4", normalized, "Android Lab Entrance", 4);
        return null;
    }
}
