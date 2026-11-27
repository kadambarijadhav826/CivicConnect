package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class ComplaintEscalationPolicyTest {
    private static final long NOW = 1_000_000L;

    @Test public void prioritySlaDeadlinesAreBasedOnSubmissionTime() {
        assertEquals(NOW + 24 * ComplaintEscalationPolicy.HOUR_MS,
                ComplaintEscalationPolicy.deadline(NOW, "HIGH", 24, 48, 72));
        assertEquals(NOW + 48 * ComplaintEscalationPolicy.HOUR_MS,
                ComplaintEscalationPolicy.deadline(NOW, "MEDIUM", 24, 48, 72));
        assertEquals(NOW + 72 * ComplaintEscalationPolicy.HOUR_MS,
                ComplaintEscalationPolicy.deadline(NOW, "LOW", 24, 48, 72));
    }

    @Test public void uiSlaStatesAndFiltersAreDerivedFromDeadline() {
        long deadline = NOW + 24 * ComplaintEscalationPolicy.HOUR_MS;
        assertEquals(ComplaintEscalationPolicy.NORMAL, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.IN_PROGRESS, "HIGH", "ON_TRACK", deadline, NOW, 6));
        assertEquals(ComplaintEscalationPolicy.APPROACHING, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.IN_PROGRESS, "HIGH", "ON_TRACK", deadline, deadline - 2 * ComplaintEscalationPolicy.HOUR_MS, 6));
        assertEquals(ComplaintEscalationPolicy.OVERDUE, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.IN_PROGRESS, "MEDIUM", "OVERDUE", deadline, deadline + 1, 6));
        assertEquals(ComplaintEscalationPolicy.ESCALATED, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.IN_PROGRESS, "MEDIUM", "ESCALATED", deadline, deadline + 1, 6));
        assertTrue(ComplaintEscalationPolicy.matchesFilter("Overdue", ComplaintEscalationPolicy.ESCALATED));
        assertFalse(ComplaintEscalationPolicy.matchesFilter("Normal", ComplaintEscalationPolicy.OVERDUE));
    }

    @Test public void resolvedAndRejectedComplaintsAreClosedRegardlessOfDeadline() {
        long deadline = NOW - ComplaintEscalationPolicy.HOUR_MS;
        assertEquals(ComplaintEscalationPolicy.CLOSED, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.RESOLVED, "HIGH", "ESCALATED", deadline, NOW, 6));
        assertEquals(ComplaintEscalationPolicy.CLOSED, ComplaintEscalationPolicy.state(
                ComplaintWorkflow.REJECTED, "LOW", "OVERDUE", deadline, NOW, 6));
    }
}
