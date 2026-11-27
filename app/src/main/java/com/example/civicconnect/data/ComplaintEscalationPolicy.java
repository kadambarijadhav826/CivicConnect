package com.example.civicconnect.data;

import java.util.Locale;

/** Explainable SLA projection used by the UI; the scheduled Firebase function is authoritative. */
public final class ComplaintEscalationPolicy {
    public static final String NORMAL = "Normal";
    public static final String APPROACHING = "Approaching deadline";
    public static final String OVERDUE = "Overdue";
    public static final String ESCALATED = "Escalated";
    public static final String CLOSED = "Closed";
    public static final long HOUR_MS = 60L * 60L * 1000L;

    private ComplaintEscalationPolicy() { }

    public static int defaultHours(String priority) {
        if ("HIGH".equalsIgnoreCase(priority)) return 24;
        if ("LOW".equalsIgnoreCase(priority)) return 72;
        return 48;
    }

    public static long deadline(long submittedAt, String priority, int highHours, int mediumHours, int lowHours) {
        if (submittedAt <= 0) return 0;
        int hours = "HIGH".equalsIgnoreCase(priority) ? highHours
                : "LOW".equalsIgnoreCase(priority) ? lowHours : mediumHours;
        return submittedAt + Math.max(1, hours) * HOUR_MS;
    }

    public static String state(String complaintStatus, String priority, String storedState, long deadlineAt,
                               long now, int approachingHours) {
        if (ComplaintWorkflow.RESOLVED.equals(complaintStatus) || ComplaintWorkflow.REJECTED.equals(complaintStatus)) return CLOSED;
        if (storedState != null && "ESCALATED".equalsIgnoreCase(storedState)) return ESCALATED;
        if (deadlineAt <= 0) return NORMAL;
        if (now >= deadlineAt) return OVERDUE;
        int sla = defaultHours(priority);
        long window = Math.min(Math.max(1, approachingHours) * HOUR_MS, Math.max(HOUR_MS, sla * HOUR_MS / 4));
        return deadlineAt - now <= window ? APPROACHING : NORMAL;
    }

    public static String remaining(long deadlineAt, String state, long now) {
        if (CLOSED.equals(state)) return "Resolution workflow closed";
        if (deadlineAt <= 0) return "Deadline pending server setup";
        long delta = deadlineAt - now;
        boolean overdue = delta <= 0;
        long minutes = Math.max(1, Math.abs(delta) / 60000L);
        long days = minutes / (24 * 60);
        long hours = (minutes % (24 * 60)) / 60;
        long mins = minutes % 60;
        String value = days > 0 ? days + "d " + hours + "h" : hours > 0 ? hours + "h " + mins + "m" : mins + "m";
        return overdue ? "Overdue by " + value : "Due in " + value;
    }

    public static String normalizedFilter(String value) {
        if (value == null) return "All";
        String trimmed = value.trim();
        return trimmed.isEmpty() ? "All" : trimmed;
    }

    public static boolean matchesFilter(String filter, String state) {
        String selected = normalizedFilter(filter);
        if ("All".equals(selected)) return true;
        if (OVERDUE.equals(selected)) return OVERDUE.equals(state) || ESCALATED.equals(state);
        if (APPROACHING.equals(selected)) return APPROACHING.equals(state);
        if (NORMAL.equals(selected)) return NORMAL.equals(state);
        return false;
    }

    public static String labelForState(String state) { return state == null ? NORMAL : state.toUpperCase(Locale.ROOT); }
}
