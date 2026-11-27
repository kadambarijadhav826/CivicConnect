package com.example.civicconnect.data;

import java.util.Map;

/** Client-side role gate. Firestore and Storage rules independently enforce this custom claim. */
public final class AdminClaimPolicy {
    private AdminClaimPolicy() { }

    public static boolean hasAdminClaim(Map<String, Object> claims) {
        return claims != null && Boolean.TRUE.equals(claims.get("admin"));
    }

    public static boolean isAdminAuthorized(String profileRole, boolean emailVerified,
                                            Map<String, Object> claims) {
        return ComplaintWorkflow.ADMIN.equals(profileRole) && emailVerified && hasAdminClaim(claims);
    }

    /** Profile role and verified token claim must agree before opening administrator functions. */
    public static boolean isAuthorizedRole(String profileRole, Map<String, Object> claims) {
        if (ComplaintWorkflow.ADMIN.equals(profileRole)) return hasAdminClaim(claims);
        return !hasAdminClaim(claims) && (ComplaintWorkflow.CITIZEN.equals(profileRole)
                || ComplaintWorkflow.FIELD_OFFICER.equals(profileRole));
    }
}
