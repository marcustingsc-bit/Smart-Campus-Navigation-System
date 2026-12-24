package com.example.smartcampusnavigation;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** A scrollable profile editor made in Java: no extra layout XML or Activity registration. */
final class CampusEditProfileDialog {
    interface OnSaved {
        void onSaved(Map<String, Object> updatedProfile);
    }

    private static final int PURPLE = Color.rgb(108, 76, 207);
    private static final int INK = Color.rgb(35, 29, 62);
    private static final String[] GENDERS = {
            "Select gender", "Male", "Female", "Other", "Prefer not to say"
    };

    private final AppCompatActivity activity;
    private final FirebaseUser user;
    private final Map<String, Object> initial;
    private final OnSaved callback;

    private EditText fullName, studentId, dateOfBirth, address, postcode, city, state, country;
    private EditText emergencyName, emergencyRelationship, emergencyPhone;
    private Spinner gender;
    private AlertDialog dialog;

    CampusEditProfileDialog(AppCompatActivity activity, FirebaseUser user,
                            Map<String, Object> current, OnSaved callback) {
        this.activity = activity;
        this.user = user;
        this.initial = new HashMap<>(current);
        this.callback = callback;
    }

    void show() {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(18), dp(22), dp(22));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(text("Edit Profile", 23, INK, true));
        TextView info = text("Add your details after registration. You can save partially; the red ! on Profile disappears only when all required fields are complete.",
                13, Color.DKGRAY, false);
        info.setPadding(0, dp(8), 0, dp(7));
        root.addView(info);

        section(root, "PERSONAL INFORMATION");
        fullName = field(root, "Full Name *", CampusUserProfile.fullName(initial),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME, false);
        studentId = field(root, "Student ID (optional)", CampusUserProfile.value(initial, "studentId"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, false);
        EditText email = field(root, "Email (Firebase account · read only)",
                CampusUserProfile.email(initial, user), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, false);
        email.setFocusable(false);
        email.setClickable(false);
        email.setTextColor(Color.DKGRAY);
        email.setBackgroundColor(Color.rgb(245, 245, 248));

        dateOfBirth = field(root, "Date of Birth *", CampusUserProfile.value(initial, "dateOfBirth"),
                InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE, false);
        dateOfBirth.setHint("YYYY-MM-DD · tap to select");
        dateOfBirth.setFocusable(false);
        dateOfBirth.setOnClickListener(v -> openDatePicker());
        dateOfBirth.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) openDatePicker();
        });

        TextView genderLabel = text("Gender *", 14, INK, true);
        genderLabel.setPadding(0, dp(12), 0, dp(5));
        root.addView(genderLabel);
        gender = new Spinner(activity);
        // Localise gender labels without changing the canonical values stored in Firebase.
        ArrayAdapter<String> genderAdapter = new ArrayAdapter<String>(activity,
                android.R.layout.simple_spinner_item, GENDERS) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                View item = super.getView(position, recycled, parent);
                if (item instanceof TextView)
                    ((TextView) item).setText(AppLanguage.t(activity, getItem(position)));
                return item;
            }
            @Override public View getDropDownView(int position, View recycled, ViewGroup parent) {
                View item = super.getDropDownView(position, recycled, parent);
                if (item instanceof TextView)
                    ((TextView) item).setText(AppLanguage.t(activity, getItem(position)));
                return item;
            }
        };
        genderAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        gender.setAdapter(genderAdapter);
        String savedGender = CampusUserProfile.value(initial, "gender");
        for (int i = 1; i < GENDERS.length; i++) {
            if (GENDERS[i].equalsIgnoreCase(savedGender)) {
                gender.setSelection(i);
                break;
            }
        }
        gender.setMinimumHeight(dp(48));
        root.addView(gender, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        section(root, "HOME ADDRESS");
        address = field(root, "Address *", CampusUserProfile.value(initial, "address"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS, true);
        postcode = field(root, "Postcode *", CampusUserProfile.value(initial, "postcode"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS, false);
        city = field(root, "City *", CampusUserProfile.value(initial, "city"), InputType.TYPE_CLASS_TEXT, false);
        state = field(root, "State *", CampusUserProfile.value(initial, "state"), InputType.TYPE_CLASS_TEXT, false);
        country = field(root, "Country *", CampusUserProfile.value(initial, "country"), InputType.TYPE_CLASS_TEXT, false);

        section(root, "EMERGENCY CONTACT");
        emergencyName = field(root, "Emergency Contact Name *",
                CampusUserProfile.value(initial, "emergencyContactName"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME, false);
        emergencyRelationship = field(root, "Relationship *",
                CampusUserProfile.value(initial, "emergencyContactRelationship"), InputType.TYPE_CLASS_TEXT, false);
        emergencyPhone = field(root, "Phone Number *",
                CampusUserProfile.value(initial, "emergencyContactPhone"), InputType.TYPE_CLASS_PHONE, false);

        TextView note = text("* Required for a complete profile. Student ID is optional. Authorized campus administrators may view these details when a student needs assistance. Provide a trusted emergency contact. Firestore rules must restrict access to you and authorized admins.",
                12, Color.DKGRAY, false);
        note.setPadding(0, dp(16), 0, dp(5));
        root.addView(note);

        dialog = new AlertDialog.Builder(activity)
                .setView(scroll)
                .setNegativeButton(AppLanguage.t(activity, "CANCEL"), null)
                .setPositiveButton(AppLanguage.t(activity, "SAVE PROFILE"), null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(PURPLE);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save());
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.getWindow().setLayout(
                    Math.min(dp(480), (int) (activity.getResources().getDisplayMetrics().widthPixels * .95f)),
                    (int) (activity.getResources().getDisplayMetrics().heightPixels * .86f));
        }
    }

    private void openDatePicker() {
        Calendar now = Calendar.getInstance();
        Calendar selected = Calendar.getInstance();
        selected.add(Calendar.YEAR, -20);
        String date = dateOfBirth.getText().toString().trim();
        if (date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            String[] parts = date.split("-");
            selected.set(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1,
                    Integer.parseInt(parts[2]));
        }
        DatePickerDialog picker = new DatePickerDialog(activity,
                (view, year, month, day) -> dateOfBirth.setText(
                        String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)),
                selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH));
        picker.getDatePicker().setMaxDate(now.getTimeInMillis());
        picker.show();
    }

    private void save() {
        if (user == null) {
            Toast.makeText(activity,AppLanguage.t(activity, "Please sign in first."), Toast.LENGTH_LONG).show();
            return;
        }
        String name = value(fullName);
        if (name.isEmpty() || name.length() > 100) {
            fullName.setError("Enter a full name (1–100 characters)");
            fullName.requestFocus();
            return;
        }
        String postal = value(postcode);
        if (!postal.isEmpty() && !postal.matches("[A-Za-z0-9 -]{3,12}")) {
            postcode.setError("Enter a valid postcode");
            postcode.requestFocus();
            return;
        }
        String phone = value(emergencyPhone);
        if (!phone.isEmpty()) {
            String digits = phone.replaceAll("\\D", "");
            if (digits.length() < 7 || digits.length() > 18 ||
                    !phone.matches("[+0-9()\\s-]{7,26}")) {
                emergencyPhone.setError("Enter a valid contact phone number");
                emergencyPhone.requestFocus();
                return;
            }
        }
        String birth = value(dateOfBirth);
        if (!birth.isEmpty() && !birth.matches("\\d{4}-\\d{2}-\\d{2}")) {
            dateOfBirth.setError("Select a valid birth date");
            return;
        }

        Map<String, Object> patch = new HashMap<>();
        patch.put("fullName", name);
        patch.put("username", name); // Compatibility with older Admin and Register code.
        patch.put("studentId", value(studentId));
        patch.put("email", CampusUserProfile.email(initial, user));
        patch.put("dateOfBirth", birth);
        patch.put("gender", gender.getSelectedItemPosition() == 0
                ? "" : String.valueOf(gender.getSelectedItem()));
        patch.put("address", value(address));
        patch.put("postcode", postal);
        patch.put("city", value(city));
        patch.put("state", value(state));
        patch.put("country", value(country));
        patch.put("emergencyContactName", value(emergencyName));
        patch.put("emergencyContactRelationship", value(emergencyRelationship));
        patch.put("emergencyContactPhone", phone);
        Map<String, Object> combined = new HashMap<>(initial);
        combined.putAll(patch);
        patch.put("profileComplete", CampusUserProfile.complete(combined, user));
        patch.put("profileUpdatedAt", FieldValue.serverTimestamp());

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(AppLanguage.t(activity, "SAVING..."));
        FirebaseFirestore.getInstance().collection("users").document(user.getUid())
                .set(patch, SetOptions.merge())
                .addOnCompleteListener(activity, task -> {
                    if (!task.isSuccessful()) {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(AppLanguage.t(activity, "SAVE PROFILE"));
                        Toast.makeText(activity,AppLanguage.t(activity, "Profile not saved. Check your connection and Firestore permissions."),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    user.updateProfile(new UserProfileChangeRequest.Builder()
                            .setDisplayName(name).build());
                    dialog.dismiss();
                    callback.onSaved(combined);
                    int remaining = CampusUserProfile.fieldsRemaining(combined, user);
                    Toast.makeText(activity,AppLanguage.t(activity, remaining == 0 ? "Profile complete!" :
                                    "Profile saved. " + remaining + " required fields remaining."),
                            Toast.LENGTH_LONG).show();
                });
    }

    private int dp(float n) {
        return Math.round(n * activity.getResources().getDisplayMetrics().density);
    }

    private static String value(EditText input) {
        return input.getText().toString().trim();
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(AppLanguage.t(activity, value));
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private void section(LinearLayout root, String label) {
        TextView heading = text(label, 13, PURPLE, true);
        heading.setPadding(0, dp(21), 0, dp(4));
        root.addView(heading);
    }

    private EditText field(LinearLayout root, String label, String existing, int inputType, boolean multiline) {
        TextView heading = text(label, 14, INK, true);
        heading.setPadding(0, dp(11), 0, dp(5));
        root.addView(heading);
        EditText input = new EditText(activity);
        input.setInputType(inputType);
        input.setText(existing);
        input.setTextColor(INK);
        input.setTextSize(15);
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        input.setMinHeight(dp(multiline ? 76 : 48));
        if (!multiline) input.setSingleLine(true);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.WHITE);
        border.setCornerRadius(dp(12));
        border.setStroke(dp(1), Color.rgb(211, 207, 222));
        input.setBackground(border);
        root.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return input;
    }
}
