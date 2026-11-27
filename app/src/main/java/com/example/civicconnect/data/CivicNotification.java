package com.example.civicconnect.data;

import com.google.firebase.firestore.DocumentSnapshot;
import java.util.HashMap;
import java.util.Map;

/** Firestore notification stored for one citizen and linked to its source complaint. */
public final class CivicNotification {
    public final String id, userId, complaintId, title, message, type, value;
    public final long createdAt;
    public final boolean read;

    private CivicNotification(String id, String userId, String complaintId, String title,
                              String message, String type, String value, long createdAt, boolean read) {
        this.id=id; this.userId=userId; this.complaintId=complaintId; this.title=title;
        this.message=message; this.type=type; this.value=value; this.createdAt=createdAt; this.read=read;
    }

    public static CivicNotification from(DocumentSnapshot snapshot) {
        return new CivicNotification(snapshot.getId(), text(snapshot,"userId"), text(snapshot,"complaintId"),
                text(snapshot,"title"), text(snapshot,"message"), text(snapshot,"type"),
                text(snapshot,"value"), number(snapshot.get("createdAt")), Boolean.TRUE.equals(snapshot.getBoolean("isRead")));
    }

    public static Map<String,Object> forStatusChange(String id, Complaint complaint, String adminUid,
                                                       String status, long createdAt) {
        String title = "Complaint status updated";
        String message = "Your report “"+safe(complaint.title,"Civic complaint")+"” is now "+status+".";
        return base(id,complaint,adminUid,title,message,"status",status,createdAt);
    }

    public static Map<String,Object> forDepartmentChange(String id, Complaint complaint, String adminUid,
                                                           String department, long createdAt) {
        String title = complaint.department==null||complaint.department.trim().isEmpty()
                ? "Department assigned" : "Department assignment changed";
        String message = "Your report “"+safe(complaint.title,"Civic complaint")+"” is assigned to "+department+".";
        return base(id,complaint,adminUid,title,message,"department",department,createdAt);
    }

    private static Map<String,Object> base(String id, Complaint complaint, String adminUid,
                                            String title, String message, String type, String value, long createdAt) {
        Map<String,Object> data=new HashMap<>();
        data.put("notificationId",id); data.put("userId",complaint.userId); data.put("complaintId",complaint.id);
        data.put("title",title); data.put("message",message); data.put("type",type); data.put("value",value);
        data.put("createdAt",createdAt); data.put("isRead",false); data.put("actorUid",adminUid);
        return data;
    }

    private static String text(DocumentSnapshot snapshot,String key){String value=snapshot.getString(key);return value==null?"":value;}
    private static long number(Object value){
        if(value instanceof Number)return ((Number)value).longValue();
        if(value instanceof com.google.firebase.Timestamp)return ((com.google.firebase.Timestamp)value).toDate().getTime();
        return 0L;
    }
    private static String safe(String value,String fallback){return value==null||value.trim().isEmpty()?fallback:value.trim();}
}
