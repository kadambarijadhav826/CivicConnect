package com.example.civicconnect.data;

import android.content.Context;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

public final class SyncScheduler {
    public static final String UNIQUE_WORK_NAME="civicconnect_complaint_outbox_sync";
    private SyncScheduler() { }
    public static void enqueue(Context context) {
        enqueue(context, ExistingWorkPolicy.KEEP);
    }

    /** Explicit user retry replaces an exhausted/backed-off worker while keeping every SQLite row. */
    public static void enqueueRetry(Context context) {
        enqueue(context, ExistingWorkPolicy.REPLACE);
    }

    private static void enqueue(Context context, ExistingWorkPolicy policy) {
        Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniqueWork(UNIQUE_WORK_NAME,policy,request);
    }
}
