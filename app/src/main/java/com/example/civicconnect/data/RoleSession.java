package com.example.civicconnect.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores only the last server-verified role as a UI/repository guard; Firestore rules remain authoritative. */
public final class RoleSession {
    private static final String PREFS = "verified_role_session";
    private static final String KEY_UID = "uid";
    private static final String KEY_ROLE = "role";
    private RoleSession() { }

    public static void save(Context context, String uid, String role) {
        preferences(context).edit().putString(KEY_UID, uid).putString(KEY_ROLE, role).apply();
    }

    public static boolean hasRole(Context context, String uid, String role) {
        SharedPreferences prefs = preferences(context);
        return uid != null && uid.equals(prefs.getString(KEY_UID, null))
                && role.equals(prefs.getString(KEY_ROLE, null));
    }

    public static String roleFor(Context context, String uid) {
        SharedPreferences prefs = preferences(context);
        return uid != null && uid.equals(prefs.getString(KEY_UID, null))
                ? prefs.getString(KEY_ROLE, "") : "";
    }

    public static void clear(Context context) { preferences(context).edit().clear().apply(); }
    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
