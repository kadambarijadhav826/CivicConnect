package com.example.civicconnect.data;

/** Fail-closed entry rule for citizen features; network is not required once Auth is established. */
public final class PanelAccessPolicy {
    private PanelAccessPolicy() { }

    public static boolean canOpenCitizenPanel(boolean firebaseConfigured,
                                              boolean authenticated,
                                              boolean verifiedCitizenRole) {
        return firebaseConfigured && authenticated && verifiedCitizenRole;
    }
}
