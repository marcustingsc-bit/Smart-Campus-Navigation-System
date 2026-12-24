package com.example.smartcampusnavigation;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Campus -> starting floor / point -> destination floor / room.
 * Stampin has L1-L4, Tropic City is locked to L6.
 * Only verified or already implemented navigation activities are launched.
 */
public class NavigationActivity extends LanguageActivity {

    private static final String STAMPIN = "Stampin";
    private static final String TROPIC_CITY = "Tropic City";
    private static final String SELECT_SITE = "Select Location";
    private static final String SELECT_LEVEL = "Select Level";
    private static final String SELECT_START = "Select Starting Point";
    private static final String SELECT_DESTINATION = "Select Destination";

    private Spinner spinnerCampus;
    private Spinner spinnerLevel;
    private Spinner spinnerDestinationLevel;
    private Spinner spinnerStart;
    private Spinner spinnerDestination;
    private TextView txtFloorHint;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_navigation);

        spinnerCampus = findViewById(R.id.spinnerCampus);
        spinnerLevel = findViewById(R.id.spinnerLevel);
        spinnerDestinationLevel = findViewById(R.id.spinnerDestinationLevel);
        spinnerStart = findViewById(R.id.spinnerStart);
        spinnerDestination = findViewById(R.id.spinnerDestination);
        txtFloorHint = findViewById(R.id.txtFloorHint);
        Button btnStartNavigation = findViewById(R.id.btnStartNavigation);

        spinnerCampus.setAdapter(adapter(new String[]{
                SELECT_SITE, STAMPIN, TROPIC_CITY
        }));

        spinnerCampus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateFloors();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        spinnerLevel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                // Default destination to the selected starting floor, but allow
                // users to change destination floor independently afterwards.
                if (STAMPIN.equals(selected(spinnerCampus))
                        && position < spinnerDestinationLevel.getCount()) {
                    spinnerDestinationLevel.setSelection(position);
                }
                updateStartingPoints();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        spinnerDestinationLevel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateDestinations();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        // Destination must follow the user's START choice, not only the floor.
        // Lift -> rooms; a room -> this floor's Lift only (Stampin L3/L4).
        spinnerStart.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateDestinations();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        updateFloors();
        btnStartNavigation.setOnClickListener(v -> startNavigation());
    }

    private ArrayAdapter<String> adapter(String[] names) {
        // Localise the labels, NOT the String data used for route comparisons.
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                if (row instanceof TextView) {
                    ((TextView) row).setText(AppLanguage.t(NavigationActivity.this, getItem(position)));
                }
                return row;
            }
            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View row = super.getDropDownView(position, convertView, parent);
                if (row instanceof TextView) {
                    ((TextView) row).setText(AppLanguage.t(NavigationActivity.this, getItem(position)));
                }
                return row;
            }
        };
    }

    private String selected(Spinner spinner) {
        Object value = spinner.getSelectedItem();
        return value == null ? "" : value.toString();
    }

    private void updateFloors() {
        String campus = selected(spinnerCampus);
        if (TROPIC_CITY.equals(campus)) {
            String[] levels = new String[]{"Level 6"};
            spinnerLevel.setAdapter(adapter(levels));
            spinnerDestinationLevel.setAdapter(adapter(levels));
            spinnerLevel.setEnabled(false);
            spinnerDestinationLevel.setEnabled(false);
            spinnerLevel.setAlpha(0.75f);
            spinnerDestinationLevel.setAlpha(0.75f);
            txtFloorHint.setText(AppLanguage.t(this, "Tropic City: Tower B classrooms are on Level 6."));
        } else if (STAMPIN.equals(campus)) {
            String[] levels = new String[]{
                    SELECT_LEVEL, "Level 1", "Level 2", "Level 3", "Level 4"
            };
            spinnerLevel.setAdapter(adapter(levels));
            spinnerDestinationLevel.setAdapter(adapter(levels));
            spinnerLevel.setEnabled(true);
            spinnerDestinationLevel.setEnabled(true);
            spinnerLevel.setAlpha(1f);
            spinnerDestinationLevel.setAlpha(1f);
            txtFloorHint.setText(AppLanguage.t(this,
                    "Choose a starting floor and a destination floor. "
                    + "Cross-floor travel uses a lift and requires manual floor confirmation."));
        } else {
            spinnerLevel.setAdapter(adapter(new String[]{SELECT_LEVEL}));
            spinnerDestinationLevel.setAdapter(adapter(new String[]{SELECT_LEVEL}));
            spinnerLevel.setEnabled(false);
            spinnerDestinationLevel.setEnabled(false);
            spinnerLevel.setAlpha(0.75f);
            spinnerDestinationLevel.setAlpha(0.75f);
            txtFloorHint.setText(AppLanguage.t(this, "Select Stampin or Tropic City first."));
        }
        updateStartingPoints();
        updateDestinations();
    }

    private void updateStartingPoints() {
        String campus = selected(spinnerCampus);
        String level = selected(spinnerLevel);
        // Level 3 room -> Lift is the exact reverse of an approved Lift -> room path.
        // Do not allow arbitrary room -> room paths without a verified connection.
        String[] rooms;
        if (STAMPIN.equals(campus) && "Level 3".equals(level)) {
            List<String> entries = new ArrayList<>();
            entries.add(Level3LocalRoutes.LIFT);
            entries.addAll(Level3LocalRoutes.destinations());
            rooms = entries.toArray(new String[0]);
        } else {
            rooms = roomsFor(campus, level);
        }
        String[] starts = new String[rooms.length + 1];
        starts[0] = SELECT_START;
        System.arraycopy(rooms, 0, starts, 1, rooms.length);
        spinnerStart.setAdapter(adapter(starts));
        // Refresh immediately, and again when Spinner delivers its selection event.
        updateDestinations();
    }

    private void updateDestinations() {
        String campus = selected(spinnerCampus);
        String startLevel = selected(spinnerLevel);
        String destinationLevel = selected(spinnerDestinationLevel);
        String start = selected(spinnerStart);
        List<String> destinations = new ArrayList<>();
        destinations.add(SELECT_DESTINATION);

        boolean sameFloorL3L4 = STAMPIN.equals(campus)
                && startLevel.equals(destinationLevel)
                && ("Level 2".equals(startLevel) || "Level 3".equals(startLevel) || "Level 4".equals(startLevel));

        if (sameFloorL3L4) {
            String lift = "Level 2".equals(startLevel) ? Level2LocalRoutes.LIFT
                    : "Level 3".equals(startLevel) ? Level3LocalRoutes.LIFT : "Lift (Level 4)";
            boolean fromLift = lift.equals(start);
            boolean fromRoom = "Level 2".equals(startLevel) ? Level2LocalRoutes.supports(start)
                    : "Level 3".equals(startLevel) ? Level3LocalRoutes.supports(start)
                    : Level4LocalRoutes.supports(start);

            if (fromLift) {
                // Starting at the Lift: never offer the Lift as a destination.
                for (String room : roomsFor(campus, destinationLevel)) {
                    if (!lift.equals(room)) destinations.add(room);
                }
            } else if (fromRoom) {
                // Starting in any supported room/facility: only its floor's Lift.
                destinations.add(lift);
            }
            // No starting point selected yet: leave only the placeholder.
            // Replacing the adapter also clears stale, now-invalid selections.
        } else if (STAMPIN.equals(campus) && !startLevel.equals(destinationLevel)) {
            // On a different floor, the lift is a transfer point and NOT
            // a classroom destination. Do not offer unknown/unmapped L3/L4 rooms.
            if ("Level 2".equals(destinationLevel)) {
                destinations.addAll(Level2LocalRoutes.destinations());
            } else if ("Level 3".equals(destinationLevel)) {
                destinations.addAll(Level3LocalRoutes.destinations());
            } else if ("Level 4".equals(destinationLevel)) {
                destinations.addAll(Level4LocalRoutes.destinations());
            } else {
                for (String room : roomsFor(campus, destinationLevel)) {
                    if (!room.startsWith("Lift") && !room.startsWith("Staircase")) {
                        destinations.add(room);
                    }
                }
            }
        } else {
            // Same-floor Level 1/2 and Tropic City behavior is unchanged.
            destinations.addAll(Arrays.asList(roomsFor(campus, destinationLevel)));
            if (STAMPIN.equals(campus) && "Level 3".equals(destinationLevel)) {
                destinations.add(Level3LocalRoutes.LIFT);
            }
        }
        spinnerDestination.setAdapter(adapter(destinations.toArray(new String[0])));
    }

    private String[] roomsFor(String campus, String level) {
        if (TROPIC_CITY.equals(campus)) {
            if (!"Level 6".equals(level)) return new String[0];
            // Exact room types/numbers visible on the supplied Tower B Level 6 plan.
            return new String[]{
                    "Foyer", "Lift 1", "Lift 2", "Stair 1", "Stair 2", "Stair 3",
                    "Computer Lab 1", "Computer Lab 2", "Computer Lab 3",
                    "Computer Lab 4", "Computer Lab 5", "Computer Lab 6",
                    "Classroom 12", "Classroom 13", "Classroom 14",
                    "Classroom 15", "Classroom 16", "Classroom 18",
                    "Male Musolla", "Female Musolla", "Male Toilet", "Female Toilet",
                    "Server Room"
            };
        }
        if (!STAMPIN.equals(campus)) return new String[0];
        switch (level) {
            case "Level 1":
                return new String[]{
                        "Main Entrance", "LT 1", "LT 2", "Restaurant Lab",
                        "Lift (Level 1)", "Staircase (Level 1)", "Toilet",
                        "Assembly Point A", "Assembly Point B"
                };
            case "Level 2":
                return new String[]{
                        "A201", "A202", "A203", "A204", "A205", "A206", "A207", "A208",
                        "Academic Office", "Open Computer Lab", "Lounge", "Lift",
                        "ASSA i-Universiti Office", "LYN Room", "Lecturer Room",
                        "Student Management Room", "Toilet"
                };
            case "Level 3":
                // Only the nine rooms/facilities marked with red circles
                // on the user's Level 3 floorplan. Lift is a START, not a destination.
                return Level3LocalRoutes.destinations().toArray(new String[0]);
            case "Level 4":
                return new String[]{
                        "Android Lab", "I.T Lecture Room", "Software Engineering Lab 2",
                        "Information Technology Lab 2", "Software Engineering Lab 1",
                        "Information Technology Lab 1", "I.T Lecture Room (A3A01)",
                        "I.T Office", "Office", "Lift (Level 4)",
                        "CEO's Office", "Toilet"
                };
            default: return new String[0];
        }
    }

    private void startNavigation() {
        String campus = selected(spinnerCampus);
        String startLevel = selected(spinnerLevel);
        String destinationLevel = selected(spinnerDestinationLevel);
        String start = selected(spinnerStart);
        String destination = selected(spinnerDestination);

        if (SELECT_SITE.equals(campus)) { message("Please select Stampin or Tropic City."); return; }
        if (startLevel.isEmpty() || SELECT_LEVEL.equals(startLevel)) {
            message("Please select a starting level."); return;
        }
        if (start.isEmpty() || SELECT_START.equals(start)) {
            message("Please select a starting point."); return;
        }
        if (destinationLevel.isEmpty() || SELECT_LEVEL.equals(destinationLevel)) {
            message("Please select a destination level."); return;
        }
        if (destination.isEmpty() || SELECT_DESTINATION.equals(destination)) {
            message("Please select a destination."); return;
        }
        if (startLevel.equals(destinationLevel) && start.equals(destination)) {
            message("Starting point and destination are the same."); return;
        }

        // Keep the active campus consistent with the picker, so the existing
        // BLE scope guard doesn't reject a valid Stampin transfer after a
        // previous Tropic City session.
        CampusNavigationScope.activate(this, campus);

        if (!startLevel.equals(destinationLevel)) {
            if (!STAMPIN.equals(campus)) {
                message("Cross-floor navigation is only configured for Stampin.");
                return;
            }
            // Reuse the approved Level 1 -> Level 3/4 lift/stair flow, including
            // the destination floor's BLE + QR activity after manual confirmation.
            if ("Level 1".equals(startLevel)
                    && ("Level 3".equals(destinationLevel) || "Level 4".equals(destinationLevel))
                    && supportsLevel1LocalRoute(start)
                    && (("Level 3".equals(destinationLevel) && Level3LocalRoutes.supports(destination))
                    || ("Level 4".equals(destinationLevel) && Level4LocalRoutes.supports(destination)))) {
                int floor = "Level 3".equals(destinationLevel) ? 3 : 4;
                String room = floor == 4 ? Level4LocalRoutes.canonicalName(destination) : destination;
                Intent go = new Intent(this, Level1NavigationActivity.class);
                go.putExtra("start", start);
                go.putExtra("finalDestination", room);
                go.putExtra("classroomTargetFloor", floor);
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, room, go);
                return;
            }
            // Other combinations use the existing two-stage transfer screen.
            // It displays only verified local/Firestore route points, otherwise
            // identifies the first leg as unmapped and requires manual confirmation.
            Intent go = new Intent(this, CrossFloorNavigationActivity.class);
            go.putExtra("startLevel", startLevel);
            go.putExtra("start", start);
            go.putExtra("destinationLevel", destinationLevel);
            go.putExtra("destination", destination);
            if (go.resolveActivity(getPackageManager()) == null) {
                message("Cross-floor screen is not registered in AndroidManifest.xml.");
                return;
            }
            startActivity(go);
            RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
            return;
        }

        // Same-floor routes: retain previous working behavior.
        if (STAMPIN.equals(campus) && "Level 1".equals(startLevel)) {
            if ("Lift (Level 1)".equals(destination) && supportsLevel1LocalRoute(start)) {
                Intent go = new Intent(this, Level1NavigationActivity.class);
                go.putExtra("start", start);
                go.putExtra("finalDestination", "Lift");
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
                return;
            }
            if ("Staircase (Level 1)".equals(destination) && supportsLevel1LocalRoute(start)) {
                Intent go = new Intent(this, Level1NavigationActivity.class);
                go.putExtra("start", start);
                go.putExtra("finalDestination", "Staircase");
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
                return;
            }
        }

        // Level 2: calibrated 2D floor routes, Lift ↔ room only.
        // Routes must be traced against the actual level2_map before use.
        if (STAMPIN.equals(campus) && "Level 2".equals(startLevel)) {
            if (!(Level2LocalRoutes.LIFT.equals(start) && Level2LocalRoutes.supports(destination))
                    && !(Level2LocalRoutes.supports(start) && Level2LocalRoutes.LIFT.equals(destination))) {
                message("Level 2 supports Lift and one selected room only.");
                return;
            }
            Intent go = new Intent(this, CampusRouteActivity.class);
            go.putExtra("campus", campus);
            go.putExtra("level", startLevel);
            go.putExtra("destinationLevel", destinationLevel);
            go.putExtra("start", start);
            go.putExtra("destination", destination);
            startActivity(go);
            RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
            return;
        }

        // Level 3: use the SAME approved geometry in both directions.
        // The reverse is rendered from room to Lift, with no fabricated BLE fix.
        if (STAMPIN.equals(campus) && "Level 3".equals(startLevel)) {
            boolean forward = Level3LocalRoutes.LIFT.equals(start)
                    && Level3LocalRoutes.supports(destination);
            boolean reverse = Level3LocalRoutes.supports(start)
                    && Level3LocalRoutes.LIFT.equals(destination);
            if ("Level 3".equals(destinationLevel) && (forward || reverse)) {
                Intent go = new Intent(this, Level3NavigationActivity.class);
                go.putExtra("start", start);
                go.putExtra("destination", destination);
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start,
                        destinationLevel, destination, go);
                return;
            }
            message("Level 3 supports Lift ↔ selected room. Room-to-room routes are not verified.");
            return;
        }

        if (STAMPIN.equals(campus) && "Level 4".equals(startLevel)) {
            String src = "Lift (Level 4)".equals(start) ? "Lift" : start;
            String dst = "Lift (Level 4)".equals(destination) ? "Lift" : destination;
            // Toilet uses the built-in local red-door route on all installations.
            // No first-use setup and no Firebase upload are required.
            if ((Level4LocalRoutes.TOILET.equals(src)
                    || Level4LocalRoutes.TOILET.equals(dst))
                    && !"Lift".equals(src) && !"Lift".equals(dst)) {
                message("Level 4 Toilet currently supports Lift ↔ Toilet only.");
                return;
            }
            // All approved Stampin Level 4 Lift -> room / office paths now
            // use one local-only renderer and destination-specific QR code.
            // Existing Lift -> Android Lab BLE/Firebase behavior is retained.
            if ("Lift".equals(src) && Level4LocalRoutes.supports(dst)) {
                Intent go = new Intent(this, Level4NavigationActivity.class);
                go.putExtra("viaStairs", false);
                go.putExtra("start", "Lift");
                go.putExtra("destination", dst);
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
                return;
            }
            if ("Lift".equals(dst) && supportsLevel4LiftRoute(src)) {
                Intent go = new Intent(this, IndoorNavigationActivity.class);
                go.putExtra("start", src);
                go.putExtra("destination", dst);
                startActivity(go);
                RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
                return;
            }
        }

        // Same-floor destinations use the corresponding floorplan;
        // CampusRouteActivity reads Firestore route points if available.
        Intent go = new Intent(this, CampusRouteActivity.class);
        go.putExtra("campus", campus);
        go.putExtra("level", startLevel);
        go.putExtra("destinationLevel", destinationLevel);
        go.putExtra("start", start);
        go.putExtra("destination", destination);
        startActivity(go);
        RecentRouteStore.save(this, campus, startLevel, start, destinationLevel, destination, go);
    }

    private boolean supportsLevel4LiftRoute(String room) {
        // Use the same canonical destination directory for both directions,
        // including CEO's Office and the A3A01 -> A301 legacy alias.
        return Level4LocalRoutes.supports(room);
    }

    private boolean supportsLevel1LocalRoute(String start) {
        return "Main Entrance".equals(start) || "LT 1".equals(start)
                || "LT 2".equals(start) || "Restaurant Lab".equals(start)
                || "Lift (Level 1)".equals(start);
    }

    private void message(String value) {
        Toast.makeText(this,AppLanguage.t(this, value), Toast.LENGTH_LONG).show();
    }
}
