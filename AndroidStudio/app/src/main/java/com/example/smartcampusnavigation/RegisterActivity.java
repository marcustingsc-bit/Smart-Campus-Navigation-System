package com.example.smartcampusnavigation;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends LanguageActivity {
    private EditText edtUsername, edtEmail, edtPassword, edtStudentId;
    private Button btnRegister, btnBackLogin, btnExploreCampus;
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String pendingUid;
    private boolean saving;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        edtUsername = findViewById(R.id.edtUsername);
        edtEmail = findViewById(R.id.edtEmail);
        edtPassword = findViewById(R.id.edtPassword);
        edtStudentId = findViewById(R.id.edtStudentId);
        edtUsername.setHint(AppLanguage.t(this, "Full name"));
        edtStudentId.setHint(AppLanguage.t(this, "Student ID (optional)"));
        btnRegister = findViewById(R.id.btnRegister);
        btnBackLogin = findViewById(R.id.btnBackLogin);
        btnExploreCampus = findViewById(R.id.btnExploreCampus);
        if (savedInstanceState != null) pendingUid = savedInstanceState.getString("pendingUid");
        if (pendingUid != null) { edtEmail.setEnabled(false); edtPassword.setEnabled(false); btnRegister.setText(AppLanguage.t(this, "Save profile / retry")); }
        btnRegister.setOnClickListener(v -> registerUser());
        btnBackLogin.setOnClickListener(v -> leaveRegistration());
        btnExploreCampus.setOnClickListener(v -> startActivity(new Intent(this, CampusMapBrowserActivity.class)));
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pendingUid", pendingUid);
    }

    private void busy(boolean value) {
        saving = value;
        btnRegister.setEnabled(!value);
        btnBackLogin.setEnabled(!value);
        btnExploreCampus.setEnabled(!value && pendingUid == null);
        edtUsername.setEnabled(!value);
        edtStudentId.setEnabled(!value);
        edtEmail.setEnabled(!value && pendingUid == null);
        edtPassword.setEnabled(!value && pendingUid == null);
        btnRegister.setText(AppLanguage.t(this, value ? "Please wait..." : pendingUid == null ? "Create account" : "Save profile / retry"));
    }

    private void registerUser() {
        if (saving) return;
        String username = edtUsername.getText().toString().trim();
        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();
        String studentId = edtStudentId.getText().toString().trim();
        if (username.isEmpty() || username.length() > 100) {
            edtUsername.setError(AppLanguage.t(this, "Enter your full name (1–100 characters)")); return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { edtEmail.setError(AppLanguage.t(this, "Enter a valid email")); return; }
        if (pendingUid == null && password.length() < 6) { edtPassword.setError(AppLanguage.t(this, "Use at least 6 characters")); return; }
        Map<String,Object> profile = new HashMap<>();
        profile.put("fullName", username); // Canonical registered Full Name.
        profile.put("username", username); // Keep legacy Admin screens compatible.
        profile.put("email", email);
        profile.put("role", "user"); // Student ID is self-reported, not an authorization role.
        profile.put("profileComplete", false); // Address, DOB and emergency contact follow in Edit Profile.
        if (!studentId.isEmpty()) profile.put("studentId", studentId);

        if (pendingUid != null) {
            FirebaseUser current = mAuth.getCurrentUser();
            if (current == null || !pendingUid.equals(current.getUid())) {
                Toast.makeText(this,AppLanguage.t(this, "Account session expired. Please sign in again."), Toast.LENGTH_LONG).show();
                mAuth.signOut(); finish(); return;
            }
            busy(true); saveProfile(pendingUid, profile); return;
        }
        busy(true);
        mAuth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(this, task -> {
            FirebaseUser created = mAuth.getCurrentUser();
            if (!task.isSuccessful() || created == null) {
                busy(false);
                Toast.makeText(this,AppLanguage.t(this, task.getException() == null ? "Registration failed" : task.getException().getLocalizedMessage()), Toast.LENGTH_LONG).show();
                return;
            }
            pendingUid = created.getUid();
            saveProfile(pendingUid, profile);
        });
    }

    private void saveProfile(String uid, Map<String,Object> profile) {
        db.collection("users").document(uid).set(profile, SetOptions.merge()).addOnCompleteListener(this, task -> {
            busy(false);
            if (task.isSuccessful()) {
                pendingUid = null;
                FirebaseUser account = mAuth.getCurrentUser();
                if (account != null) {
                    account.updateProfile(new UserProfileChangeRequest.Builder()
                            .setDisplayName(String.valueOf(profile.get("fullName"))).build());
                }
                Toast.makeText(this,AppLanguage.t(this, "Account created. Complete your details in Profile."), Toast.LENGTH_LONG).show();
                Intent intent = new Intent(this, HomeActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent); finish();
            } else {
                Toast.makeText(this,AppLanguage.t(this, "Account created, but profile could not be saved. Check Firestore rules or connection, then retry."), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void leaveRegistration() {
        if (saving) return;
        if (pendingUid != null) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(AppLanguage.t(this, "Profile not saved"))
                    .setMessage(AppLanguage.t(this, "Your email account exists. Retry saving your profile, or return to sign in. Student ID may not have been saved."))
                    .setPositiveButton(AppLanguage.t(this, "Return to sign in"), (dialog, which) -> { mAuth.signOut(); finish(); })
                    .setNegativeButton(AppLanguage.t(this, "Keep editing"), null).show();
        } else finish();
    }

    @Override public void onBackPressed() { leaveRegistration(); }
}
