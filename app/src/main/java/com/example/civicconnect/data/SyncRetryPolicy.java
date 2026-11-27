package com.example.civicconnect.data;

public final class SyncRetryPolicy {
    public enum FailureKind { TRANSIENT, PERMANENT }
    private SyncRetryPolicy() { }
    public static boolean shouldDeferForNetwork(boolean hasInternet){return !hasInternet;}
    public static boolean shouldRetry(FailureKind kind,int attempts) {
        // Connectivity and Firestore UNAVAILABLE errors can outlast any fixed retry cap.
        // WorkManager applies exponential backoff; explicit retry can replace that work.
        return kind==FailureKind.TRANSIENT;
    }
}
