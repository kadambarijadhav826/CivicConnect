package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class RoleRouterTest {
    @Test public void citizenAndAdminRouteToSeparatePanels() {
        assertEquals(RoleRouter.Panel.CITIZEN,RoleRouter.panelFor(ComplaintWorkflow.CITIZEN));
        assertEquals(RoleRouter.Panel.ADMIN,RoleRouter.panelFor(ComplaintWorkflow.ADMIN));
        assertNotEquals(RoleRouter.panelFor(ComplaintWorkflow.CITIZEN),RoleRouter.panelFor(ComplaintWorkflow.ADMIN));
    }

    @Test public void citizenCannotUseAdminOperationsAndAdminCanManageAll() {
        assertFalse(RoleRouter.canUseOperations(ComplaintWorkflow.CITIZEN));
        assertFalse(RoleRouter.canManageAllComplaints(ComplaintWorkflow.CITIZEN));
        assertTrue(RoleRouter.canUseOperations(ComplaintWorkflow.ADMIN));
        assertTrue(RoleRouter.canManageAllComplaints(ComplaintWorkflow.ADMIN));
    }

    @Test public void fieldOfficerRetainsOnlyAssignedOperationsPanel() {
        assertEquals(RoleRouter.Panel.FIELD_OPERATIONS,RoleRouter.panelFor(ComplaintWorkflow.FIELD_OFFICER));
        assertTrue(RoleRouter.canUseOperations(ComplaintWorkflow.FIELD_OFFICER));
        assertFalse(RoleRouter.canManageAllComplaints(ComplaintWorkflow.FIELD_OFFICER));
        assertEquals(RoleRouter.Panel.DENIED,RoleRouter.panelFor("unprovisioned"));
    }

    @Test public void administratorCredentialsMustUseDedicatedLoginEntry(){
        assertTrue(RoleRouter.allowedAtLoginEntry(ComplaintWorkflow.CITIZEN,false));
        assertFalse(RoleRouter.allowedAtLoginEntry(ComplaintWorkflow.ADMIN,false));
        assertTrue(RoleRouter.allowedAtLoginEntry(ComplaintWorkflow.ADMIN,true));
        assertFalse(RoleRouter.allowedAtLoginEntry(ComplaintWorkflow.CITIZEN,true));
    }
}
