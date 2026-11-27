package com.example.civicconnect.data;

import java.util.List;

/** Counts are derived from actual complaint statuses; rejected reports are not in progress. */
public final class ComplaintStats {
    public final int total, pending, inProgress, resolved, rejected;
    private ComplaintStats(int total, int pending, int inProgress, int resolved, int rejected) {
        this.total=total; this.pending=pending; this.inProgress=inProgress;
        this.resolved=resolved; this.rejected=rejected;
    }
    public static ComplaintStats from(List<Complaint> complaints) {
        int pending=0, inProgress=0, resolved=0, rejected=0;
        for (Complaint c : complaints) {
            if (ComplaintWorkflow.SUBMITTED.equals(c.status) || ComplaintWorkflow.VERIFYING.equals(c.status)
                    || ComplaintWorkflow.ASSIGNED.equals(c.status)) pending++;
            else if (ComplaintWorkflow.IN_PROGRESS.equals(c.status)) inProgress++;
            else if (ComplaintWorkflow.RESOLVED.equals(c.status)) resolved++;
            else if (ComplaintWorkflow.REJECTED.equals(c.status)) rejected++;
        }
        return new ComplaintStats(complaints.size(),pending,inProgress,resolved,rejected);
    }
}
