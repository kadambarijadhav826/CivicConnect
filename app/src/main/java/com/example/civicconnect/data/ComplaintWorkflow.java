package com.example.civicconnect.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Client-side workflow guidance. Firestore rules enforce the same transitions server-side. */
public final class ComplaintWorkflow {
    public static final String CITIZEN = "citizen";
    public static final String ADMIN = "admin";
    public static final String FIELD_OFFICER = "field_officer";
    public static final String SUBMITTED = "Submitted";
    public static final String VERIFYING = "Under Verification";
    public static final String ASSIGNED = "Assigned to Department";
    public static final String IN_PROGRESS = "In Progress";
    public static final String RESOLVED = "Resolved";
    public static final String REJECTED = "Rejected";

    private ComplaintWorkflow() { }

    public static boolean isValidRole(String role) {
        return CITIZEN.equals(role) || ADMIN.equals(role) || FIELD_OFFICER.equals(role);
    }

    public static List<String> nextStatuses(String role, String current, boolean assignedOfficer) {
        if (ADMIN.equals(role)) {
            switch (current) {
                case SUBMITTED: return Arrays.asList(VERIFYING, REJECTED);
                case VERIFYING: return Arrays.asList(ASSIGNED, REJECTED);
                case ASSIGNED: return Arrays.asList(IN_PROGRESS, REJECTED);
                case IN_PROGRESS: return Arrays.asList(RESOLVED, REJECTED);
                default: return Collections.emptyList();
            }
        }
        if (FIELD_OFFICER.equals(role) && assignedOfficer) {
            if (ASSIGNED.equals(current)) return Collections.singletonList(IN_PROGRESS);
            if (IN_PROGRESS.equals(current)) return Collections.singletonList(RESOLVED);
        }
        return Collections.emptyList();
    }

    /** Status actions shown in Admin details; Submitted is presented to staff as Pending. */
    public static List<String> adminStatusActions(String current) {
        if (SUBMITTED.equals(current) || VERIFYING.equals(current) || ASSIGNED.equals(current))
            return Arrays.asList(IN_PROGRESS, REJECTED);
        if (IN_PROGRESS.equals(current)) return Arrays.asList(RESOLVED, REJECTED);
        return Collections.emptyList();
    }

    public static boolean canAdminSetStatus(String current, String next, String reason) {
        if (!adminStatusActions(current).contains(next)) return false;
        if (REJECTED.equals(next) || RESOLVED.equals(next))
            return reason != null && !reason.trim().isEmpty();
        return true;
    }

    public static String displayStatus(String status) {
        return SUBMITTED.equals(status) ? "Pending" : status;
    }

    public static boolean canTransition(String role, String current, String next,
                                        boolean assignedOfficer, String department, String reason) {
        if (!nextStatuses(role, current, assignedOfficer).contains(next)) return false;
        if (ASSIGNED.equals(next) && (department == null || department.trim().isEmpty())) return false;
        if (REJECTED.equals(next) || RESOLVED.equals(next))
            return reason != null && !reason.trim().isEmpty();
        return true;
    }
}
