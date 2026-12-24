package com.example.smartcampusnavigation;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class FacilityDetailActivity
        extends LanguageActivity {

    private TextView txtRoomName;
    private TextView txtFloor;
    private TextView txtDetailFloor;
    private TextView txtDescription;

    private Button btnAddFavourite;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    private String roomId;
    private String roomName;
    private String floor;
    private String description;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_facility_detail
        );

        // Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Connect XML
        txtRoomName =
                findViewById(R.id.txtRoomName);

        txtFloor =
                findViewById(R.id.txtFloor);

        txtDetailFloor =
                findViewById(R.id.txtDetailFloor);

        txtDescription =
                findViewById(R.id.txtDescription);

        btnAddFavourite =
                findViewById(R.id.btnAddFavourite);


        // Get room information from FacilitiesActivity
        roomId =
                getIntent().getStringExtra("roomId");

        roomName =
                getIntent().getStringExtra("name");

        floor =
                getIntent().getStringExtra("floor");

        description =
                getIntent().getStringExtra(
                        "description"
                );


        // Safety default values
        if (roomId == null) {
            roomId = "unknown_room";
        }

        if (roomName == null) {
            roomName = "Room";
        }

        if (floor == null) {
            floor = "Unknown Floor";
        }

        if (description == null) {
            description =
                    "No description available.";
        }


        // Display room information
        txtRoomName.setText(AppLanguage.t(this, roomName));

        txtFloor.setText(AppLanguage.t(this, floor));

        txtDetailFloor.setText(AppLanguage.t(this, floor));

        txtDescription.setText(AppLanguage.t(this, description));


        // Favourite button
        btnAddFavourite.setOnClickListener(v -> {

            addToFavourite();

        });

    }


    private void addToFavourite() {

        if (mAuth.getCurrentUser() == null) {

            Toast.makeText(
                    FacilityDetailActivity.this,AppLanguage.t(FacilityDetailActivity.this, "Please login first."),
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }


        String userId =
                mAuth.getCurrentUser().getUid();


        Map<String, Object> favourite =
                new HashMap<>();

        favourite.put(
                "roomId",
                roomId
        );

        favourite.put(
                "name",
                roomName
        );

        favourite.put(
                "floor",
                floor
        );

        favourite.put(
                "description",
                description
        );

        favourite.put(
                "type",
                "room"
        );


        db.collection("users")
                .document(userId)
                .collection("favourites")
                .document(roomId)
                .set(favourite)
                .addOnSuccessListener(unused -> {

                    Toast.makeText(
                            FacilityDetailActivity.this,AppLanguage.t(FacilityDetailActivity.this, roomName
                                    + " added to favourites!"),
                            Toast.LENGTH_SHORT
                    ).show();

                    btnAddFavourite.setText(AppLanguage.t(this, 
                            "✓ ADDED TO FAVOURITES"
                    ));

                })
                .addOnFailureListener(e -> {

                    Toast.makeText(
                            FacilityDetailActivity.this,AppLanguage.t(FacilityDetailActivity.this, "Failed: "
                                    + e.getMessage()),
                            Toast.LENGTH_LONG
                    ).show();

                });

    }

}