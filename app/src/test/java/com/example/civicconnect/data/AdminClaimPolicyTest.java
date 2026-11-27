package com.example.civicconnect.data;

import org.junit.Test;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class AdminClaimPolicyTest {
    @Test public void adminRequiresExactBooleanCustomClaim() {
        Map<String,Object> claims = new HashMap<>();
        assertFalse(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.ADMIN, claims));
        claims.put("admin", "true");
        assertFalse(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.ADMIN, claims));
        claims.put("admin", Boolean.TRUE);
        assertTrue(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.ADMIN, claims));
        assertFalse(AdminClaimPolicy.isAdminAuthorized(ComplaintWorkflow.ADMIN, false, claims));
        assertTrue(AdminClaimPolicy.isAdminAuthorized(ComplaintWorkflow.ADMIN, true, claims));
    }

    @Test public void citizenAndOfficerCannotCarryAdminClaim() {
        assertTrue(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.CITIZEN, Collections.emptyMap()));
        assertTrue(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.FIELD_OFFICER, Collections.emptyMap()));
        Map<String,Object> claims = Collections.singletonMap("admin", Boolean.TRUE);
        assertFalse(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.CITIZEN, claims));
        assertFalse(AdminClaimPolicy.isAuthorizedRole(ComplaintWorkflow.FIELD_OFFICER, claims));
    }

    @Test public void unknownRolesAreDenied() {
        assertFalse(AdminClaimPolicy.isAuthorizedRole("superadmin", Collections.emptyMap()));
    }
}
