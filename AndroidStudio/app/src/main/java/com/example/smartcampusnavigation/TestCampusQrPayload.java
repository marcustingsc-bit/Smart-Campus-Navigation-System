package com.example.smartcampusnavigation;
public class TestCampusQrPayload {
    public static void main(String[] args) {
        String room = CampusQrPayload.create("Stampin", "L4", "Android Lab");
        if (!"SCNS|1|STAMPIN|L4|ANDROID_LAB".equals(room)) throw new Error("encoding");
        if (!CampusQrPayload.isMatch(room, "Stampin", "L4", "Android Lab")) throw new Error("match");
        if (CampusQrPayload.isMatch("SCNS|1|STAMPIN|L4|SOFTWARE_ENGINEERING_LAB_1",
                "Stampin", "L4", "Android Lab")) throw new Error("wrong room accepted");
        if (CampusQrPayload.isMatch("SCNS|1|TROPIC_CITY|L4|ANDROID_LAB",
                "Stampin", "L4", "Android Lab")) throw new Error("wrong campus accepted");
        if (CampusQrPayload.isMatch("SCNS|1|STAMPIN|L3|ANDROID_LAB",
                "Stampin", "L4", "Android Lab")) throw new Error("wrong level accepted");
        if (CampusQrPayload.isMatch("https://example.com", "Stampin", "L4", "Android Lab")) throw new Error("foreign QR accepted");
        System.out.println("All classroom QR payload tests passed");
    }
}
