package com.example.civicconnect.data;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ComplaintRepository {
    public interface Result { void done(boolean ok,String message); }
    private final Context appContext;
    private final LocalStore local;
    private final FirebaseFirestore db;

    public ComplaintRepository(Context context){
        appContext=context.getApplicationContext();local=new LocalStore(appContext);
        db=FirebaseApp.getApps(appContext).isEmpty()?null:FirebaseFirestore.getInstance();
    }

    public List<Complaint> cached(String uid){
        FirebaseUser user=currentUser();
        if(db==null||user==null)return java.util.Collections.emptyList();
        return user.getUid().equals(uid)&&RoleSession.hasRole(appContext,uid,ComplaintWorkflow.CITIZEN)?local.all(uid):java.util.Collections.emptyList();
    }

    /** Saves to the SQLite outbox first; cloud transfer is always performed by SyncWorker. */
    public void submit(Complaint complaint,Result result){
        FirebaseUser user=currentUser();
        if(db==null||user==null){
            result.done(false,"Connect to the internet and sign in with a Firebase citizen account before creating a report. Authenticated citizens can save reports offline.");return;
        }
        if(!user.getUid().equals(complaint.userId)){
            result.done(false,"This report does not belong to the signed-in account and was not saved.");return;
        }
        if(!RoleSession.hasRole(appContext,user.getUid(),ComplaintWorkflow.CITIZEN)){
            result.done(false,"Only a verified citizen account can submit civic complaints.");return;
        }
        String state=local.enqueue(complaint);
        if(SyncState.SYNCED.equals(state)){result.done(true,"This complaint has already synced.");return;}
        try{SyncScheduler.enqueue(appContext);}
        catch(RuntimeException error){local.markPending(complaint.id,"Background sync could not be scheduled: "+safeMessage(error));result.done(false,"Saved on this device. Background sync could not start; reopen the app to retry.");return;}
        result.done(true,NetworkMonitor.hasInternet(appContext)
                ?"Saved on this device and queued for background sync."
                :"Saved offline. It will upload automatically when internet returns.");
    }

    public void retry(Complaint complaint,Result result){
        FirebaseUser user=currentUser();
        if(db==null||user==null){result.done(false,"Sign in to the account that created this report before retrying.");return;}
        if(!user.getUid().equals(complaint.userId)||!RoleSession.hasRole(appContext,user.getUid(),ComplaintWorkflow.CITIZEN)){result.done(false,"Sign in to the verified citizen account that created this report before retrying.");return;}
        if(!local.retryPending(complaint.id,user.getUid())){result.done(false,"This report is already uploading or has already synced.");return;}
        try{SyncScheduler.enqueueRetry(appContext);result.done(true,NetworkMonitor.hasInternet(appContext)?"Retry started. Waiting for Firebase confirmation.":"Retry queued for when internet returns.");}
        catch(RuntimeException error){local.markPending(complaint.id,"Background sync could not be scheduled: "+safeMessage(error));result.done(false,"Retry remains queued locally. Reopen the app to retry.");}
    }

    public void schedulePendingSync(){
        FirebaseUser user=currentUser();
        if(user!=null&&RoleSession.hasRole(appContext,user.getUid(),ComplaintWorkflow.CITIZEN)&&!local.pendingForUser(user.getUid()).isEmpty())SyncScheduler.enqueue(appContext);
    }

    /** Refreshes cloud records but returns the merged local view so pending/offline reports stay visible. */
    public void load(String uid,java.util.function.Consumer<List<Complaint>> callback){
        FirebaseUser user=currentUser();
        if(db==null||user==null){callback.accept(java.util.Collections.emptyList());return;}
        if(!user.getUid().equals(uid)||!RoleSession.hasRole(appContext,uid,ComplaintWorkflow.CITIZEN)){
            callback.accept(java.util.Collections.emptyList());return;
        }
        db.collection("Complaints").whereEqualTo("userId",uid).get()
                .addOnSuccessListener(snapshot->{
                    for(DocumentSnapshot document:snapshot.getDocuments()){
                        Complaint c=Complaint.fromMap(document.getData()==null?new HashMap<>():document.getData());
                        c.id=document.getId();local.saveSynced(c);
                    }
                    callback.accept(local.all(uid));
                })
                .addOnFailureListener(error->callback.accept(local.all(uid)));
    }

    private FirebaseUser currentUser(){
        if(db==null)return null;
        try{return FirebaseAuth.getInstance().getCurrentUser();}
        catch(IllegalStateException ignored){return null;}
    }
    private static String safeMessage(Exception error){String m=error.getLocalizedMessage();return m==null?error.getClass().getSimpleName():m;}
    public static Map<String,Object> history(String complaintId,String fromStatus,String toStatus,String actorUid,String note){Map<String,Object> h=new HashMap<>();h.put("complaintId",complaintId);h.put("fromStatus",fromStatus);h.put("status",toStatus);h.put("actorUid",actorUid);h.put("remarks",note);h.put("timestamp",System.currentTimeMillis());return h;}
}
