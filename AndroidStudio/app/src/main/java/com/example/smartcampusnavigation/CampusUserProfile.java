package com.example.smartcampusnavigation;

import com.google.firebase.auth.FirebaseUser;
import java.util.Map;

/**
 * Shared Firestore profile field names and completion rules.
 * Student ID is optional; a profile is complete when all other requested
 * personal, address and emergency contact fields have been supplied.
 * A "Prefer not to say" gender choice counts as an answered field.
 */
final class CampusUserProfile {
    private CampusUserProfile() {}

    static String value(Map<String, Object> data, String key) {
        if (data == null) return "";
        Object object = data.get(key);
        return object == null ? "" : String.valueOf(object).trim();
    }

    static String fullName(Map<String, Object> data) {
        String name = value(data, "fullName");
        return !name.isEmpty() ? name : value(data, "username");
    }

    static String email(Map<String, Object> data, FirebaseUser user) {
        if (user != null && user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
            return user.getEmail().trim();
        }
        return value(data, "email");
    }

    static int fieldsRemaining(Map<String, Object> data, FirebaseUser user) {
        if (user == null) return 0; // Guests do not have profiles to complete.
        int missing = 0;
        if (fullName(data).isEmpty()) missing++;
        if (email(data, user).isEmpty()) missing++;
        String[] required = {
                "dateOfBirth", "gender", "address", "postcode", "city", "state", "country",
                "emergencyContactName", "emergencyContactRelationship", "emergencyContactPhone"
        };
        for (String field : required) {
            if (value(data, field).isEmpty()) missing++;
        }
        return missing;
    }

    static boolean complete(Map<String, Object> data, FirebaseUser user) {
        return user != null && fieldsRemaining(data, user) == 0;
    }
}
