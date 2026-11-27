package com.example.civicconnect.data;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Owner-scoped access to citizen notifications. Firestore rules are authoritative. */
public final class NotificationRepository {
    public interface Updates { void onNotifications(List<CivicNotification> notifications, Exception error); }
    public interface Result { void onComplete(boolean success, Exception error); }

    private final FirebaseFirestore db;
    public NotificationRepository(){db=FirebaseFirestore.getInstance();}

    public ListenerRegistration observe(String uid, Updates updates){
        if(uid==null||uid.trim().isEmpty())throw new IllegalArgumentException("A signed-in user is required.");
        return db.collection("Notifications").whereEqualTo("userId",uid)
                .addSnapshotListener((snapshot,error)->{
                    if(error!=null){updates.onNotifications(Collections.emptyList(),error);return;}
                    updates.onNotifications(parse(snapshot),null);
                });
    }

    public void markRead(String notificationId,String uid,Result result){
        if(notificationId==null||notificationId.trim().isEmpty()||uid==null||uid.trim().isEmpty()){
            result.onComplete(false,new IllegalArgumentException("Notification or user ID is missing."));return;
        }
        db.collection("Notifications").document(notificationId).update("isRead",true,"readAt",System.currentTimeMillis())
                .addOnSuccessListener(unused->result.onComplete(true,null))
                .addOnFailureListener(error->result.onComplete(false,error));
    }

    private List<CivicNotification> parse(QuerySnapshot snapshot){
        List<CivicNotification> result=new ArrayList<>();
        if(snapshot!=null)for(com.google.firebase.firestore.DocumentSnapshot document:snapshot.getDocuments())result.add(CivicNotification.from(document));
        Collections.sort(result,Comparator.comparingLong((CivicNotification item)->item.createdAt).reversed());
        return result;
    }
}
