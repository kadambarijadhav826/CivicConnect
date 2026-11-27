package com.example.civicconnect.data;

/** Role-to-panel policy shared by authentication, panel guards, and unit tests. */
public final class RoleRouter {
    public enum Panel { CITIZEN, ADMIN, FIELD_OPERATIONS, DENIED }
    private RoleRouter() { }

    public static Panel panelFor(String role) {
        if (ComplaintWorkflow.CITIZEN.equals(role)) return Panel.CITIZEN;
        if (ComplaintWorkflow.ADMIN.equals(role)) return Panel.ADMIN;
        if (ComplaintWorkflow.FIELD_OFFICER.equals(role)) return Panel.FIELD_OPERATIONS;
        return Panel.DENIED;
    }

    public static boolean canManageAllComplaints(String role) {
        return ComplaintWorkflow.ADMIN.equals(role);
    }

    public static boolean canUseOperations(String role) {
        Panel panel = panelFor(role);
        return panel == Panel.ADMIN || panel == Panel.FIELD_OPERATIONS;
    }

    /** Keeps administrator credentials on the dedicated admin entry screen. */
    public static boolean allowedAtLoginEntry(String role,boolean administratorEntry) {
        if (administratorEntry) return ComplaintWorkflow.ADMIN.equals(role);
        return ComplaintWorkflow.CITIZEN.equals(role)||ComplaintWorkflow.FIELD_OFFICER.equals(role);
    }
}
