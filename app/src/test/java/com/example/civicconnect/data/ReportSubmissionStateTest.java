package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReportSubmissionStateTest {
    @Test public void onlyFirebaseSyncedStateIsConfirmed(){
        assertTrue(ReportSubmissionState.isCloudConfirmed(SyncState.SYNCED));
        assertFalse(ReportSubmissionState.isCloudConfirmed(SyncState.PENDING));
        assertFalse(ReportSubmissionState.isCloudConfirmed(SyncState.UPLOADING));
        assertFalse(ReportSubmissionState.isCloudConfirmed(SyncState.FAILED));
        assertFalse(ReportSubmissionState.isCloudConfirmed(null));
    }
}
