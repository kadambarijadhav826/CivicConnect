package com.example.civicconnect.data;

public final class SyncState {
    public static final String PENDING="PENDING", UPLOADING="UPLOADING", SYNCED="SYNCED", FAILED="FAILED";
    private SyncState() { }
    public static boolean canTransition(String from,String to){
        if(from==null)return PENDING.equals(to)||SYNCED.equals(to);
        if(from.equals(to))return true;
        if(PENDING.equals(from))return UPLOADING.equals(to)||FAILED.equals(to)||SYNCED.equals(to);
        if(UPLOADING.equals(from))return PENDING.equals(to)||FAILED.equals(to)||SYNCED.equals(to);
        if(FAILED.equals(from))return PENDING.equals(to)||SYNCED.equals(to);
        return false;
    }
}
