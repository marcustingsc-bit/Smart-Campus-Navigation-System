package com.example.smartcampusnavigation;

import java.util.Locale;
import java.util.regex.Pattern;

/** Room code is a demo identity token; it proves a matching code was scanned,
 * not that the phone is physically inside a room. */
public final class CampusQrPayload {
    private static final Pattern PART = Pattern.compile("[A-Z0-9_]{1,48}");
    private CampusQrPayload() { }

    public static final class Room {
        public final String campus;
        public final String level;
        public final String roomId;
        private Room(String campus, String level, String roomId) {
            this.campus = campus;
            this.level = level;
            this.roomId = roomId;
        }
    }

    public static String roomKey(String readable) {
        if (readable == null) return "";
        String key = readable.trim().toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return key.length() <= 48 && PART.matcher(key).matches() ? key : "";
    }

    public static String create(String campus, String level, String roomId) {
        String c = roomKey(campus);
        String l = roomKey(level);
        String r = roomKey(roomId);
        if (c.isEmpty() || l.isEmpty() || r.isEmpty()) {
            throw new IllegalArgumentException("Invalid campus, level or room ID");
        }
        return "SCNS|1|" + c + "|" + l + "|" + r;
    }

    public static Room parse(String raw) {
        if (raw == null || raw.length() > 160) return null;
        String[] bits = raw.trim().toUpperCase(Locale.ROOT).split("\\|", -1);
        if (bits.length != 5 || !"SCNS".equals(bits[0]) || !"1".equals(bits[1])) {
            return null;
        }
        for (int i = 2; i < 5; i++) {
            if (!PART.matcher(bits[i]).matches()) return null;
        }
        return new Room(bits[2], bits[3], bits[4]);
    }

    public static boolean isMatch(String raw, String campus, String level, String roomId) {
        Room r = parse(raw);
        return r != null && r.campus.equals(roomKey(campus))
                && r.level.equals(roomKey(level))
                && r.roomId.equals(roomKey(roomId));
    }
}
