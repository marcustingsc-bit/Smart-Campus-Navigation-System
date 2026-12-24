package com.example.smartcampusnavigation;

/**
 * Tropic City, Tower B, Level 6: two PORTABLE BLE beacons, reused from Stampin.
 * For a valid Tropic test, physically MOVE both devices to the Tropic positions:
 *  - rectangular: Lift 1/2 common zone
 *  - teardrop: Computer Lab 4
 * The App cannot tell which campus a portable beacon is currently located at.
 */
public final class TropicBeaconConfig {
    private TropicBeaconConfig() { }

    // IMPORTANT: Disable previous auto-discovery that assumed any nearby
    // Feasycom was at Computer Lab 4. THIS beacon is at the LIFT AREA.
    public static final boolean AUTO_LAB4_TEST_MODE = false;

    // Verified from the user's physical beacon label.
    public static final String LIFT_AREA_MAC = "02:00:00:00:04:01";

    // Both choices use the same physical lobby-zone beacon. The app uses the
    // selected route to choose Lift 1 or Lift 2's APPROXIMATE map anchor.
    public static final String LIFT_1_MAC = LIFT_AREA_MAC;
    public static final String LIFT_2_MAC = LIFT_AREA_MAC;

    // Portable lab beacon, used at Tropic only when physically placed at Computer Lab 4.
    public static final String COMPUTER_LAB_4_MAC = "02:00:00:00:04:02";

    // RSSI varies with distance, walls, obstruction and phone orientation;
    // tune these on-site. No RSSI-only technique gives accurate XY direction.
    public static final double NEAR_RSSI_DBM = -69.0; // Field-calibrate; stronger = more negative toward 0
    public static final int CONFIRM_SAMPLES = 3;
    public static final long STALE_AFTER_MS = 8000L;
    public static final long MIN_STABLE_NEAR_MS = 1200L;
    public static final double MIN_WINNING_MARGIN_DB = 5.0;
}
