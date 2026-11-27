package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class ComplaintWorkflowTest {
    @Test public void acceptsOnlyKnownRoles() {
        assertTrue(ComplaintWorkflow.isValidRole("citizen"));
        assertTrue(ComplaintWorkflow.isValidRole("admin"));
        assertTrue(ComplaintWorkflow.isValidRole("field_officer"));
        assertFalse(ComplaintWorkflow.isValidRole("superadmin"));
    }
    @Test public void citizenCannotChangeComplaintStatus() {
        assertTrue(ComplaintWorkflow.nextStatuses("citizen",ComplaintWorkflow.SUBMITTED,false).isEmpty());
    }
    @Test public void adminMustFollowWorkflowAndProvideAssignmentAndRejectionReason() {
        assertTrue(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.VERIFYING,false,"",""));
        assertFalse(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.RESOLVED,false,"Roads",""));
        assertFalse(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.VERIFYING,ComplaintWorkflow.ASSIGNED,false,"",""));
        assertTrue(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.VERIFYING,ComplaintWorkflow.ASSIGNED,false,"Roads",""));
        assertFalse(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.REJECTED,false,"Roads"," "));
    }
    @Test public void onlyAssignedOfficerMayAdvanceFieldWork() {
        assertTrue(ComplaintWorkflow.canTransition("field_officer",ComplaintWorkflow.ASSIGNED,ComplaintWorkflow.IN_PROGRESS,true,"Roads",""));
        assertFalse(ComplaintWorkflow.canTransition("field_officer",ComplaintWorkflow.ASSIGNED,ComplaintWorkflow.IN_PROGRESS,false,"Roads",""));
        assertFalse(ComplaintWorkflow.canTransition("field_officer",ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.REJECTED,true,"Roads","reason"));
    }

    @Test public void resolutionRequiresRemarksForAdminAndAssignedOfficer() {
        assertFalse(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,false,"Roads"," "));
        assertTrue(ComplaintWorkflow.canTransition("admin",ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,false,"Roads","Fixed and inspected"));
        assertFalse(ComplaintWorkflow.canTransition("field_officer",ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,true,"Roads",""));
        assertTrue(ComplaintWorkflow.canTransition("field_officer",ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,true,"Roads","Repair completed"));
    }

    @Test public void adminStatusManagementUsesPendingLabelAndRequiresReasons() {
        assertEquals("Pending",ComplaintWorkflow.displayStatus(ComplaintWorkflow.SUBMITTED));
        assertTrue(ComplaintWorkflow.adminStatusActions(ComplaintWorkflow.SUBMITTED).contains(ComplaintWorkflow.IN_PROGRESS));
        assertTrue(ComplaintWorkflow.canAdminSetStatus(ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.IN_PROGRESS,""));
        assertFalse(ComplaintWorkflow.canAdminSetStatus(ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.REJECTED," "));
        assertTrue(ComplaintWorkflow.canAdminSetStatus(ComplaintWorkflow.SUBMITTED,ComplaintWorkflow.REJECTED,"Invalid report"));
        assertFalse(ComplaintWorkflow.canAdminSetStatus(ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,""));
        assertTrue(ComplaintWorkflow.canAdminSetStatus(ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,"Repair completed"));
        assertTrue(ComplaintWorkflow.adminStatusActions(ComplaintWorkflow.RESOLVED).isEmpty());
        assertTrue(ComplaintWorkflow.adminStatusActions(ComplaintWorkflow.REJECTED).isEmpty());
    }
}
