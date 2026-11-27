package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class SyncRetryPolicyTest {
    @Test public void offlineWorkWaitsForConnectivity() {
        assertTrue(SyncRetryPolicy.shouldDeferForNetwork(false));
        assertFalse(SyncRetryPolicy.shouldDeferForNetwork(true));
    }
    @Test public void transientOfflineFailuresRemainRetryableAfterManyAttempts() {
        assertTrue(SyncRetryPolicy.shouldRetry(SyncRetryPolicy.FailureKind.TRANSIENT,1));
        assertTrue(SyncRetryPolicy.shouldRetry(SyncRetryPolicy.FailureKind.TRANSIENT,7));
        assertTrue(SyncRetryPolicy.shouldRetry(SyncRetryPolicy.FailureKind.TRANSIENT,100));
    }
    @Test public void permanentAuthorizationFailuresDoNotRetry() {
        assertFalse(SyncRetryPolicy.shouldRetry(SyncRetryPolicy.FailureKind.PERMANENT,1));
    }
    @Test public void outboxTransitionsPreserveRecoverableStates() {
        assertTrue(SyncState.canTransition(SyncState.PENDING,SyncState.UPLOADING));
        assertTrue(SyncState.canTransition(SyncState.UPLOADING,SyncState.PENDING));
        assertTrue(SyncState.canTransition(SyncState.UPLOADING,SyncState.SYNCED));
        assertTrue(SyncState.canTransition(SyncState.FAILED,SyncState.PENDING));
        assertFalse(SyncState.canTransition(SyncState.SYNCED,SyncState.PENDING));
    }
}
