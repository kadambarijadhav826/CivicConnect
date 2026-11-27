package com.example.civicconnect.ui;

/** Dedicated administrator sign-in entry point; account creation is intentionally unavailable. */
public class AdminLoginActivity extends AuthActivity {
    @Override protected boolean adminLoginOnly() { return true; }
}
