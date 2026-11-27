package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class PanelAccessPolicyTest {
    @Test public void localModeCannotOpenCitizenPanel() {
        assertFalse(PanelAccessPolicy.canOpenCitizenPanel(false, false, false));
        assertFalse(PanelAccessPolicy.canOpenCitizenPanel(true, false, false));
    }

    @Test public void onlyAuthenticatedCitizenRoleCanOpenCitizenPanel() {
        assertTrue(PanelAccessPolicy.canOpenCitizenPanel(true, true, true));
        assertFalse(PanelAccessPolicy.canOpenCitizenPanel(true, true, false));
        assertFalse(PanelAccessPolicy.canOpenCitizenPanel(false, true, true));
    }

    @Test public void authenticatedCitizensCanKeepUsingCachedFeaturesOffline() {
        // Connectivity is deliberately not part of the gate: established sessions retain local/offline access.
        assertTrue(PanelAccessPolicy.canOpenCitizenPanel(true, true, true));
    }
}
