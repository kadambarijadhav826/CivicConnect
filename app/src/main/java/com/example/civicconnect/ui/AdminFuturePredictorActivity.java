package com.example.civicconnect.ui;

/** Dedicated admin entry point; the base activity independently verifies the Firebase custom claim. */
public final class AdminFuturePredictorActivity extends FuturePredictorBaseActivity {
    @Override protected boolean isAdminPanel() { return true; }
}
