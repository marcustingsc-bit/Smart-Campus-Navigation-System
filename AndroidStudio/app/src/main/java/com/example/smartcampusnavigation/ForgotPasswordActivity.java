package com.example.smartcampusnavigation;

import android.graphics.Color;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

public class ForgotPasswordActivity extends LanguageActivity {

    // MainActivity uses this key to pass the email typed on the login screen.
    public static final String EXTRA_EMAIL = "extra_email";

    private EditText etResetEmail;
    private Button btnSendReset;
    private TextView tvBackLogin;
    private TextView tvResetStatus;
    private ProgressBar progressReset;

    private FirebaseAuth firebaseAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);

        firebaseAuth = FirebaseAuth.getInstance();

        initializeViews();
        setupListeners();

        // Prefill email passed from MainActivity.
        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (email != null && !email.trim().isEmpty()) {
            etResetEmail.setText(email.trim());
        }
    }

    private void initializeViews() {
        etResetEmail = findViewById(R.id.etResetEmail);
        btnSendReset = findViewById(R.id.btnSendReset);
        tvBackLogin = findViewById(R.id.tvBackLogin);
        tvResetStatus = findViewById(R.id.tvResetStatus);
        progressReset = findViewById(R.id.progressReset);
    }

    private void setupListeners() {
        btnSendReset.setOnClickListener(v -> sendPasswordResetEmail());
        tvBackLogin.setOnClickListener(v -> finish());
    }

    private void sendPasswordResetEmail() {
        String email = etResetEmail.getText().toString().trim();

        tvResetStatus.setVisibility(View.GONE);
        etResetEmail.setError(null);

        if (email.isEmpty()) {
            etResetEmail.setError(AppLanguage.t(this, "Please enter your email address"));
            etResetEmail.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etResetEmail.setError(AppLanguage.t(this, "Please enter a valid email address"));
            etResetEmail.requestFocus();
            return;
        }

        setLoading(true);

        firebaseAuth.sendPasswordResetEmail(email)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        showSuccessMessage();
                    } else {
                        String errorMessage = "Unable to send reset email. Please try again.";
                        if (task.getException() != null &&
                                task.getException().getLocalizedMessage() != null) {
                            errorMessage = task.getException().getLocalizedMessage();
                        }
                        showErrorMessage(errorMessage);
                    }
                });
    }

    private void showSuccessMessage() {
        String message = "Request submitted successfully.\n\n"
                + "If this email is registered, a password reset link will be sent.\n\n"
                + "Please check your Inbox or Spam folder.";

        tvResetStatus.setText(AppLanguage.t(this, message));
        tvResetStatus.setTextColor(Color.parseColor("#247447"));
        tvResetStatus.setVisibility(View.VISIBLE);

        Toast.makeText(this,AppLanguage.t(this, "Password reset request completed"), Toast.LENGTH_LONG).show();
    }

    private void showErrorMessage(String error) {
        tvResetStatus.setText(AppLanguage.t(this, error));
        tvResetStatus.setTextColor(Color.parseColor("#C62828"));
        tvResetStatus.setVisibility(View.VISIBLE);
    }

    private void setLoading(boolean loading) {
        progressReset.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSendReset.setEnabled(!loading);
        btnSendReset.setText(AppLanguage.t(this, loading ? "Sending..." : "Send Reset Link"));
    }
}
