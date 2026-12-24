package com.example.smartcampusnavigation;

import android.app.Activity;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

/** Google Code Scanner uses its own scan UI. Requires Google Play services. */
public final class ClassroomQrVerifier {
    private ClassroomQrVerifier() { }

    public interface Callback {
        void onVerified();
        void onWrongRoom(String scannedRoomId);
        void onInvalidCode();
        void onCancelled();
        void onError(String message);
    }

    public static void scan(Activity activity, String campus, String level,
                            String expectedRoomId, Callback callback) {
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build();
        GmsBarcodeScanner scanner = GmsBarcodeScanning.getClient(activity, options);
        scanner.startScan()
                .addOnSuccessListener(barcode -> {
                    CampusQrPayload.Room room = CampusQrPayload.parse(barcode.getRawValue());
                    if (room == null) {
                        callback.onInvalidCode();
                    } else if (CampusQrPayload.isMatch(barcode.getRawValue(),
                            campus, level, expectedRoomId)) {
                        callback.onVerified();
                    } else {
                        callback.onWrongRoom(room.roomId);
                    }
                })
                .addOnCanceledListener(callback::onCancelled)
                .addOnFailureListener(error -> callback.onError(
                        error.getMessage() == null ? "Scanner unavailable" : error.getMessage()));
    }
}
