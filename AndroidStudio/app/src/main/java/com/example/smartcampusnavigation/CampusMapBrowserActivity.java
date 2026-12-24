package com.example.smartcampusnavigation;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;

/** Public, read-only browsing. No sign-in or sensors; local maps plus published public map overrides. */
public class CampusMapBrowserActivity extends LanguageActivity {
    private ZoomableFloorView floorImage;
    private TextView floorTitle, floorDescription, campusAddress, mapMissing;
    private Button stampin, tropic;
    private View campusTourButton;
    private View floorControls;
    private final Button[] floorButtons = new Button[4];
    private int currentFloor = 1;
    private boolean isTropic;
    // This is the requested Google Maps location, NOT the internal classroom floor number.
    private static final String TROPIC_LOCATION =
            "i-CATS UC Tropics City, Level 7, Jalan Tabuan Dayak, 93350 Kuching, Sarawak";
    private int renderVersion;
    private final String[] descriptions = {
            "Main Entrance • LT 1 • LT 2 • Lift • Restaurant Lab",
            "Classrooms A201–A208 • Lift",
            "A301–A306 • Tan Sri Aziz Hall (TSA) • Offices • Toilet • Lift",
            "Android Lab • IT and Software Engineering Labs • Lift"
    };

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_campus_map_browser);
        floorImage = findViewById(R.id.browseMapImage);
        floorTitle = findViewById(R.id.browseFloorTitle);
        floorDescription = findViewById(R.id.browseFloorDescription);
        campusAddress = findViewById(R.id.browseCampusAddress);
        mapMissing = findViewById(R.id.browseMapMissing);
        floorControls = findViewById(R.id.browseFloorControls);
        stampin = findViewById(R.id.browseStampin);
        tropic = findViewById(R.id.browseTropic);
        floorButtons[0] = findViewById(R.id.browseL1);
        floorButtons[1] = findViewById(R.id.browseL2);
        floorButtons[2] = findViewById(R.id.browseL3);
        floorButtons[3] = findViewById(R.id.browseL4);
        for (int i=0; i<4; i++) {
            final int floor = i+1;
            floorButtons[i].setOnClickListener(v -> { currentFloor = floor; render(); });
        }
        findViewById(R.id.browseBack).setOnClickListener(v -> finish());
        findViewById(R.id.browseResetZoom).setOnClickListener(v -> floorImage.resetZoom());
        stampin.setOnClickListener(v -> { isTropic = false; currentFloor = 1; render(); });
        tropic.setOnClickListener(v -> { isTropic = true; render(); });
        findViewById(R.id.browseLocation).setOnClickListener(v -> openLocation());
        findViewById(R.id.browseAnnouncements).setOnClickListener(v -> PublicCampusActivity.open(this, "announcements"));
        // Directly open the shared classroom directory, instead of the old public Firestore-only page.
        // Guests may browse the built-in rooms; only signed-in users can save or navigate.
        findViewById(R.id.browseFacilities).setOnClickListener(v ->
                startActivity(new Intent(this, FacilitiesActivity.class)
                        .putExtra("campus", isTropic ? "Tropic City" : "Stampin")));
        campusTourButton = findViewById(R.id.browseTour);
        campusTourButton.setOnClickListener(v -> openUrl("https://explore.icats.edu.my/"));

        // In guest mode, remove the entire Announcements/Facilities row (no blank space).
        // Signed-in students and administrators still have access to these features.
        boolean isGuest = getIntent().getBooleanExtra("guest_mode", false)
                || FirebaseAuth.getInstance().getCurrentUser() == null;
        View guestHiddenRow = (View) findViewById(R.id.browseAnnouncements).getParent();
        guestHiddenRow.setVisibility(isGuest ? View.GONE : View.VISIBLE);
        if (savedInstanceState != null) {
            isTropic = savedInstanceState.getBoolean("isTropic");
            currentFloor = savedInstanceState.getInt("floor", 1);
        } else {
            isTropic = "Tropic City".equalsIgnoreCase(getIntent().getStringExtra("campus"));
            currentFloor = getIntent().getIntExtra("floor", 1);
        }
        currentFloor = Math.max(1, Math.min(4, currentFloor));
        render();
    }

    private void render() {
        // Hide Campus tour only on Tropic City. Keep it available on Stampin.
        // GONE also releases its layout space (unlike INVISIBLE).
        campusTourButton.setVisibility(isTropic ? View.GONE : View.VISIBLE);
        selected(stampin, !isTropic);
        selected(tropic, isTropic);
        floorControls.setVisibility(isTropic ? View.GONE : View.VISIBLE);
        String mapName;
        if (isTropic) {
            campusAddress.setText(AppLanguage.t(this, TROPIC_LOCATION));
            floorTitle.setText(AppLanguage.t(this, "TROPIC CITY · LEVEL 6"));
            floorDescription.setText(AppLanguage.t(this, "Lift 1 & 2 • Computer Labs • Classrooms"));
            mapName = "l6_tropic_map";
        } else {
            campusAddress.setText(AppLanguage.t(this, "Jalan Stampin Timur, 93350 Kuching, Sarawak"));
            floorTitle.setText("Stampin · " + NavigationI18n.floor(this, currentFloor));
            floorDescription.setText(AppLanguage.t(this, descriptions[currentFloor-1]));
            mapName = "level" + currentFloor + "_map";
        }
        // Use current project drawable names. Missing maps fail gracefully rather than crash.
        int res = getResources().getIdentifier(mapName, "drawable", getPackageName());
        if (res != 0) {
            mapMissing.setVisibility(View.GONE);
            floorImage.showFloor(res);
        } else {
            floorImage.setImageDrawable(null);
            mapMissing.setText(AppLanguage.t(this, "Floor plan not available: " + mapName));
            mapMissing.setVisibility(View.VISIBLE);
        }
        for (int i=0; i<4; i++) selected(floorButtons[i], i+1 == currentFloor);
        final int version = ++renderVersion;
        final String key = isTropic ? "tropic_l6" : "stampin_l" + currentFloor;
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("campusMaps").document(key)
                .get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(doc -> {
                    if (version != renderVersion || isFinishing() || isDestroyed() || !doc.exists()) return;
                    com.google.firebase.firestore.Blob blob = doc.getBlob("image");
                    if (blob == null) return;
                    byte[] bytes = blob.toBytes();
                    if (bytes.length > 700000) return;
                    android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                    if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 2400 || options.outHeight > 2400) return;
                    android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (image != null) {
                        floorImage.setImageBitmap(image); floorImage.post(floorImage::resetZoom);
                        mapMissing.setVisibility(View.GONE);
                        floorDescription.setText(AppLanguage.t(this, "Updated public floor plan • Browse only"));
                    }
                });
    }

    private void selected(Button b, boolean active) {
        b.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(active ? "#6C4CCF" : "#EEE9FF")));
        b.setTextColor(Color.parseColor(active ? "#FFFFFF" : "#49339B"));
        b.setSelected(active);
    }

    private void openLocation() {
        String query = isTropic ? TROPIC_LOCATION + ", Malaysia"
                : "Sarawak Tun Openg University of Technology (TAHOTECH) Jalan Stampin Timur Kuching Sarawak Malaysia";
        openUrl("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query));
    }

    private void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException e) { Toast.makeText(this,AppLanguage.t(this, "No browser or map app available"), Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean("isTropic", isTropic);
        outState.putInt("floor", currentFloor);
        super.onSaveInstanceState(outState);
    }
}
