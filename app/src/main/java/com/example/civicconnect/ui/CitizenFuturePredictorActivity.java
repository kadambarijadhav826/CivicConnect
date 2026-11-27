package com.example.civicconnect.ui;

/** Dedicated citizen entry point; only server-published hotspot and maintenance records are queried. */
public final class CitizenFuturePredictorActivity extends FuturePredictorBaseActivity {
    @Override protected boolean isAdminPanel() { return false; }
}
