package com.example.civicconnect.data;

import java.util.Locale;

/** Validates the Firestore profile against the authenticated Firebase identity. */
public final class AccountProfileValidator {
    private AccountProfileValidator() { }
    public static boolean isValid(String role,String profileEmail,String authEmail) {
        return ComplaintWorkflow.isValidRole(role)
                && profileEmail!=null && authEmail!=null
                && profileEmail.trim().toLowerCase(Locale.ROOT).equals(authEmail.trim().toLowerCase(Locale.ROOT));
    }
}
