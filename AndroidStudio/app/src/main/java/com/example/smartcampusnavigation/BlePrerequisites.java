package com.example.smartcampusnavigation;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;

/** Required conditions for a BLE scan that estimates indoor location. */
public final class BlePrerequisites {
    private BlePrerequisites() { }

    public static boolean permitted(Context c) {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            return ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static String[] permissionsToRequest(Context c) {
        List<String> result = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) result.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= 31) {
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED) result.add(Manifest.permission.BLUETOOTH_SCAN);
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) result.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        return result.toArray(new String[0]);
    }

    public static boolean bluetoothOn(Context c) {
        try {
            BluetoothManager manager = (BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            return adapter != null && adapter.isEnabled();
        } catch (SecurityException e) { return false; }
    }

    public static boolean locationOn(Context c) {
        try {
            LocationManager manager = (LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
            if (manager == null) return false;
            if (Build.VERSION.SDK_INT >= 28) return manager.isLocationEnabled();
            return manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (RuntimeException e) { return false; }
    }

    public static boolean ready(Context c) {
        return permitted(c) && bluetoothOn(c) && locationOn(c);
    }

    public static String status(Context c) {
        if (!permitted(c)) return AppLanguage.t(c, "Allow precise Location and Nearby devices permissions");
        if (!bluetoothOn(c)) return AppLanguage.t(c, "Turn on Bluetooth");
        if (!locationOn(c)) return AppLanguage.t(c, "Turn on device Location services");
        return AppLanguage.t(c, "Bluetooth and Location are ready");
    }
}
