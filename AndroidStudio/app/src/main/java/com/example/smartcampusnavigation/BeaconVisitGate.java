package com.example.smartcampusnavigation;

import java.util.HashMap;
import java.util.Map;

/** Debounces raw BLE packets before a checkpoint can be saved as approximate location. */
public final class BeaconVisitGate {
    public static final double MIN_RSSI_DBM = -72.0;
    private static final int REQUIRED_PACKETS = 3;
    // Navigation keeps its original five-second window; safety History uses a
    // longer window to accommodate sparse Android scan callbacks.
    private static final long DEFAULT_WINDOW_MS = 5000L;
    private static final long BETWEEN_EVENTS_MS = 10000L;
    private static final long SAME_BEACON_REVISIT_MS = 90_000L;

    private final double minRssi;
    private final int requiredPackets;
    private final long windowMs;

    public BeaconVisitGate() { this(MIN_RSSI_DBM, REQUIRED_PACKETS, DEFAULT_WINDOW_MS); }
    public BeaconVisitGate(double minRssi, int requiredPackets) {
        this(minRssi, requiredPackets, DEFAULT_WINDOW_MS);
    }
    public BeaconVisitGate(double minRssi, int requiredPackets, long windowMs) {
        this.minRssi = minRssi;
        this.requiredPackets = Math.max(2, requiredPackets);
        this.windowMs = Math.max(3000L, windowMs);
    }

    public static final class Observation {
        public final boolean confirmed;
        public final int samples;
        public final int required;
        public final String detail;
        private Observation(boolean confirmed, int samples, int required, String detail) {
            this.confirmed = confirmed;
            this.samples = samples;
            this.required = required;
            this.detail = detail;
        }
    }

    private static final class Samples {
        long started;
        int count;
        double total;
    }
    private final Map<String, Samples> samples = new HashMap<>();
    private String lastAcceptedBeaconId = "";
    private long lastAcceptedElapsed = -BETWEEN_EVENTS_MS;

    public void reset() {
        samples.clear();
        lastAcceptedBeaconId = "";
        lastAcceptedElapsed = -BETWEEN_EVENTS_MS;
    }

    /** Backwards-compatible boolean API for existing navigation components. */
    public boolean accept(String beaconId, double rssi, long elapsedMillis) {
        return observe(beaconId, rssi, elapsedMillis).confirmed;
    }

    /** One scan packet = one observation. Return an accurate reason when not yet confirmed. */
    public Observation observe(String beaconId, double rssi, long elapsedMillis) {
        if (beaconId == null || beaconId.isEmpty())
            return new Observation(false, 0, requiredPackets, "Unknown checkpoint");
        if (!Double.isFinite(rssi) || rssi < minRssi) {
            // Only sufficiently strong packets count. A transient weak packet
            // must not erase the previous strong observations in the window.
            Samples previous = samples.get(beaconId);
            int currentCount = previous == null ? 0 : previous.count;
            return new Observation(false, currentCount, requiredPackets,
                    "Signal below " + Math.round(minRssi) + " dBm; waiting for strong packets");
        }

        Samples s = samples.get(beaconId);
        if (s == null || elapsedMillis < s.started || elapsedMillis - s.started > windowMs) {
            s = new Samples();
            s.started = elapsedMillis;
            samples.put(beaconId, s);
        }
        ++s.count;
        s.total += rssi;
        if (s.count < requiredPackets || s.total / s.count < minRssi) {
            return new Observation(false, s.count, requiredPackets,
                    s.count + "/" + requiredPackets + " strong packets within "
                            + (windowMs / 1000L) + " s");
        }

        long sinceLast = elapsedMillis - lastAcceptedElapsed;
        if (beaconId.equals(lastAcceptedBeaconId) && sinceLast < SAME_BEACON_REVISIT_MS) {
            return new Observation(false, s.count, requiredPackets,
                    "Already recorded recently; same-beacon cooldown "
                            + Math.max(1L, (SAME_BEACON_REVISIT_MS - sinceLast + 999L) / 1000L) + " s");
        }
        if (sinceLast < BETWEEN_EVENTS_MS) {
            return new Observation(false, s.count, requiredPackets,
                    "Waiting " + Math.max(1L, (BETWEEN_EVENTS_MS - sinceLast + 999L) / 1000L)
                            + " s between different checkpoint records");
        }

        lastAcceptedBeaconId = beaconId;
        lastAcceptedElapsed = elapsedMillis;
        samples.clear();
        return new Observation(true, requiredPackets, requiredPackets,
                requiredPackets + "/" + requiredPackets + " strong packets confirmed");
    }
}
