package com.example.civicconnect;

import android.app.Application;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Initializes emulator-safe App Check before any Activity can issue Firebase requests. */
public final class CivicConnectApplication extends Application {
    private static final String TAG = "CivicConnectFirebase";

    @Override public void onCreate() {
        super.onCreate();
        FirebaseApp app = FirebaseApp.initializeApp(this);
        if (app == null) {
            Log.e(TAG, "Firebase is not configured: google-services.json was not loaded.");
            return;
        }
        boolean debugBuild = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debugBuild) {
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance());
            Log.i(TAG, "Debug App Check provider installed for this debug build.");
        }
    }
}
