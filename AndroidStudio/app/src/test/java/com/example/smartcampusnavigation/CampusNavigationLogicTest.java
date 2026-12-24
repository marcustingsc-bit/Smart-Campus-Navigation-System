package com.example.smartcampusnavigation;

import org.junit.Test;
import static org.junit.Assert.*;

/** Local logic checks only: no phone, live Bluetooth radio or Firebase required. */
public class CampusNavigationLogicTest {
    private static final String CAMPUS = "Stampin";
    private static final String FLOOR = "L4";
    private static final String ROOM = "Android Lab";
    private static final String QR = "SCNS|1|STAMPIN|L4|ANDROID_LAB";

    @Test public void validRoomNormalisesAndMatches() {
        assertEquals(QR, CampusQrPayload.create(CAMPUS, FLOOR, ROOM));
        assertTrue(CampusQrPayload.isMatch(QR, CAMPUS, FLOOR, ROOM));
    }

    @Test public void rejectOtherRoom() {
        assertFalse(CampusQrPayload.isMatch(QR, CAMPUS, FLOOR, "Other Room"));
    }

    @Test public void rejectOtherFloor() {
        assertFalse(CampusQrPayload.isMatch(QR, CAMPUS, "L3", ROOM));
    }

    @Test public void rejectOtherCampus() {
        assertFalse(CampusQrPayload.isMatch(QR, "Tropic City", FLOOR, ROOM));
    }

    @Test public void rejectMalformedCodes() {
        assertNull(CampusQrPayload.parse(null));
        assertNull(CampusQrPayload.parse("https://example.com"));
        assertNull(CampusQrPayload.parse("SCNS|1|STAMPIN|L4"));
        assertNull(CampusQrPayload.parse("SCNS|1|STAMPIN|L4|"));
    }

    @Test public void requireRepeatedStrongObservations() {
        BeaconVisitGate gate = new BeaconVisitGate();
        assertFalse(gate.accept("A", -63, 1000));
        assertFalse(gate.accept("A", -63, 1600));
        assertTrue(gate.accept("A", -63, 2200));
    }

    @Test public void weakOrMissingReadingsCannotConfirm() {
        BeaconVisitGate gate = new BeaconVisitGate();
        assertFalse(gate.accept("", -60, 200));
        assertFalse(gate.accept("A", Double.NaN, 400));
        assertFalse(gate.accept("A", -90, 800));
        assertFalse(gate.accept("A", -89, 1000));
        assertFalse(gate.accept("A", -91, 1100));
    }

    @Test public void expiredWindowStartsANewSampleSet() {
        BeaconVisitGate gate = new BeaconVisitGate();
        assertFalse(gate.accept("A", -60, 1000));
        assertFalse(gate.accept("A", -60, 1100));
        assertFalse(gate.accept("A", -60, 7000));
    }

    @Test public void repeatVisitsHaveACooldown() {
        BeaconVisitGate gate = new BeaconVisitGate();
        for (int i = 0; i < 3; i++) gate.accept("A", -60, 1000 + 100 * i);
        assertFalse(gate.accept("A", -60, 13000));
        assertFalse(gate.accept("A", -60, 13100));
        assertFalse(gate.accept("A", -60, 13200));
    }
}
