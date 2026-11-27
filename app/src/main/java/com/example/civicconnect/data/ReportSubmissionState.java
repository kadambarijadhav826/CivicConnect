package com.example.civicconnect.data;

/** Encodes the boundary between a locally queued report and a Firebase-confirmed report. */
public final class ReportSubmissionState {
    private ReportSubmissionState() { }

    public static boolean isCloudConfirmed(String state) {
        return SyncState.SYNCED.equals(state);
    }
}
