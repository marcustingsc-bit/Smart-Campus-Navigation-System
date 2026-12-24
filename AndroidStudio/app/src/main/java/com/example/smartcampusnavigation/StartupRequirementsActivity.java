package com.example.smartcampusnavigation;

import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

/** Launcher prerequisite screen; never toggles radios or grants permissions silently. */
public final class StartupRequirementsActivity extends LanguageActivity {
    private TextView location, bluetooth, permissions;
    private boolean navigating = false;

    private final ActivityResultLauncher<String[]> requestPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), ignored -> showState());
    private final ActivityResultLauncher<Intent> externalScreen =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), ignored -> showState());

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(0xfff7f5ff);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(30),dp(22),dp(20));
        setContentView(root);
        root.addView(label("Smart Campus · Device Setup", 23));
        root.addView(label("Before using indoor navigation, please allow precise Location and Nearby Devices, and turn on both Bluetooth and device Location. Android requires your approval.", 15));
        permissions = label("", 15); root.addView(permissions);
        bluetooth = label("", 15); root.addView(bluetooth);
        location = label("", 15); root.addView(location);

        Button go = button("CHECK & CONTINUE");
        go.setOnClickListener(v -> checkAndContinue()); root.addView(go);
        Button appSettings = button("OPEN APP PERMISSION SETTINGS");
        appSettings.setOnClickListener(v -> externalScreen.launch(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        root.addView(appSettings);
        Button exit = button("EXIT APP");
        exit.setOnClickListener(v -> finish()); root.addView(exit);
        root.addView(label("Safety tracking is separately opt-in and can be stopped at any time. Leaving the setup screen does not enable tracking.", 13));
        showState();
    }

    @Override protected void onResume() { super.onResume(); showState(); }
    private void showState() {
        if (permissions == null) return;
        permissions.setText(AppLanguage.t(this, (BlePrerequisites.permitted(this) ? "✓" : "✗") + " Precise location / Nearby Devices permission"));
        bluetooth.setText(AppLanguage.t(this, (BlePrerequisites.bluetoothOn(this) ? "✓" : "✗") + " Bluetooth switched on"));
        location.setText(AppLanguage.t(this, (BlePrerequisites.locationOn(this) ? "✓" : "✗") + " Device Location switched on"));
    }

    private void checkAndContinue() {
        if (navigating) return;
        String[] needed = BlePrerequisites.permissionsToRequest(this);
        if (needed.length > 0) { requestPermissions.launch(needed); return; }
        if (!BlePrerequisites.bluetoothOn(this)) {
            try { externalScreen.launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); }
            catch (RuntimeException error) { Toast.makeText(this,AppLanguage.t(this, "Please enable Bluetooth in Settings."),Toast.LENGTH_LONG).show(); }
            return;
        }
        if (!BlePrerequisites.locationOn(this)) {
            externalScreen.launch(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return;
        }
        navigating = true;
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private TextView label(String value,int sp) {
        TextView label = new TextView(this); label.setText(AppLanguage.t(this, value));
        label.setTextSize(sp); label.setTextColor(0xff21193a);
        label.setPadding(dp(3),dp(13),dp(3),dp(13)); return label;
    }
    private Button button(String title) {
        Button b = new Button(this); b.setText(AppLanguage.t(this, title)); b.setAllCaps(false);
        b.setTextColor(Color.WHITE); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff6947c7));
        return b;
    }
    private int dp(int v) {return (int)(getResources().getDisplayMetrics().density*v+.5f);}
}
